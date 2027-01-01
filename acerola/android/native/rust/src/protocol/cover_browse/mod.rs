mod exchange;
mod model;
mod registry;

use std::sync::Arc;

use acerola_p2p::api::{
    error::P2pError,
    peer::PeerIdentity,
    protocol::{EventEmitter, Handler},
};
use async_trait::async_trait;
use exchange::CoverOutcome;
use tokio::{
    io::{AsyncRead, AsyncWrite},
    sync::Semaphore,
};
use tokio_util::codec::{FramedRead, FramedWrite, LengthDelimitedCodec};

use super::files::ChapterTransfer;
use crate::{callbacks::CoverBrowseProvider, protocol::sync_error::classify_sync_error};
pub(crate) use registry::PendingCoverRequestRegistry;

/// Fetches the cover (thumbnail) of ONE remote comic at a time, complementing `browse-library`.
/// No session/guard: short round-trip (a cover is small), it does not run the same risk of
/// duplicated heavy I/O that `sync-files`/`sync-comic` do.
pub(crate) const COVER_BROWSE_ALPN: &[u8] = b"acerola/browse-cover/1";

/// Covers fetched at the same time. The screen asks for the whole library at once: without a
/// limit they all split the same connection, and over a relay none finishes before the timeout.
const MAX_PARALLEL_COVERS: usize = 8;

pub(crate) struct CoverBrowseInbound {
    provider: Arc<dyn CoverBrowseProvider>,
    transfer: Arc<dyn ChapterTransfer>,
}

impl CoverBrowseInbound {
    pub(crate) fn new(
        provider: Arc<dyn CoverBrowseProvider>,
        transfer: Arc<dyn ChapterTransfer>,
    ) -> Self {
        Self { provider, transfer }
    }
}

#[async_trait]
impl Handler for CoverBrowseInbound {
    async fn handle(
        &self,
        _peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let mut writer = FramedWrite::new(send, LengthDelimitedCodec::new());
        let mut reader = FramedRead::new(recv, LengthDelimitedCodec::new());
        exchange::run_inbound(&self.provider, &self.transfer, &mut writer, &mut reader).await
    }
}

pub(crate) struct CoverBrowseOutbound {
    emit: EventEmitter,
    provider: Arc<dyn CoverBrowseProvider>,
    transfer: Arc<dyn ChapterTransfer>,
    pending_scope: Arc<PendingCoverRequestRegistry>,
    slots: Semaphore,
}

impl CoverBrowseOutbound {
    pub(crate) fn new(
        emit: EventEmitter,
        provider: Arc<dyn CoverBrowseProvider>,
        transfer: Arc<dyn ChapterTransfer>,
        pending_scope: Arc<PendingCoverRequestRegistry>,
    ) -> Self {
        Self {
            emit,
            provider,
            transfer,
            pending_scope,
            slots: Semaphore::new(MAX_PARALLEL_COVERS),
        }
    }
}

