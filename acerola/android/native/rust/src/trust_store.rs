use std::{collections::HashSet, path::Path, sync::Arc};

use acerola_p2p::api::{guard::TrustedPeerStore, protocol::EventEmitter};
use async_trait::async_trait;
use tokio::sync::RwLock;

use crate::callbacks::SecureBlobStore;

const PEER_TRUSTED_FIRST_TIME_EVENT: &str = "peer:trusted_first_time";
const TRUSTED_KEY: &str = "trusted";
const BLOCKED_KEY: &str = "blocked";

/// `TrustedPeerStore` implementation that persists via [`SecureBlobStore`] (Kotlin,
/// `EncryptedSharedPreferences` protected by the Android Keystore) instead of text files
/// (one id per line) — keeps TOFU trust permanent across process restarts and across
/// mode switches (local/relay), now protected at rest.
///
/// When registering a peer as trusted for the first time, emits the
/// `peer:trusted_first_time` event through the same `P2PCallback` channel, since the lib
/// (`TofuGuard`) does not expose its own hook for that moment.
pub(crate) struct SecureTrustedStore {
    store: Arc<dyn SecureBlobStore>,
    trusted: RwLock<HashSet<String>>,
    blocked: HashSet<String>,
    emit: EventEmitter,
}

impl SecureTrustedStore {
    /// `legacy_dir`, if given and still holding `trusted.txt`/`blocked.txt` (old format,
    /// plain text with one id per line), has its content migrated to the secure storage
    /// once — without this, the existing TOFU trust list would be lost on the first update and
    /// every already paired peer would ask for confirmation again.
    pub(crate) fn open(
        store: Arc<dyn SecureBlobStore>,
        emit: EventEmitter,
        legacy_dir: Option<&Path>,
    ) -> Self {
        if let Some(legacy_dir) = legacy_dir {
            Self::migrate_legacy_files(&store, legacy_dir);
        }

        let trusted = Self::read_set(&store, TRUSTED_KEY);
        let blocked = Self::read_set(&store, BLOCKED_KEY);

        Self {
            store,
            trusted: RwLock::new(trusted),
            blocked,
            emit,
        }
    }

    fn migrate_legacy_files(store: &Arc<dyn SecureBlobStore>, legacy_dir: &Path) {
        Self::migrate_legacy_file(store, &legacy_dir.join("trusted.txt"), TRUSTED_KEY);
        Self::migrate_legacy_file(store, &legacy_dir.join("blocked.txt"), BLOCKED_KEY);
    }

    /// Only migrates if the secure storage confirms (`Ok(None)`) that the key is genuinely
    /// empty — on a real backend failure (`Err`), it neither migrates nor deletes the legacy
    /// file, so as not to risk losing the only good data that still exists.
    fn migrate_legacy_file(store: &Arc<dyn SecureBlobStore>, path: &Path, key: &str) {
        match store.load_blob(key.to_string()) {
            Ok(None) => {
                let legacy = match crate::fsutil::read_optional(path) {
                    Ok(legacy) => legacy,
                    Err(err) => {
                        // The file is the only copy: kept for the next start.
                        tracing::error!(layer = "storage", key, error = %err, "failed to read legacy file");
                        return;
                    }
                };
                if let Some(bytes) = legacy {
                    let set: HashSet<String> = String::from_utf8_lossy(&bytes)
                        .lines()
                        .map(str::trim)
                        .filter(|line| !line.is_empty())
                        .map(str::to_string)
                        .collect();

                    match serde_json::to_vec(&set) {
                        Ok(json) => {
                            if let Err(err) = store.save_blob(key.to_string(), json) {
                                tracing::error!(layer = "storage", key, error = %err, "failed to migrate legacy file");
                                return;
                            }
                        }
                        Err(err) => {
                            tracing::error!(layer = "storage", key, error = ?err, "failed to encode migrated set");
                            return;
                        }
                    }
                }
                std::fs::remove_file(path).ok();
            }
            Ok(Some(_)) => {
                // Already migrated in a previous run — just clean up the old file.
                std::fs::remove_file(path).ok();
            }
            Err(err) => {
                tracing::error!(layer = "storage", key, error = %err, "secure store unavailable, skipping legacy migration");
            }
        }
    }

