mod exchange;
mod model;

use std::{
    collections::HashMap,
    sync::{Arc, Mutex},
};

use acerola_p2p::api::{
    error::P2pError,
    peer::PeerIdentity,
    protocol::{EventEmitter, Handler},
};
use async_trait::async_trait;
use tokio::io::{AsyncRead, AsyncWrite};

use crate::{callbacks::HistorySyncProvider, protocol::sync_error::classify_sync_error};

pub(crate) const HISTORY_SYNC_ALPN: &[u8] = b"acerola/sync-history/1";
/// Individual push of ONE history entry, without exchanging the whole library manifest —
/// see `exchange::run_entry_exchange`. Complements `HISTORY_SYNC_ALPN`, does not replace it.
pub(crate) const HISTORY_ENTRY_SYNC_ALPN: &[u8] = b"acerola/sync-history-entry/1";

/// `peer_id` -> `(comic_name, chapter_sorts)` pending between the `sync_history_entry` FFI call
/// and `HistoryEntrySyncOutbound::handle` — same technique as `protocol::files::PendingComicScope`.
pub(crate) type PendingHistoryEntryScope = Arc<Mutex<HashMap<String, (String, Vec<String>)>>>;

/// Outbound role of the `acerola/sync-history/1` protocol — used when this side is the one that
/// started the connection via `AcerolaP2p::connect`. Writes its manifest first (rule 4).
pub(crate) struct HistorySyncOutbound {
    emit: EventEmitter,
    provider: Arc<dyn HistorySyncProvider>,
}

impl HistorySyncOutbound {
    pub(crate) fn new(emit: EventEmitter, provider: Arc<dyn HistorySyncProvider>) -> Self {
        Self { emit, provider }
    }
}

#[async_trait]
impl Handler for HistorySyncOutbound {
    async fn handle(
        &self,
        peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        exchange::run_exchange(true, peer, &self.emit, &self.provider, send, recv)
            .await
            .inspect_err(|err| (self.emit)("sync:history:error", error_payload(peer, err)))
    }
}

/// Inbound role of the `acerola/sync-history/1` protocol — used when the peer is the one that
/// started the connection. Reads the peer's manifest first (rule 4).
pub(crate) struct HistorySyncInbound {
    emit: EventEmitter,
    provider: Arc<dyn HistorySyncProvider>,
}

impl HistorySyncInbound {
    pub(crate) fn new(emit: EventEmitter, provider: Arc<dyn HistorySyncProvider>) -> Self {
        Self { emit, provider }
    }
}

#[async_trait]
impl Handler for HistorySyncInbound {
    async fn handle(
        &self,
        peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        exchange::run_exchange(false, peer, &self.emit, &self.provider, send, recv)
            .await
            .inspect_err(|err| (self.emit)("sync:history:error", error_payload(peer, err)))
    }
}

fn error_payload(peer: &PeerIdentity, err: &P2pError) -> String {
    let code = classify_sync_error(err);
    tracing::warn!(peer = %peer.id, ?code, error = %err, "[HistorySync] session failed");
    serde_json::json!({ "peerId": peer.id, "message": err.to_string(), "code": code }).to_string()
}

/// Outbound role of the `acerola/sync-history-entry/1` protocol — `comic_name` comes from
/// `PendingHistoryEntryScope`, stored by the `sync_history_entry` FFI call before
/// `connect()` (same technique as `ComicSyncOutbound`/`PendingComicScope`).
pub(crate) struct HistoryEntrySyncOutbound {
    emit: EventEmitter,
    provider: Arc<dyn HistorySyncProvider>,
    pending_scope: PendingHistoryEntryScope,
}

impl HistoryEntrySyncOutbound {
    pub(crate) fn new(
        emit: EventEmitter,
        provider: Arc<dyn HistorySyncProvider>,
        pending_scope: PendingHistoryEntryScope,
    ) -> Self {
        Self {
            emit,
            provider,
            pending_scope,
        }
    }
}

