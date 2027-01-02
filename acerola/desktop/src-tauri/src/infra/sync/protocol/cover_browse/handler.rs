use std::sync::Arc;

use acerola_p2p::api::{
    error::P2pError,
    peer::PeerIdentity,
    protocol::{EventEmitter, Handler},
};
use async_trait::async_trait;
use tokio::{
    io::{AsyncRead, AsyncReadExt, AsyncWrite},
    sync::Semaphore,
};

use crate::{
    core::services::sync::file_sync::FileSyncService,
    infra::sync::{
        framing::{
            framed_reader, framed_writer, read_json, write_json, FramedReader, FramedWriter,
        },
        messages::{
            CoverRequest, CoverResponse, COVER_STATUS_CHANGED, COVER_STATUS_NOT_MODIFIED,
            COVER_STATUS_UNAVAILABLE,
        },
        protocol::{
            cover_browse::registry::{PendingCoverRequest, PendingCoverRequestRegistry},
            transfer::{
                classify_sync_error, sync_error_payload, ChapterTransfer, NO_PENDING_SCOPE_REASON,
            },
        },
        remote_cover_cache::RemoteCoverCache,
    },
};

/// Covers fetched at the same time. The screen asks for the whole library at once: without a limit
/// they all split the same connection, and over a relay none finishes before the timeout.
const MAX_PARALLEL_COVERS: usize = 8;

/// Thumbnails made at the same time for other devices: each one decodes a whole original in memory.
const MAX_PARALLEL_THUMBNAILS: usize = 4;

/// Side that ANSWERS: reads `CoverRequest`, resolves the local cover (`FileSyncService::find_local_cover`)
/// and answers `unavailable`/`not_modified`/`changed` — only publishes to the local blob store
/// (`ChapterTransfer::publish`) when the version really changed.
pub struct CoverBrowseInbound {
    service: FileSyncService,
    transfer: Arc<dyn ChapterTransfer>,
    slots: Semaphore,
}

impl CoverBrowseInbound {
    pub fn new(service: FileSyncService, transfer: Arc<dyn ChapterTransfer>) -> Self {
        Self { service, transfer, slots: Semaphore::new(MAX_PARALLEL_THUMBNAILS) }
    }

    async fn run(
        &self, writer: &mut FramedWriter, reader: &mut FramedReader,
    ) -> Result<(), P2pError> {
        let request: CoverRequest = read_json(reader).await?;
        let local_cover = self.service.find_local_cover(&request.comic_name).await?;

        let response = match local_cover {
            None => CoverResponse {
                status: COVER_STATUS_UNAVAILABLE.to_string(),
                cover_version: None,
                cover_hash: None,
            },
            Some((cover_version, _)) if request.known_version == Some(cover_version) => {
                CoverResponse {
                    status: COVER_STATUS_NOT_MODIFIED.to_string(),
                    cover_version: Some(cover_version),
                    cover_hash: None,
                }
            },
            Some((cover_version, path)) => {
                let _slot = self.slots.acquire().await;
                let bytes = FileSyncService::read_cover_thumbnail(&path).await?;
                let hash = self.transfer.publish(bytes).await?;
                CoverResponse {
                    status: COVER_STATUS_CHANGED.to_string(),
                    cover_version: Some(cover_version),
                    cover_hash: Some(hash),
                }
            },
        };

        write_json(writer, &response).await?;
        Ok(())
    }
}

#[async_trait]
impl Handler for CoverBrowseInbound {
    async fn handle(
        &self, _peer: &PeerIdentity, send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let mut writer = framed_writer(send);
        let mut reader = framed_reader(recv);
        self.run(&mut writer, &mut reader).await
    }
}

/// Side that STARTS the fetch: writes `CoverRequest`, reads the answer and — only if
/// `status == "changed"` — fetches the actual bytes via `ChapterTransfer::fetch_reader` (which already
/// verifies integrity via BLAKE3 before returning the reader). The `comic_name`/`known_version`
/// come from `PendingCoverRequestRegistry` (same pattern as `ComicSyncOutbound`/
/// `PendingComicSyncRegistry`) — the `Handler` is a singleton, it receives no parameter per
/// `connect()` call.
pub struct CoverBrowseOutbound {
    emit: EventEmitter,
    transfer: Arc<dyn ChapterTransfer>,
    registry: Arc<PendingCoverRequestRegistry>,
    cache: RemoteCoverCache,
    slots: Semaphore,
}

impl CoverBrowseOutbound {
    pub fn new(
        emit: EventEmitter, transfer: Arc<dyn ChapterTransfer>,
        registry: Arc<PendingCoverRequestRegistry>, cache: RemoteCoverCache,
    ) -> Self {
        Self { emit, transfer, registry, cache, slots: Semaphore::new(MAX_PARALLEL_COVERS) }
    }