    fn read_set(store: &Arc<dyn SecureBlobStore>, key: &str) -> HashSet<String> {
        match store.load_blob(key.to_string()) {
            Ok(Some(bytes)) => serde_json::from_slice(&bytes).unwrap_or_default(),
            Ok(None) => HashSet::new(),
            Err(err) => {
                tracing::error!(layer = "storage", key, error = %err, "failed to load set, starting empty");
                HashSet::new()
            }
        }
    }

    /// Removes a peer from the trusted list — used when the user unpairs a
    /// device from the UI. Does not touch `blocked`, only undoes the granted trust: if that
    /// peer tries to connect again later, it goes through the same TOFU flow as a new peer
    /// (see `TofuGuard::into_validator` in acerola-p2p — it recognizes and re-trusts
    /// automatically, exactly as it would with a never-seen device).
    pub(crate) async fn remove(&self, id: &str) {
        let mut trusted = self.trusted.write().await;
        trusted.remove(id);
        self.write_set(TRUSTED_KEY, &trusted);
    }

    fn write_set(&self, key: &str, set: &HashSet<String>) {
        match serde_json::to_vec(set) {
            Ok(bytes) => {
                if let Err(err) = self.store.save_blob(key.to_string(), bytes) {
                    tracing::error!(layer = "storage", key, error = %err, "failed to persist blob");
                }
            }
            Err(err) => {
                tracing::error!(layer = "storage", key, error = ?err, "failed to encode set");
            }
        }
    }
}

#[async_trait]
impl TrustedPeerStore for SecureTrustedStore {
    async fn insert(&self, id: &str) {
        let mut trusted = self.trusted.write().await;
        if trusted.contains(id) {
            return;
        }

        trusted.insert(id.to_string());
        self.write_set(TRUSTED_KEY, &trusted);
        drop(trusted);

        (self.emit)(PEER_TRUSTED_FIRST_TIME_EVENT, id.to_string());
    }

    async fn contains(&self, id: &str) -> bool {
        self.trusted.read().await.contains(id)
    }

    async fn is_blocked(&self, id: &str) -> bool {
        self.blocked.contains(id)
    }
}

#[cfg(test)]
mod tests {
    use std::{collections::HashMap, sync::Mutex as StdMutex};

    use super::*;
    use crate::callbacks::{SecureBlobStore, SecureBlobStoreError};

    struct FakeBlobStore {
        data: StdMutex<HashMap<String, Vec<u8>>>,
    }

    impl FakeBlobStore {
        fn new() -> Self {
            Self {
                data: StdMutex::new(HashMap::new()),
            }
        }
    }

    impl SecureBlobStore for FakeBlobStore {
        fn save_blob(&self, key: String, value: Vec<u8>) -> Result<(), SecureBlobStoreError> {
            self.data.lock().unwrap().insert(key, value);
            Ok(())
        }

        fn load_blob(&self, key: String) -> Result<Option<Vec<u8>>, SecureBlobStoreError> {
            Ok(self.data.lock().unwrap().get(&key).cloned())
        }

        fn clear_blob(&self, key: String) -> Result<(), SecureBlobStoreError> {
            self.data.lock().unwrap().remove(&key);
            Ok(())
        }
    }

    fn noop_emitter() -> EventEmitter {
        Arc::new(|_event, _data| {})
    }

    #[tokio::test]
    async fn remove_forgets_a_trusted_peer() {
        let store = SecureTrustedStore::open(Arc::new(FakeBlobStore::new()), noop_emitter(), None);
        store.insert("peer-a").await;
        assert!(store.contains("peer-a").await);

        store.remove("peer-a").await;

        assert!(!store.contains("peer-a").await);
    }

