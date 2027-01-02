use acerola_p2p::api::{
    error::P2pError,
    peer::PeerIdentity,
    protocol::{EventEmitter, Handler},
};
use async_trait::async_trait;
use tokio::io::{AsyncRead, AsyncWrite};

use crate::{
    core::services::sync::history_sync::HistorySyncService,
    data::{models::sync::SyncHistoryLogEntry, repositories::sync::SyncHistoryLogRepository},
    infra::sync::{
        framing::{
            framed_reader, framed_writer, read_json, write_json, FramedReader, FramedWriter,
        },
        protocol::transfer::{classify_sync_error, sync_error_payload},
    },
};

const LOG_KIND: &str = "history";

/// Side that STARTS the session ("outbound" role: activated when this device calls
/// `connect()` on the history ALPN). Writes the local manifest first, then reads the
/// peer's — the same "who writes first" discipline the lib's RPC handshake already uses,
/// so both sides are never blocked writing to the same stream at the same time.
pub struct HistorySyncOutbound {
    emit: EventEmitter,
    service: HistorySyncService,
    log_repo: SyncHistoryLogRepository,
}

impl HistorySyncOutbound {
    pub fn new(
        emit: EventEmitter, service: HistorySyncService, log_repo: SyncHistoryLogRepository,
    ) -> Self {
        Self { emit, service, log_repo }
    }

    async fn run(
        &self, writer: &mut FramedWriter, reader: &mut FramedReader,
    ) -> Result<(), P2pError> {
        let local_manifest = self.service.build_manifest().await?;
        write_json(writer, &local_manifest).await?;

        let peer_manifest = read_json(reader).await?;
        self.service.apply_manifest(&peer_manifest).await?;

        Ok(())
    }
}

#[async_trait]
impl Handler for HistorySyncOutbound {
    async fn handle(
        &self, peer: &PeerIdentity, send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let mut writer = framed_writer(send);
        let mut reader = framed_reader(recv);

        (self.emit)("sync:history:started", peer.id.clone());

        match self.run(&mut writer, &mut reader).await {
            Ok(()) => {
                (self.emit)("sync:history:complete", peer.id.clone());
                self.log_repo
                    .base
                    .insert(&SyncHistoryLogEntry::new(&peer.id, LOG_KIND, "complete", None))
                    .await
                    .ok();
                Ok(())
            },
            Err(error) => {
                let message = error.to_string();
                let code = classify_sync_error(&error);
                tracing::warn!(peer = %peer.id, ?code, error = %message, "[HistorySync] session failed");
                (self.emit)(
                    "sync:history:error",
                    sync_error_payload(&peer.id, &message, code, None),
                );
                self.log_repo
                    .base
                    .insert(&SyncHistoryLogEntry::new(&peer.id, LOG_KIND, "error", Some(&message)))
                    .await
                    .ok();
                Err(error)
            },
        }
    }
}

/// Side that ANSWERS the session ("inbound" role: activated when the remote peer connects
/// on this ALPN). Reads the peer's manifest first, then writes the local one.
pub struct HistorySyncInbound {
    emit: EventEmitter,
    service: HistorySyncService,
    log_repo: SyncHistoryLogRepository,
}

impl HistorySyncInbound {
    pub fn new(
        emit: EventEmitter, service: HistorySyncService, log_repo: SyncHistoryLogRepository,
    ) -> Self {
        Self { emit, service, log_repo }
    }

    async fn run(
        &self, writer: &mut FramedWriter, reader: &mut FramedReader,
    ) -> Result<(), P2pError> {
        let peer_manifest = read_json(reader).await?;

        let local_manifest = self.service.build_manifest().await?;
        write_json(writer, &local_manifest).await?;

        self.service.apply_manifest(&peer_manifest).await?;

        Ok(())
    }
}

#[async_trait]
impl Handler for HistorySyncInbound {
    async fn handle(
        &self, peer: &PeerIdentity, send: Box<dyn AsyncWrite + Send + Unpin>,
        recv: Box<dyn AsyncRead + Send + Unpin>,
    ) -> Result<(), P2pError> {
        let mut writer = framed_writer(send);
        let mut reader = framed_reader(recv);

        (self.emit)("sync:history:started", peer.id.clone());

        match self.run(&mut writer, &mut reader).await {
            Ok(()) => {
                (self.emit)("sync:history:complete", peer.id.clone());
                self.log_repo
                    .base
                    .insert(&SyncHistoryLogEntry::new(&peer.id, LOG_KIND, "complete", None))
                    .await
                    .ok();
                Ok(())
            },
            Err(error) => {
                let message = error.to_string();
                let code = classify_sync_error(&error);
                tracing::warn!(peer = %peer.id, ?code, error = %message, "[HistorySync] session failed");
                (self.emit)(
                    "sync:history:error",
                    sync_error_payload(&peer.id, &message, code, None),
                );
                self.log_repo
                    .base
                    .insert(&SyncHistoryLogEntry::new(&peer.id, LOG_KIND, "error", Some(&message)))
                    .await
                    .ok();
                Err(error)
            },
        }
    }
}

#[cfg(test)]
mod tests {
    use std::sync::{Arc, Mutex};

    use acerola_p2p::api::peer::PeerIdentity;

    use super::*;
    use crate::{
        data::{
            models::history::reading_history::ReadingHistory,
            repositories::history::{
                chapter_read_repo::ChapterReadRepository,
                reading_history_repo::ReadingHistoryRepository,
            },
        },
        tests::utils::setup_test_db::setup_test_db_with_comic,
    };