    async fn run(
        &self, comic_name: &str, known_version: Option<i64>, peer: &PeerIdentity,
        writer: &mut FramedWriter, reader: &mut FramedReader,
    ) -> Result<(), P2pError> {
        write_json(writer, &CoverRequest { comic_name: comic_name.to_string(), known_version })
            .await?;

        let response: CoverResponse = read_json(reader).await?;

        match response.status.as_str() {
            COVER_STATUS_NOT_MODIFIED => {
                let cover_version = response.cover_version.ok_or_else(|| {
                    P2pError::StreamFailed(
                        "cover response missing cover_version for not_modified".into(),
                    )
                })?;
                self.emit_result(peer, comic_name, "not_modified", Some(cover_version), None);
            },
            COVER_STATUS_CHANGED => {
                let cover_version = response.cover_version.ok_or_else(|| {
                    P2pError::StreamFailed(
                        "cover response missing cover_version for changed".into(),
                    )
                })?;
                let hash = response.cover_hash.ok_or_else(|| {
                    P2pError::StreamFailed("cover response missing cover_hash for changed".into())
                })?;

                let mut blob_reader = self.transfer.fetch_reader(&hash, peer).await?;
                let mut bytes = Vec::new();
                blob_reader
                    .read_to_end(&mut bytes)
                    .await
                    .map_err(|err| P2pError::StreamFailed(err.to_string()))?;

                // Writes to a local cache (`<app_data_dir>/remote_covers`) and emits the PATH, not
                // the bytes — Svelte already resolves local paths for `<img>` via
                // `convertFileSrc`/`resolveArtworkPath` (`artwork.utils.ts`), the same pattern already
                // used for local covers.
                let path =
                    self.cache.save(&peer.id, comic_name, cover_version, &bytes).await.map_err(
                        |err| {
                            P2pError::StreamFailed(format!("failed to write cached cover: {err}"))
                        },
                    )?;
                self.emit_result(peer, comic_name, "changed", Some(cover_version), Some(&path));
            },
            COVER_STATUS_UNAVAILABLE => {
                self.emit_result(peer, comic_name, "unavailable", None, None);
            },
            other => {
                return Err(P2pError::StreamFailed(format!(
                    "unknown cover response status: {other}"
                )))
            },
        }

        Ok(())
    }

    fn emit_result(
        &self, peer: &PeerIdentity, comic_name: &str, status: &str, cover_version: Option<i64>,
        path: Option<&str>,
    ) {
        (self.emit)(
            "browse:cover:result",
            serde_json::json!({
                "peerId": peer.id,
                "comicName": comic_name,
                "status": status,
                "coverVersion": cover_version,
                "path": path,
            })
            .to_string(),
        );
    }
}