    #[tokio::test]
    async fn remove_only_affects_the_given_peer() {
        let store = SecureTrustedStore::open(Arc::new(FakeBlobStore::new()), noop_emitter(), None);
        store.insert("peer-a").await;
        store.insert("peer-b").await;

        store.remove("peer-a").await;

        assert!(!store.contains("peer-a").await);
        assert!(store.contains("peer-b").await);
    }

    #[tokio::test]
    async fn remove_persists_across_reopen() {
        let blob_store: Arc<dyn SecureBlobStore> = Arc::new(FakeBlobStore::new());

        let store = SecureTrustedStore::open(Arc::clone(&blob_store), noop_emitter(), None);
        store.insert("peer-a").await;
        store.insert("peer-b").await;
        store.remove("peer-a").await;

        let reopened = SecureTrustedStore::open(blob_store, noop_emitter(), None);
        assert!(!reopened.contains("peer-a").await);
        assert!(reopened.contains("peer-b").await);
    }

    #[tokio::test]
    async fn removing_an_unknown_peer_is_a_no_op() {
        let store = SecureTrustedStore::open(Arc::new(FakeBlobStore::new()), noop_emitter(), None);

        store.remove("never-existed").await;

        assert!(!store.contains("never-existed").await);
    }

    /// A backend that cannot write, and optionally cannot read either.
    struct BrokenBlobStore {
        load_fails: bool,
    }

    fn broken() -> SecureBlobStoreError {
        SecureBlobStoreError::AccessFailed {
            reason: "keystore unavailable".to_string(),
        }
    }

    impl SecureBlobStore for BrokenBlobStore {
        fn save_blob(&self, _key: String, _value: Vec<u8>) -> Result<(), SecureBlobStoreError> {
            Err(broken())
        }

        fn load_blob(&self, _key: String) -> Result<Option<Vec<u8>>, SecureBlobStoreError> {
            if self.load_fails {
                Err(broken())
            } else {
                Ok(None)
            }
        }

        fn clear_blob(&self, _key: String) -> Result<(), SecureBlobStoreError> {
            Err(broken())
        }
    }

    /// A directory holding the two legacy plain-text lists, removed on drop.
    struct LegacyDir(std::path::PathBuf);

    impl LegacyDir {
        fn new(test: &str, trusted: &[u8], blocked: &[u8]) -> Self {
            let path = std::env::temp_dir().join(format!(
                "acerola-legacy-trust-{test}-{}",
                std::process::id()
            ));
            std::fs::create_dir_all(&path).unwrap();
            std::fs::write(path.join("trusted.txt"), trusted).unwrap();
            std::fs::write(path.join("blocked.txt"), blocked).unwrap();
            Self(path)
        }

        fn has(&self, file: &str) -> bool {
            self.0.join(file).exists()
        }
    }

    impl Drop for LegacyDir {
        fn drop(&mut self) {
            std::fs::remove_dir_all(&self.0).ok();
        }
    }

    fn recording_emitter() -> (EventEmitter, Arc<StdMutex<Vec<(String, String)>>>) {
        let events: Arc<StdMutex<Vec<(String, String)>>> = Arc::default();
        let sink = Arc::clone(&events);
        let emit: EventEmitter = Arc::new(move |event: &str, data: String| {
            sink.lock().unwrap().push((event.to_string(), data));
        });
        (emit, events)
    }

    /// Messy input (CRLF, padding, blank lines) and no "first time" event: these peers were
    /// already trusted before the update.
    #[tokio::test]
    async fn open_migrates_the_legacy_lists_silently_and_deletes_the_files() {
        let legacy = LegacyDir::new(
            "migrate",
            b"peer-a\r\n\r\n  peer-b  \r\n   \r\n",
            b"intruder\n",
        );
        let (emit, events) = recording_emitter();

        let store = SecureTrustedStore::open(Arc::new(FakeBlobStore::new()), emit, Some(&legacy.0));

        assert!(store.contains("peer-a").await);
        assert!(store.contains("peer-b").await);
        assert!(!store.contains("").await);
        assert!(!store.contains("intruder").await);
        assert!(store.is_blocked("intruder").await);
        assert!(!store.is_blocked("peer-a").await);
        assert!(events.lock().unwrap().is_empty());
        assert!(!legacy.has("trusted.txt"));
        assert!(!legacy.has("blocked.txt"));
    }