#[async_trait]
impl Handler for HistoryEntrySyncOutbound {
    async fn handle(
        &self,
        peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let scope = self
            .pending_scope
            .lock()
            .expect("pending history entry scope mutex poisoned")
            .remove(&peer.id);

        exchange::run_entry_exchange(true, scope, peer, &self.emit, &self.provider, send, recv)
            .await
            .inspect_err(|err| (self.emit)("sync:history-entry:error", error_payload(peer, err)))
    }
}

/// Inbound role of the `acerola/sync-history-entry/1` protocol — `comic_name` already comes inside
/// the received entry itself, so no prior scope is needed.
pub(crate) struct HistoryEntrySyncInbound {
    emit: EventEmitter,
    provider: Arc<dyn HistorySyncProvider>,
}

impl HistoryEntrySyncInbound {
    pub(crate) fn new(emit: EventEmitter, provider: Arc<dyn HistorySyncProvider>) -> Self {
        Self { emit, provider }
    }
}

#[async_trait]
impl Handler for HistoryEntrySyncInbound {
    async fn handle(
        &self,
        peer: &PeerIdentity,
        send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        exchange::run_entry_exchange(false, None, peer, &self.emit, &self.provider, send, recv)
            .await
            .inspect_err(|err| (self.emit)("sync:history-entry:error", error_payload(peer, err)))
    }
}

#[cfg(test)]
mod tests {
    use tokio::io::{AsyncReadExt, AsyncWriteExt};

    use super::*;
    use crate::callbacks::{FfiChapterReadEntry, FfiReadingProgressEntry};

    /// Holds one reading progress row per instance (or none) and records what the peer sent.
    #[derive(Default)]
    struct FakeProvider {
        progress: Vec<FfiReadingProgressEntry>,
        knows_comics: bool,
        applied: Mutex<Vec<FfiReadingProgressEntry>>,
    }

    impl FakeProvider {
        fn with_progress() -> Self {
            Self {
                progress: vec![FfiReadingProgressEntry {
                    comic_name: "Berserk".to_string(),
                    chapter_sort: "12".to_string(),
                    last_page: 7,
                    is_completed: false,
                    updated_at: 5000,
                }],
                knows_comics: true,
                ..Self::default()
            }
        }

        fn knowing_comics() -> Self {
            Self {
                knows_comics: true,
                ..Self::default()
            }
        }

        fn applied_pages(&self) -> Vec<i32> {
            self.applied
                .lock()
                .unwrap()
                .iter()
                .map(|entry| entry.last_page)
                .collect()
        }
    }

    impl HistorySyncProvider for FakeProvider {
        fn get_reading_progress(&self) -> Vec<FfiReadingProgressEntry> {
            self.progress.clone()
        }
        fn get_chapters_read(&self) -> Vec<FfiChapterReadEntry> {
            vec![]
        }
        fn get_reading_progress_for_comic(
            &self,
            _comic_name: String,
        ) -> Option<FfiReadingProgressEntry> {
            None
        }
        fn get_reading_progress_for_chapters(
            &self,
            _comic_name: String,
            _chapter_sorts: Vec<String>,
        ) -> Vec<FfiReadingProgressEntry> {
            self.progress.clone()
        }
        fn get_chapters_read_for_chapters(
            &self,
            _comic_name: String,
            _chapter_sorts: Vec<String>,
        ) -> Vec<FfiChapterReadEntry> {
            vec![]
        }
        fn comic_exists(&self, _comic_name: String) -> bool {
            self.knows_comics
        }
        fn apply_reading_progress(&self, entry: FfiReadingProgressEntry) -> bool {
            self.applied.lock().unwrap().push(entry);
            true
        }
        fn apply_chapter_read(&self, _entry: FfiChapterReadEntry) -> bool {
            true
        }
    }

    type Events = Arc<Mutex<Vec<(String, String)>>>;