    type RecordedEvents = Arc<Mutex<Vec<(String, String)>>>;

    fn mock_emitter() -> (EventEmitter, RecordedEvents) {
        let events = Arc::new(Mutex::new(Vec::new()));
        let events_clone = Arc::clone(&events);
        let emit: EventEmitter =
            Arc::new(move |name, data| events_clone.lock().unwrap().push((name.to_string(), data)));
        (emit, events)
    }

    fn event_names(events: &RecordedEvents) -> Vec<String> {
        events.lock().unwrap().iter().map(|(name, _)| name.clone()).collect()
    }

    fn peer() -> PeerIdentity {
        PeerIdentity { id: "peer-history".to_string(), device_id: None }
    }

    async fn setup() -> (sqlx::SqlitePool, HistorySyncService, SyncHistoryLogRepository) {
        let pool = setup_test_db_with_comic().await;
        sqlx::query("INSERT INTO chapter_archive (id, chapter, path, chapter_sort, is_special, comic_directory_fk, last_modified) VALUES (1, 'Cap 1', 'p', '1', 0, 1, 0)")
            .execute(&pool)
            .await
            .unwrap();
        (
            pool.clone(),
            HistorySyncService::new(pool.clone()),
            SyncHistoryLogRepository::new(pool),
        )
    }

    #[tokio::test]
    async fn session_exchanges_history_in_both_directions_and_logs_completion() {
        let (outbound_pool, outbound_service, outbound_log) = setup().await;
        let (inbound_pool, inbound_service, inbound_log) = setup().await;

        ReadingHistoryRepository::new(outbound_pool)
            .upsert(&ReadingHistory {
                comic_directory_id: 1,
                chapter_archive_id: 1,
                last_page: 7,
                is_completed: false,
                updated_at: 5000,
            })
            .await
            .unwrap();
        ChapterReadRepository::new(inbound_pool).insert_batch(1, &[1], 900).await.unwrap();

        let (outbound_emit, outbound_events) = mock_emitter();
        let (inbound_emit, inbound_events) = mock_emitter();
        let outbound =
            HistorySyncOutbound::new(outbound_emit, outbound_service.clone(), outbound_log.clone());
        let inbound =
            HistorySyncInbound::new(inbound_emit, inbound_service.clone(), inbound_log.clone());

        let (client_io, server_io) = tokio::io::duplex(64 * 1024);
        let (client_recv, client_send) = tokio::io::split(client_io);
        let (server_recv, server_send) = tokio::io::split(server_io);
        let peer = peer();
        let (outbound_result, inbound_result) = tokio::join!(
            outbound.handle(&peer, Box::new(client_send), Box::new(client_recv)),
            inbound.handle(&peer, Box::new(server_send), Box::new(server_recv)),
        );
        outbound_result.expect("outbound should complete");
        inbound_result.expect("inbound should complete");

        assert_eq!(inbound_service.build_manifest().await.unwrap().entries[0].last_page, 7);
        assert_eq!(outbound_service.build_manifest().await.unwrap().read_markers.len(), 1);

        for events in [&outbound_events, &inbound_events] {
            assert_eq!(event_names(events), ["sync:history:started", "sync:history:complete"]);
        }
        for log in [outbound_log, inbound_log] {
            let recent = log.find_recent(10).await.unwrap();
            assert_eq!(recent.len(), 1);
            assert_eq!(recent[0].kind, "history");
            assert_eq!(recent[0].status, "complete");
        }
    }

    #[tokio::test]
    async fn inbound_rejects_an_invalid_manifest_and_logs_the_error() {
        let (_pool, service, log) = setup().await;
        let (emit, events) = mock_emitter();
        let inbound = HistorySyncInbound::new(emit, service.clone(), log.clone());

        let (peer_io, local_io) = tokio::io::duplex(1024);
        let mut peer_writer = framed_writer(Box::new(peer_io));
        write_json(&mut peer_writer, &serde_json::json!({ "reading_progress": "nope" }))
            .await
            .unwrap();

        let result =
            inbound.handle(&peer(), Box::new(tokio::io::sink()), Box::new(local_io)).await;

        assert!(result.is_err());
        assert_eq!(event_names(&events), ["sync:history:started", "sync:history:error"]);
        assert!(service.build_manifest().await.unwrap().entries.is_empty());
        let recent = log.find_recent(10).await.unwrap();
        assert_eq!(recent[0].status, "error");
    }

    #[tokio::test]
    async fn outbound_reports_a_stream_closed_before_the_peer_manifest() {
        let (_pool, service, log) = setup().await;
        let (emit, events) = mock_emitter();
        let outbound = HistorySyncOutbound::new(emit, service, log.clone());

        let result = outbound
            .handle(&peer(), Box::new(tokio::io::sink()), Box::new(tokio::io::empty()))
            .await;

        assert!(result.is_err());
        let recorded = events.lock().unwrap().clone();
        assert_eq!(recorded[1].0, "sync:history:error");
        let payload: serde_json::Value = serde_json::from_str(&recorded[1].1).unwrap();
        assert_eq!(payload["peerId"], "peer-history");
        assert!(payload["code"].is_null());
        assert!(payload["message"].as_str().unwrap().contains("stream closed"));

        let recent = log.find_recent(10).await.unwrap();
        assert_eq!(recent[0].status, "error");
        assert!(recent[0].message.as_deref().unwrap().contains("stream closed"));
    }
}
