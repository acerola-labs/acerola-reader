use acerola_p2p::api::error::P2pError;

/// Stable identifier of a sync error cause, serialized in `snake_case` (`"busy"`,
/// `"timeout"`, `"connection_lost"`) — the Kotlin side (`SyncProtocolError.fromCode`, `:infra`)
/// maps it to a `UiText.StringResource`, since Android has no language switch (only
/// pt-BR). Shared by all P2P protocols (files/comic, history, cover-browse,
/// library-browse) — same `code` in all of them, same pattern as desktop (`SyncErrorCode` in
/// `transfer.rs`).
#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize)]
#[serde(rename_all = "snake_case")]
pub(crate) enum SyncErrorCode {
    Busy,
    Timeout,
    ConnectionLost,
    /// Unlike the other three (transport/protocol causes), this one does not come from
    /// `classify_sync_error` — `receive_one_chapter`/`receive_one_extra` (`protocol/files/
    /// exchange.rs`) attach this code directly to the `chapter_failed`/
    /// `extra_failed` payload when they know, right then, that the failure was specifically a
    /// checksum mismatch (not an I/O error): `write_chapter_chunk` did not fail on any chunk, but
    /// `finalize_chapter_write`/`finalize_extra_write` (which only does the checksum comparison
    /// at that point, on the Kotlin side) still returned `false`.
    ChecksumMismatch,
    /// The peer replied that it does not have the referenced comic (`HistoryEntryAck.comic_known ==
    /// false`, `acerola/sync-history-entry/1`) — history never creates a new comic at the
    /// destination, so this is expected when the other side has not yet synced that
    /// comic's files. Same reasoning as `Busy`: it does not come from `classify_sync_error`, it is
    /// checked by exact equality against a string this module controls.
    ComicNotFound,
}

/// Reason used when the outbound of `acerola/sync-history-entry/1` receives `comic_known:
/// false` in the ack — our own string recognized by exact equality in `classify_sync_error`, not a
/// heuristic on third-party text. Mirrored on Desktop
/// (`infra/sync/protocol/transfer.rs::PEER_COMIC_NOT_FOUND_REASON`).
pub(crate) const PEER_COMIC_NOT_FOUND_REASON: &str = "peer does not have this comic";

/// Classifies a `P2pError` (not its text) into a `SyncErrorCode`. Only reliable because each
/// protocol's `ChapterTransfer`/blob-fetch stopped flattening `ConnectionError` into
/// `StreamFailed(err.to_string())` — the error that reaches here is already the real variant that
/// `acerola-p2p` classified at the source (`classify_connection_error`/`classify_get_error`, crate
/// `acerola-p2p`), not text to guess via substring matching. `Busy` is the exception: it is not
/// a `ConnectionError` variant (it is an app protocol concept, not a transport one) —
/// each `run_and_report*`/guard builds that text inline with the peer id interpolated, so the
/// match here is by substring on a phrase THIS VERY MODULE controls, not a heuristic
/// on third-party text.
pub(crate) fn classify_sync_error(error: &P2pError) -> Option<SyncErrorCode> {
    match error {
        P2pError::Timeout => Some(SyncErrorCode::Timeout),
        P2pError::PeerDisconnected(_) => Some(SyncErrorCode::ConnectionLost),
        P2pError::StreamFailed(msg) if msg.contains("already in progress") => {
            Some(SyncErrorCode::Busy)
        }
        P2pError::StreamFailed(msg) if msg == PEER_COMIC_NOT_FOUND_REASON => {
            Some(SyncErrorCode::ComicNotFound)
        }
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn classifies_transport_errors_by_variant() {
        assert_eq!(
            classify_sync_error(&P2pError::Timeout),
            Some(SyncErrorCode::Timeout)
        );
        assert_eq!(
            classify_sync_error(&P2pError::PeerDisconnected("reset".into())),
            Some(SyncErrorCode::ConnectionLost)
        );
    }

    #[test]
    fn classifies_the_strings_this_app_controls() {
        assert_eq!(
            classify_sync_error(&P2pError::StreamFailed(
                "sync with peer-a already in progress".into()
            )),
            Some(SyncErrorCode::Busy)
        );
        assert_eq!(
            classify_sync_error(&P2pError::StreamFailed(PEER_COMIC_NOT_FOUND_REASON.into())),
            Some(SyncErrorCode::ComicNotFound)
        );
    }

    /// The comic reason is matched by exact equality: a peer cannot trigger it by embedding the
    /// phrase in a longer message.
    #[test]
    fn does_not_guess_a_code_from_look_alike_errors() {
        let look_alikes = [
            P2pError::StreamFailed(format!("error: {PEER_COMIC_NOT_FOUND_REASON}")),
            P2pError::StreamFailed(format!("{PEER_COMIC_NOT_FOUND_REASON}!")),
            P2pError::StreamFailed("connection timed out".into()),
            P2pError::StreamFailed(String::new()),
            P2pError::StartupFailed("already in progress".into()),
        ];

        for error in look_alikes {
            assert_eq!(classify_sync_error(&error), None, "{error:?}");
        }
    }

    /// Wire contract with Kotlin (`SyncProtocolError.fromCode`).
    #[test]
    fn serializes_each_code_in_snake_case() {
        let codes = [
            (SyncErrorCode::Busy, "\"busy\""),
            (SyncErrorCode::Timeout, "\"timeout\""),
            (SyncErrorCode::ConnectionLost, "\"connection_lost\""),
            (SyncErrorCode::ChecksumMismatch, "\"checksum_mismatch\""),
            (SyncErrorCode::ComicNotFound, "\"comic_not_found\""),
        ];

        for (code, expected) in codes {
            assert_eq!(serde_json::to_string(&code).unwrap(), expected);
        }
    }
}