    fn recording_emitter() -> (EventEmitter, Events) {
        let events: Events = Arc::default();
        let sink = Arc::clone(&events);
        let emit: EventEmitter = Arc::new(move |event: &str, data: String| {
            sink.lock().unwrap().push((event.to_string(), data));
        });
        (emit, events)
    }

    fn names(events: &Events) -> Vec<String> {
        events
            .lock()
            .unwrap()
            .iter()
            .map(|(name, _)| name.clone())
            .collect()
    }

    fn last_payload(events: &Events) -> serde_json::Value {
        let events = events.lock().unwrap();
        serde_json::from_str(&events.last().expect("no event emitted").1).unwrap()
    }

    fn peer(id: &str) -> PeerIdentity {
        PeerIdentity {
            id: id.to_string(),
            device_id: None,
        }
    }

    /// Connects the two roles of one protocol through an in-memory stream.
    async fn connect(
        outbound: &dyn Handler,
        inbound: &dyn Handler,
    ) -> (Result<(), P2pError>, Result<(), P2pError>) {
        let (client_io, server_io) = tokio::io::duplex(64 * 1024);
        let (client_recv, client_send) = tokio::io::split(client_io);
        let (server_recv, server_send) = tokio::io::split(server_io);
        let server = peer("server");
        let client = peer("client");

        let results = tokio::join!(
            outbound.handle(&server, Box::new(client_send), Box::new(client_recv)),
            inbound.handle(&client, Box::new(server_send), Box::new(server_recv)),
        );
        results
    }

    /// Runs one handler against a peer that already hung up.
    async fn handle_closed_stream(handler: &dyn Handler) -> Result<(), P2pError> {
        let (local, remote) = tokio::io::duplex(1024);
        drop(remote);
        let (recv, send) = tokio::io::split(local);

        handler
            .handle(&peer("gone"), Box::new(send), Box::new(recv))
            .await
    }

    #[tokio::test]
    async fn full_sync_handlers_transfer_progress_and_report_completion() {
        let (out_emit, out_events) = recording_emitter();
        let (in_emit, in_events) = recording_emitter();
        let receiver = Arc::new(FakeProvider::knowing_comics());
        let outbound = HistorySyncOutbound::new(out_emit, Arc::new(FakeProvider::with_progress()));
        let inbound = HistorySyncInbound::new(in_emit, receiver.clone());

        let (sent, received) = connect(&outbound, &inbound).await;

        sent.unwrap();
        received.unwrap();
        assert_eq!(receiver.applied_pages(), vec![7]);
        let expected = ["sync:history:started", "sync:history:complete"];
        assert_eq!(names(&out_events), expected);
        assert_eq!(names(&in_events), expected);
        assert_eq!(last_payload(&in_events)["progressApplied"], 1);
    }

    #[tokio::test]
    async fn full_sync_handlers_report_a_peer_that_hung_up() {
        let (out_emit, out_events) = recording_emitter();
        let (in_emit, in_events) = recording_emitter();
        let outbound = HistorySyncOutbound::new(out_emit, Arc::new(FakeProvider::default()));
        let inbound = HistorySyncInbound::new(in_emit, Arc::new(FakeProvider::default()));

        for (handler, events) in [
            (&outbound as &dyn Handler, out_events),
            (&inbound as &dyn Handler, in_events),
        ] {
            let result = handle_closed_stream(handler).await;

            assert!(matches!(result, Err(P2pError::StreamFailed(_))));
            assert_eq!(
                names(&events),
                ["sync:history:started", "sync:history:error"]
            );
            let payload = last_payload(&events);
            assert_eq!(payload["peerId"], "gone");
            assert!(payload["code"].is_null());
        }
    }