#[async_trait]
impl Handler for CoverBrowseOutbound {
    async fn handle(
        &self,
        peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let _slot = self.slots.acquire().await;
        let Some(request) = self.pending_scope.take(&peer.id) else {
            let message = "no pending cover scope registered for this peer";
            (self.emit)(
                "browse:cover:error",
                serde_json::json!({ "peerId": peer.id, "message": message }).to_string(),
            );
            return Err(P2pError::StreamFailed(message.into()));
        };

        let comic_name = request.comic_name.clone();
        let mut writer = FramedWrite::new(send, LengthDelimitedCodec::new());
        let mut reader = FramedRead::new(recv, LengthDelimitedCodec::new());

        match exchange::run_outbound(
            comic_name.clone(),
            request.known_version,
            peer,
            &self.transfer,
            &mut writer,
            &mut reader,
        )
        .await
        {
            Ok(CoverOutcome::NotModified { cover_version }) => {
                (self.emit)(
                    "browse:cover:result",
                    serde_json::json!({
                        "peerId": peer.id,
                        "comicName": comic_name,
                        "status": "not_modified",
                        "coverVersion": cover_version,
                    })
                    .to_string(),
                );
                Ok(())
            }
            Ok(CoverOutcome::Unavailable) => {
                (self.emit)(
                    "browse:cover:result",
                    serde_json::json!({
                        "peerId": peer.id,
                        "comicName": comic_name,
                        "status": "unavailable",
                    })
                    .to_string(),
                );
                Ok(())
            }
            Ok(CoverOutcome::Fetched {
                cover_version,
                bytes,
            }) => {
                let provider = Arc::clone(&self.provider);
                let peer_id = peer.id.clone();
                let comic_name_for_save = comic_name.clone();
                let path = crate::protocol::ffi_blocking::run_blocking(move || {
                    provider.save_remote_cover(peer_id, comic_name_for_save, cover_version, bytes)
                })
                .await?;

                (self.emit)(
                    "browse:cover:result",
                    serde_json::json!({
                        "peerId": peer.id,
                        "comicName": comic_name,
                        "status": "changed",
                        "coverVersion": cover_version,
                        "path": path,
                    })
                    .to_string(),
                );
                Ok(())
            }
            // The library runs this handler again after a timeout: it is not an error on screen yet.
            Err(P2pError::Timeout) if self.pending_scope.retry(&peer.id, request) => {
                tracing::debug!(peer = %peer.id, comic_name = %comic_name, "[CoverBrowse] timed out, retrying");
                Err(P2pError::Timeout)
            }
            Err(err) => {
                let code = classify_sync_error(&err);
                tracing::warn!(peer = %peer.id, comic_name = %comic_name, ?code, error = %err, "[CoverBrowse] session failed");
                (self.emit)(
                    "browse:cover:error",
                    serde_json::json!({
                        "peerId": peer.id,
                        "comicName": comic_name,
                        "message": err.to_string(),
                        "code": code,
                    })
                    .to_string(),
                );
                Err(err)
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use std::sync::Mutex;

    use super::{
        model::{CoverRequest, CoverResponse, STATUS_CHANGED},
        *,
    };
    use crate::{
        callbacks::FfiCoverEntry,
        protocol::framing::{read_json, write_json},
    };

    type RecordedEvents = Arc<Mutex<Vec<(String, String)>>>;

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
            &self,
            _blob_hash: &str,
            _peer: &PeerIdentity,
        ) -> Result<Box<dyn AsyncRead + Send + Unpin>, P2pError> {
            use std::sync::atomic::Ordering::SeqCst;
            let first = self.fetches.fetch_add(1, SeqCst) == 0;
            if first && self.fail_first {
                return Err(P2pError::Timeout);
            }
            self.peak
                .fetch_max(self.running.fetch_add(1, SeqCst) + 1, SeqCst);
            tokio::time::sleep(std::time::Duration::from_millis(20)).await;
            self.running.fetch_sub(1, SeqCst);
            Ok(Box::new(std::io::Cursor::new(b"cover".to_vec())))
        }

        async fn latency(&self, _peer: &PeerIdentity) -> Option<std::time::Duration> {
            None
        }
    }

    struct SavingProvider;

    impl CoverBrowseProvider for SavingProvider {
        fn get_local_cover(&self, _comic_name: String) -> FfiCoverEntry {
            unreachable!("only the outbound side is tested here")
        }

        fn save_remote_cover(
            &self,
            _peer_id: String,
            comic_name: String,
            _cover_version: i64,
            _bytes: Vec<u8>,
        ) -> String {
            comic_name
        }
    }

    fn setup(
        transfer: Arc<FlakyTransfer>,
    ) -> (
        CoverBrowseOutbound,
        Arc<PendingCoverRequestRegistry>,
        RecordedEvents,
    ) {
        let events = RecordedEvents::default();
        let recorded = Arc::clone(&events);
        let emit: EventEmitter = Arc::new(move |name, data| {
            recorded.lock().unwrap().push((name.to_string(), data));
        });
        let registry = PendingCoverRequestRegistry::new();
        let outbound = CoverBrowseOutbound::new(
            emit,
            Arc::new(SavingProvider),
            transfer,
            Arc::clone(&registry),
        );
        (outbound, registry, events)
    }

    /// One session against a peer that always answers "changed".
    async fn run_session(
        outbound: &CoverBrowseOutbound,
        peer: &PeerIdentity,
    ) -> Result<(), P2pError> {
        let (client_io, server_io) = tokio::io::duplex(64 * 1024);
        let (client_recv, client_send) = tokio::io::split(client_io);
        let (server_recv, server_send) = tokio::io::split(server_io);
        let answer = async {
            let mut writer = FramedWrite::new(
                Box::new(server_send) as Box<dyn AsyncWrite + Send + Unpin>,
                LengthDelimitedCodec::new(),
            );
            let mut reader = FramedRead::new(
                Box::new(server_recv) as Box<dyn AsyncRead + Send + Unpin>,
                LengthDelimitedCodec::new(),
            );
            let _: CoverRequest = read_json(&mut reader, std::time::Duration::from_secs(5))
                .await
                .unwrap();
            let response = CoverResponse {
                status: STATUS_CHANGED.to_string(),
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
        let transfer = Arc::new(FlakyTransfer {
            fail_first: true,
            ..Default::default()
        });
        let (outbound, registry, events) = setup(Arc::clone(&transfer));
        let peer = PeerIdentity {
            id: "peer-cover".to_string(),
            device_id: None,
        };
        registry.push(peer.id.clone(), "Comic A".to_string(), None);

        assert!(matches!(
            run_session(&outbound, &peer).await,
            Err(P2pError::Timeout)
        ));
        assert!(events.lock().unwrap().is_empty());
        run_session(&outbound, &peer).await.unwrap();

        let recorded = events.lock().unwrap();
        assert_eq!(recorded.len(), 1);
        let result: serde_json::Value = serde_json::from_str(&recorded[0].1).unwrap();
        assert_eq!(
            (&result["comicName"], &result["status"]),
            (&"Comic A".into(), &"changed".into())
        );
    }

    #[tokio::test]
    async fn a_whole_library_is_fetched_a_few_covers_at_a_time() {
        let transfer = Arc::new(FlakyTransfer::default());
        let (outbound, registry, events) = setup(Arc::clone(&transfer));
        let peer = PeerIdentity {
            id: "peer-cover".to_string(),
            device_id: None,
        };
        for index in 0..12 {
            registry.push(peer.id.clone(), format!("Comic {index}"), None);
        }

        let sessions = (0..12).map(|_| run_session(&outbound, &peer));
        assert!(futures::future::join_all(sessions)
            .await
            .iter()
            .all(Result::is_ok));

        assert_eq!(events.lock().unwrap().len(), 12);
        assert_eq!(
            transfer.peak.load(std::sync::atomic::Ordering::SeqCst),
            MAX_PARALLEL_COVERS
        );
    }
}