    #[tokio::test]
    async fn open_keeps_the_valid_lines_of_a_legacy_list_with_invalid_utf8() {
        let legacy = LegacyDir::new("utf8", b"peer-a\n\xff\xfe\npeer-b\n", b"");

        let store = SecureTrustedStore::open(
            Arc::new(FakeBlobStore::new()),
            noop_emitter(),
            Some(&legacy.0),
        );

        assert!(store.contains("peer-a").await);
        assert!(store.contains("peer-b").await);
    }

    /// A stale legacy file must not bring back a peer the user already removed.
    #[tokio::test]
    async fn open_never_overwrites_the_secure_list_with_the_legacy_one() {
        let legacy = LegacyDir::new("keep-current", b"removed-peer\n", b"");
        let blob_store = Arc::new(FakeBlobStore::new());
        blob_store
            .save_blob(TRUSTED_KEY.to_string(), br#"["current-peer"]"#.to_vec())
            .unwrap();

        let store = SecureTrustedStore::open(blob_store, noop_emitter(), Some(&legacy.0));

        assert!(store.contains("current-peer").await);
        assert!(!store.contains("removed-peer").await);
        assert!(!legacy.has("trusted.txt"));
    }

    #[test]
    fn open_keeps_the_legacy_files_when_the_secure_store_cannot_be_used() {
        for load_fails in [true, false] {
            let legacy = LegacyDir::new(&format!("broken-{load_fails}"), b"peer-a\n", b"peer-x\n");

            SecureTrustedStore::open(
                Arc::new(BrokenBlobStore { load_fails }),
                noop_emitter(),
                Some(&legacy.0),
            );

            assert!(legacy.has("trusted.txt"), "load_fails = {load_fails}");
            assert!(legacy.has("blocked.txt"), "load_fails = {load_fails}");
        }
    }

    #[tokio::test]
    async fn insert_announces_a_peer_only_the_first_time() {
        let (emit, events) = recording_emitter();
        let store = SecureTrustedStore::open(Arc::new(FakeBlobStore::new()), emit, None);

        store.insert("peer-a").await;
        store.insert("peer-a").await;

        assert_eq!(
            *events.lock().unwrap(),
            [(
                PEER_TRUSTED_FIRST_TIME_EVENT.to_string(),
                "peer-a".to_string()
            )]
        );
    }

    #[tokio::test]
    async fn a_corrupted_list_trusts_nobody() {
        let blob_store = Arc::new(FakeBlobStore::new());
        blob_store
            .save_blob(TRUSTED_KEY.to_string(), b"peer-a".to_vec())
            .unwrap();

        let store = SecureTrustedStore::open(blob_store, noop_emitter(), None);

        assert!(!store.contains("peer-a").await);
    }

    /// Root reads everything whatever the permissions, so there is nothing to check there.
    #[cfg(unix)]
    #[test]
    fn an_unreadable_legacy_file_is_kept() {
        use std::os::unix::fs::PermissionsExt;

        let legacy = LegacyDir::new("unreadable", b"peer-a\n", b"");
        let path = legacy.0.join("trusted.txt");
        std::fs::set_permissions(&path, std::fs::Permissions::from_mode(0o000)).unwrap();
        if std::fs::read(&path).is_ok() {
            return;
        }
        let store: Arc<dyn SecureBlobStore> = Arc::new(FakeBlobStore::new());

        SecureTrustedStore::migrate_legacy_file(&store, &path, TRUSTED_KEY);

        assert!(path.exists());
        assert!(store.load_blob(TRUSTED_KEY.to_string()).unwrap().is_none());
    }
}