#[async_trait]
impl Handler for CoverBrowseOutbound {
    async fn handle(
        &self, peer: &PeerIdentity, send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let _slot = self.slots.acquire().await;
        let Some(request) = self.registry.take(&peer.id) else {
            let error = P2pError::StreamFailed(NO_PENDING_SCOPE_REASON.into());
            let code = classify_sync_error(&error);
            (self.emit)(
                "browse:cover:error",
                sync_error_payload(&peer.id, &error.to_string(), code, None),
            );
            return Err(error);
        };

        let mut writer = framed_writer(send);
        let mut reader = framed_reader(recv);

        let PendingCoverRequest { comic_name, known_version, .. } = &request;
        if let Err(err) = self.run(comic_name, *known_version, peer, &mut writer, &mut reader).await
        {
            let comic_name = comic_name.clone();
            // The library runs this handler again after a timeout: it is not an error on screen yet.
            if matches!(err, P2pError::Timeout) && self.registry.retry(&peer.id, request) {
                tracing::debug!(peer = %peer.id, comic_name = %comic_name, "[CoverBrowse] timed out, retrying");
                return Err(err);
            }
            let message = err.to_string();
            let code = classify_sync_error(&err);
            tracing::warn!(peer = %peer.id, comic_name = %comic_name, ?code, error = %message, "[CoverBrowse] session failed");
            (self.emit)(
                "browse:cover:error",
                sync_error_payload(&peer.id, &message, code, Some(&comic_name)),
            );
            return Err(err);
        }

        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use std::sync::Mutex;

    use super::*;
    use crate::infra::sync::protocol::transfer::InMemoryChapterTransfer;

    // Same alias used in `comic/handler.rs`/`files/handler.rs` — avoids clippy's
    // `type_complexity` lint for the return type of `mock_emitter` below.
    type RecordedEvents = Arc<Mutex<Vec<(String, String)>>>;

    fn mock_emitter() -> (EventEmitter, RecordedEvents) {
        let events = Arc::new(Mutex::new(Vec::new()));
        let events_clone = Arc::clone(&events);
        let emit: EventEmitter =
            Arc::new(move |name, data| events_clone.lock().unwrap().push((name.to_string(), data)));
        (emit, events)
    }

    async fn setup_service_with_cover(
        cover_version: i64, cover_bytes: &[u8],
    ) -> (FileSyncService, tempfile::TempDir) {
        let pool = crate::tests::utils::setup_test_db::setup_test_db().await;
        let temp_dir = tempfile::tempdir().unwrap();
        let cover_path = temp_dir.path().join("cover.jpg");
        std::fs::write(&cover_path, cover_bytes).unwrap();

        crate::tests::utils::setup_test_db::insert_comic_directory_with_cover(
            &pool,
            1,
            "Comic A",
            "/test",
            &cover_path.to_string_lossy(),
            cover_version,
        )
        .await;

        let root = temp_dir.path().to_path_buf();
        (FileSyncService::new(pool, move || root.clone()), temp_dir)
    }

    fn make_peer(id: &str) -> PeerIdentity {
        PeerIdentity { id: id.to_string(), device_id: None }
    }

    async fn run_pair(
        service: FileSyncService, known_version: Option<i64>,
    ) -> Vec<(String, String)> {
        let (inbound_transfer, outbound_transfer) = InMemoryChapterTransfer::shared_pair();
        let (emit, events) = mock_emitter();

        let (client_io, server_io) = tokio::io::duplex(64 * 1024);
        let (client_recv, client_send) = tokio::io::split(client_io);
        let (server_recv, server_send) = tokio::io::split(server_io);

        let inbound = CoverBrowseInbound::new(service, inbound_transfer);
        let mut inbound_writer =
            framed_writer(Box::new(server_send) as Box<dyn AsyncWrite + Send + Unpin>);
        let mut inbound_reader =
            framed_reader(Box::new(server_recv) as Box<dyn AsyncRead + Send + Unpin>);

        let peer = make_peer("peer-cover");
        let registry = PendingCoverRequestRegistry::new();
        let cache = RemoteCoverCache::new(std::env::temp_dir().join("acerola-cover-tests"));
        let outbound = CoverBrowseOutbound::new(emit, outbound_transfer, registry, cache);
        let mut outbound_writer =
            framed_writer(Box::new(client_send) as Box<dyn AsyncWrite + Send + Unpin>);
        let mut outbound_reader =
            framed_reader(Box::new(client_recv) as Box<dyn AsyncRead + Send + Unpin>);

        let inbound_fut = inbound.run(&mut inbound_writer, &mut inbound_reader);
        let outbound_fut = outbound.run(
            "Comic A",
            known_version,
            &peer,
            &mut outbound_writer,
            &mut outbound_reader,
        );

        let (inbound_result, outbound_result) = tokio::join!(inbound_fut, outbound_fut);
        inbound_result.expect("inbound should complete without error");
        outbound_result.expect("outbound should complete without error");

        let recorded = events.lock().unwrap().clone();
        recorded
    }

    fn result_json(events: &[(String, String)]) -> serde_json::Value {
        let (_, payload) = events.iter().find(|(name, _)| name == "browse:cover:result").unwrap();
        serde_json::from_str(payload).unwrap()
    }

    #[tokio::test]
    async fn known_version_matching_local_returns_not_modified() {
        let (service, _dir) = setup_service_with_cover(42, b"cover bytes").await;

        let events = run_pair(service, Some(42)).await;
        let result = result_json(&events);

        assert_eq!(result["status"], "not_modified");
        assert_eq!(result["coverVersion"], 42);
    }

    #[tokio::test]
    async fn no_local_cover_returns_unavailable() {
        let pool = crate::tests::utils::setup_test_db::setup_test_db().await;
        let temp_dir = tempfile::tempdir().unwrap();
        crate::tests::utils::setup_test_db::insert_comic_directory(&pool, 1, "Comic A", "/test")
            .await;
        let root = temp_dir.path().to_path_buf();
        let service = FileSyncService::new(pool, move || root.clone());

        let events = run_pair(service, None).await;
        let result = result_json(&events);

        assert_eq!(result["status"], "unavailable");
    }

    #[tokio::test]
    async fn stale_known_version_fetches_real_bytes_via_blob_transfer() {
        let cover_bytes = b"brand new cover jpeg bytes".to_vec();
        let (service, _dir) = setup_service_with_cover(7, &cover_bytes).await;

        let events = run_pair(service, Some(3)).await;
        let result = result_json(&events);

        assert_eq!(result["status"], "changed");
        assert_eq!(result["coverVersion"], 7);
        let path = result["path"].as_str().unwrap();
        let written = std::fs::read(path).unwrap();
        assert_eq!(written, cover_bytes);
        std::fs::remove_file(path).ok();
    }

    /// First fetch times out, the next ones work; also records how many ran at the same time.
    #[derive(Default)]
    struct FlakyTransfer {
        fetches: std::sync::atomic::AtomicUsize,
        running: std::sync::atomic::AtomicUsize,
        peak: std::sync::atomic::AtomicUsize,
        fail_first: bool,
    }

    #[async_trait]
    impl ChapterTransfer for FlakyTransfer {
        async fn publish(&self, _bytes: Vec<u8>) -> Result<String, P2pError> {
            unreachable!("only the outbound side is tested here")
        }

        async fn fetch_reader(
            &self, _blob_hash: &str, _peer: &PeerIdentity,
        ) -> Result<Box<dyn AsyncRead + Send + Unpin>, P2pError> {
            use std::sync::atomic::Ordering::SeqCst;
            let first = self.fetches.fetch_add(1, SeqCst) == 0;
            if first && self.fail_first {
                return Err(P2pError::Timeout);
            }
            self.peak.fetch_max(self.running.fetch_add(1, SeqCst) + 1, SeqCst);
            tokio::time::sleep(std::time::Duration::from_millis(20)).await;
            self.running.fetch_sub(1, SeqCst);
            Ok(Box::new(std::io::Cursor::new(b"cover".to_vec())))
        }

        async fn latency(&self, _peer: &PeerIdentity) -> Option<std::time::Duration> {
            None
        }
    }

    /// One session against a peer that always answers "changed".
    async fn run_session(
        outbound: &CoverBrowseOutbound, peer: &PeerIdentity,
    ) -> Result<(), P2pError> {
        let (client_io, server_io) = tokio::io::duplex(64 * 1024);
        let (client_recv, client_send) = tokio::io::split(client_io);
        let (server_recv, server_send) = tokio::io::split(server_io);
        let answer = async {
            let mut writer = framed_writer(Box::new(server_send));
            let mut reader = framed_reader(Box::new(server_recv));
            let _: CoverRequest = read_json(&mut reader).await.unwrap();
            let response = CoverResponse {
                status: COVER_STATUS_CHANGED.to_string(),
                cover_version: Some(1),
                cover_hash: Some("hash".to_string()),
            };
            write_json(&mut writer, &response).await.unwrap();
        };
        let session = outbound.handle(peer, Box::new(client_send), Box::new(client_recv));
        tokio::join!(session, answer).0
    }

    /// Regression: the request was consumed by the run that timed out, so the library's retry
    /// failed with "no pending cover request" and the cover never came.
    #[tokio::test]
    async fn a_timeout_keeps_the_request_for_the_next_run() {
        let cache = tempfile::tempdir().unwrap();
        let (emit, events) = mock_emitter();
        let registry = PendingCoverRequestRegistry::new();
        let transfer = Arc::new(FlakyTransfer { fail_first: true, ..Default::default() });
        let outbound = CoverBrowseOutbound::new(
            emit,
            transfer,
            Arc::clone(&registry),
            RemoteCoverCache::new(cache.path().into()),
        );
        let peer = make_peer("peer-cover");
        registry.push(peer.id.clone(), "Comic A".to_string(), None);

        assert!(matches!(run_session(&outbound, &peer).await, Err(P2pError::Timeout)));
        assert!(events.lock().unwrap().is_empty());
        run_session(&outbound, &peer).await.unwrap();

        let result = result_json(&events.lock().unwrap());
        assert_eq!(
            (&result["comicName"], &result["status"]),
            (&"Comic A".into(), &"changed".into())
        );
    }

    #[tokio::test]
    async fn a_whole_library_is_fetched_a_few_covers_at_a_time() {
        let cache = tempfile::tempdir().unwrap();
        let (emit, events) = mock_emitter();
        let registry = PendingCoverRequestRegistry::new();
        let transfer = Arc::new(FlakyTransfer::default());
        let outbound = CoverBrowseOutbound::new(
            emit,
            Arc::clone(&transfer) as Arc<dyn ChapterTransfer>,
            Arc::clone(&registry),
            RemoteCoverCache::new(cache.path().into()),
        );
        let peer = make_peer("peer-cover");
        for index in 0..12 {
            registry.push(peer.id.clone(), format!("Comic {index}"), None);
        }

        let sessions = (0..12).map(|_| run_session(&outbound, &peer));
        assert!(futures::future::join_all(sessions).await.iter().all(Result::is_ok));

        assert_eq!(events.lock().unwrap().len(), 12);
        assert_eq!(transfer.peak.load(std::sync::atomic::Ordering::SeqCst), MAX_PARALLEL_COVERS);
    }
}