    #[tokio::test]
    async fn entry_outbound_consumes_only_the_scope_of_its_own_peer() {
        let scope: PendingHistoryEntryScope = Arc::default();
        for id in ["server", "someone-else"] {
            scope.lock().unwrap().insert(
                id.to_string(),
                ("Berserk".to_string(), vec!["12".to_string()]),
            );
        }
        let (out_emit, out_events) = recording_emitter();
        let (in_emit, in_events) = recording_emitter();
        let receiver = Arc::new(FakeProvider::knowing_comics());
        let outbound = HistoryEntrySyncOutbound::new(
            out_emit,
            Arc::new(FakeProvider::with_progress()),
            Arc::clone(&scope),
        );
        let inbound = HistoryEntrySyncInbound::new(in_emit, receiver.clone());

        let (sent, received) = connect(&outbound, &inbound).await;

        sent.unwrap();
        received.unwrap();
        assert_eq!(receiver.applied_pages(), vec![7]);
        let remaining: Vec<String> = scope.lock().unwrap().keys().cloned().collect();
        assert_eq!(remaining, ["someone-else"]);
        let expected = ["sync:history-entry:started", "sync:history-entry:complete"];
        assert_eq!(names(&out_events), expected);
        assert_eq!(names(&in_events), expected);
    }

    #[tokio::test]
    async fn entry_outbound_reports_a_comic_the_peer_does_not_have() {
        let scope: PendingHistoryEntryScope = Arc::default();
        scope.lock().unwrap().insert(
            "server".to_string(),
            ("Berserk".to_string(), vec!["12".to_string()]),
        );
        let (out_emit, out_events) = recording_emitter();
        let (in_emit, _in_events) = recording_emitter();
        let receiver = Arc::new(FakeProvider::default());
        let outbound =
            HistoryEntrySyncOutbound::new(out_emit, Arc::new(FakeProvider::with_progress()), scope);
        let inbound = HistoryEntrySyncInbound::new(in_emit, receiver.clone());

        let (sent, received) = connect(&outbound, &inbound).await;

        assert!(sent.is_err());
        received.unwrap();
        assert!(receiver.applied_pages().is_empty());
        assert_eq!(
            names(&out_events),
            ["sync:history-entry:started", "sync:history-entry:error"]
        );
        let payload = last_payload(&out_events);
        assert_eq!(payload["peerId"], "server");
        assert_eq!(payload["code"], "comic_not_found");
    }

    /// Nothing may reach the peer when there is no scope to send.
    #[tokio::test]
    async fn entry_outbound_without_a_pending_scope_fails_and_writes_nothing() {
        let (emit, events) = recording_emitter();
        let outbound = HistoryEntrySyncOutbound::new(
            emit,
            Arc::new(FakeProvider::with_progress()),
            Arc::default(),
        );
        let (local, mut remote) = tokio::io::duplex(1024);
        let (recv, send) = tokio::io::split(local);

        let result = outbound
            .handle(&peer("server"), Box::new(send), Box::new(recv))
            .await;

        assert!(result.is_err());
        let mut written = Vec::new();
        remote.read_to_end(&mut written).await.unwrap();
        assert!(written.is_empty());
        assert_eq!(
            names(&events),
            ["sync:history-entry:started", "sync:history-entry:error"]
        );
    }

    #[tokio::test]
    async fn entry_inbound_rejects_a_malformed_request() {
        let (emit, events) = recording_emitter();
        let receiver = Arc::new(FakeProvider::knowing_comics());
        let inbound = HistoryEntrySyncInbound::new(emit, receiver.clone());
        let (local, mut remote) = tokio::io::duplex(1024);
        let (recv, send) = tokio::io::split(local);
        // One length-delimited frame (u32 big endian) that is not JSON.
        remote.write_all(&3u32.to_be_bytes()).await.unwrap();
        remote.write_all(b"{{{").await.unwrap();

        let result = inbound
            .handle(&peer("hostile"), Box::new(send), Box::new(recv))
            .await;

        assert!(matches!(result, Err(P2pError::StreamFailed(_))));
        assert!(receiver.applied_pages().is_empty());
        assert_eq!(
            names(&events),
            ["sync:history-entry:started", "sync:history-entry:error"]
        );
        assert_eq!(last_payload(&events)["peerId"], "hostile");
    }
}
