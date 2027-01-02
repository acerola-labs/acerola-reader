use std::{path::Path, sync::Arc};

use acerola_p2p::api::{
    error::P2pError,
    identity::DeviceInfo,
    peer::{PeerAddr, PeerIdentity},
    storage::P2PStorage,
};
use async_trait::async_trait;
use tokio::sync::RwLock;

use crate::callbacks::SecureBlobStore;

const IDENTITY_KEY: &str = "identity";
const PEERS_KEY: &str = "peers";
const DEVICE_INFO_KEY: &str = "device_info";
const IROH_SERVICES_TICKET_KEY: &str = "iroh_services_ticket";

/// `P2PStorage` implementation that persists via [`SecureBlobStore`] (Kotlin,
/// `EncryptedSharedPreferences` protected by the Android Keystore) instead of plain-text
/// files — see `callbacks::SecureBlobStore`. Keys: `"identity"` (node seed) and `"peers"`
/// (cache of known `PeerAddr`s, encoded as JSON before becoming a blob).
pub(crate) struct SecureP2pStorage {
    store: Arc<dyn SecureBlobStore>,
    peers_cache: RwLock<Vec<PeerAddr>>,
    device_info_cache: RwLock<Vec<(PeerIdentity, DeviceInfo)>>,
}

impl SecureP2pStorage {
    /// `legacy_dir`, if given and still holding `identity.seed`/`peers.json` (old plain-text
    /// format, from before the migration to `SecureBlobStore`), has its content migrated to the
    /// secure storage once — without this, anyone who had already paired devices would lose the
    /// current P2P identity on the first update and need to re-pair everything from scratch.
    pub(crate) fn open(store: Arc<dyn SecureBlobStore>, legacy_dir: Option<&Path>) -> Self {
        if let Some(legacy_dir) = legacy_dir {
            Self::migrate_legacy_files(&store, legacy_dir);
        }

        // A real backend failure on the initial peer cache load is not fatal (the node still
        // starts, just without the known addresses) — but it must show up in the log, not silently
        // become "no known peers".
        let peers_cache = match store.load_blob(PEERS_KEY.to_string()) {
            Ok(Some(bytes)) => serde_json::from_slice(&bytes).unwrap_or_default(),
            Ok(None) => Vec::new(),
            Err(err) => {
                tracing::error!(layer = "storage", error = %err, "failed to load cached peers, starting empty");
                Vec::new()
            }
        };

        let device_info_cache = match store.load_blob(DEVICE_INFO_KEY.to_string()) {
            Ok(Some(bytes)) => serde_json::from_slice(&bytes).unwrap_or_default(),
            Ok(None) => Vec::new(),
            Err(err) => {
                tracing::error!(layer = "storage", error = %err, "failed to load cached device info, starting empty");
                Vec::new()
            }
        };

        Self {
            store,
            peers_cache: RwLock::new(peers_cache),
            device_info_cache: RwLock::new(device_info_cache),
        }
    }

    /// Removes a peer from the known address cache — used when the user unpairs
    /// a device from the UI. `get_paired_peers` (see `api.rs`) reads exactly from this cache,
    /// not from `trust_store`, so without this the peer would vanish from trust but keep
    /// showing up in the paired list.
    pub(crate) async fn remove_peer(&self, id: &str) -> Result<(), P2pError> {
        let mut peers = self.peers_cache.write().await;
        peers.retain(|cached| cached.id.id != id);

        let bytes = serde_json::to_vec(&*peers).map_err(|err| {
            P2pError::StartupFailed(format!("failed to encode peer cache: {err}"))
        })?;

        self.store
            .save_blob(PEERS_KEY.to_string(), bytes)
            .map_err(|err| P2pError::StartupFailed(format!("failed to save peer cache: {err}")))?;

        // Also clears the persisted name — without this, re-pairing the same `id` would make the
        // old name "come back" before the next handshake actually updates it.
        let mut device_info = self.device_info_cache.write().await;
        device_info.retain(|(cached_id, _)| cached_id.id != id);

        let bytes = serde_json::to_vec(&*device_info).map_err(|err| {
            P2pError::StartupFailed(format!("failed to encode device info cache: {err}"))
        })?;

        self.store
            .save_blob(DEVICE_INFO_KEY.to_string(), bytes)
            .map_err(|err| {
                P2pError::StartupFailed(format!("failed to save device info cache: {err}"))
            })
    }

    /// Persists the user's account ticket on `services.iroh.computer` (pasted by them on the
    /// network settings screen) in the same vault as the P2P identity — never in DataStore
    /// (which is unencrypted by default). Only takes effect on the next app start, same
    /// rule as the other relay sources (the lib does not support switching relay at runtime).
    pub(crate) fn save_iroh_services_ticket(&self, ticket: &str) -> Result<(), P2pError> {
        self.store
            .save_blob(
                IROH_SERVICES_TICKET_KEY.to_string(),
                ticket.as_bytes().to_vec(),
            )
            .map_err(|err| {
                P2pError::StartupFailed(format!("failed to save Iroh Services ticket: {err}"))
            })
    }

    /// `None` when the user never pasted a ticket, or when the blob exists but does not decode
    /// as UTF-8 (corrupted) — treated as "not configured" instead of propagating an error, since
    /// an unavailable Iroh public network should not block the rest of the P2P network.
    pub(crate) fn load_iroh_services_ticket(&self) -> Result<Option<String>, P2pError> {
        let bytes = self
            .store
            .load_blob(IROH_SERVICES_TICKET_KEY.to_string())
            .map_err(|err| {
                P2pError::StartupFailed(format!("failed to load Iroh Services ticket: {err}"))
            })?;

        Ok(bytes.and_then(|bytes| String::from_utf8(bytes).ok()))
    }

    /// Removes the saved ticket — used when the user turns the source off or replaces it with a new one.
    pub(crate) fn clear_iroh_services_ticket(&self) -> Result<(), P2pError> {
        self.store
            .clear_blob(IROH_SERVICES_TICKET_KEY.to_string())
            .map_err(|err| {
                P2pError::StartupFailed(format!("failed to clear Iroh Services ticket: {err}"))
            })
    }

    fn migrate_legacy_files(store: &Arc<dyn SecureBlobStore>, legacy_dir: &Path) {
        Self::migrate_legacy_file(store, &legacy_dir.join("identity.seed"), IDENTITY_KEY);
        Self::migrate_legacy_file(store, &legacy_dir.join("peers.json"), PEERS_KEY);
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
                    if let Err(err) = store.save_blob(key.to_string(), bytes) {
                        tracing::error!(layer = "storage", key, error = %err, "failed to migrate legacy file");
                        return;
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
}

#[async_trait]
impl P2PStorage for SecureP2pStorage {
    async fn save_identity(&self, secret: &[u8]) -> Result<(), P2pError> {
        self.store
            .save_blob(IDENTITY_KEY.to_string(), secret.to_vec())
            .map_err(|err| P2pError::StartupFailed(format!("failed to save identity: {err}")))
    }

    async fn load_identity(&self) -> Result<Option<Vec<u8>>, P2pError> {
        self.store
            .load_blob(IDENTITY_KEY.to_string())
            .map_err(|err| P2pError::StartupFailed(format!("failed to load identity: {err}")))
    }

    async fn save_peer(&self, peer: &PeerAddr) -> Result<(), P2pError> {
        let mut peers = self.peers_cache.write().await;
        match peers.iter_mut().find(|cached| cached.id == peer.id) {
            Some(cached) => *cached = peer.clone(),
            None => peers.push(peer.clone()),
        }

        let bytes = serde_json::to_vec(&*peers).map_err(|err| {
            P2pError::StartupFailed(format!("failed to encode peer cache: {err}"))
        })?;

        self.store
            .save_blob(PEERS_KEY.to_string(), bytes)
            .map_err(|err| P2pError::StartupFailed(format!("failed to save peer cache: {err}")))
    }

    async fn load_peers(&self) -> Result<Vec<PeerAddr>, P2pError> {
        Ok(self.peers_cache.read().await.clone())
    }

    async fn save_device_info(
        &self,
        peer: &PeerIdentity,
        info: &DeviceInfo,
    ) -> Result<(), P2pError> {
        let mut device_info = self.device_info_cache.write().await;
        match device_info
            .iter_mut()
            .find(|(cached_id, _)| cached_id.id == peer.id)
        {
            Some(entry) => entry.1 = info.clone(),
            None => device_info.push((peer.clone(), info.clone())),
        }

        let bytes = serde_json::to_vec(&*device_info).map_err(|err| {
            P2pError::StartupFailed(format!("failed to encode device info cache: {err}"))
        })?;

        self.store
            .save_blob(DEVICE_INFO_KEY.to_string(), bytes)
            .map_err(|err| {
                P2pError::StartupFailed(format!("failed to save device info cache: {err}"))
            })
    }

    async fn load_device_info(&self) -> Result<Vec<(PeerIdentity, DeviceInfo)>, P2pError> {
        Ok(self.device_info_cache.read().await.clone())
    }
}

/// Local newtype around `Arc<SecureP2pStorage>` — Rust's coherence rules do not
/// allow implementing a foreign trait (`P2PStorage`, from `acerola-p2p`) directly for
/// `Arc<SecureP2pStorage>`, since `Arc` is also foreign (it is not a "fundamental" type
/// like `Box`). With this local wrapper, the SAME instance can be passed to the builder (which
/// requires ownership) while another reference stays alive in `P2PNode` to query later — e.g. to
/// list who was already paired, since the handshake connection itself is just a ~2s "touch"
/// (exchanges PING/PONG/DeviceInfo and closes), not a persistent session.
pub(crate) struct SharedSecureP2pStorage(pub(crate) Arc<SecureP2pStorage>);

#[async_trait]
impl P2PStorage for SharedSecureP2pStorage {
    async fn save_identity(&self, secret: &[u8]) -> Result<(), P2pError> {
        self.0.save_identity(secret).await
    }

    async fn load_identity(&self) -> Result<Option<Vec<u8>>, P2pError> {
        self.0.load_identity().await
    }

    async fn save_peer(&self, peer: &PeerAddr) -> Result<(), P2pError> {
        self.0.save_peer(peer).await
    }

    async fn load_peers(&self) -> Result<Vec<PeerAddr>, P2pError> {
        self.0.load_peers().await
    }

    async fn save_device_info(
        &self,
        peer: &PeerIdentity,
        info: &DeviceInfo,
    ) -> Result<(), P2pError> {
        self.0.save_device_info(peer, info).await
    }

    async fn load_device_info(&self) -> Result<Vec<(PeerIdentity, DeviceInfo)>, P2pError> {
        self.0.load_device_info().await
    }
}

#[cfg(test)]
mod tests {
    use std::{collections::HashMap, sync::Mutex as StdMutex};

    use acerola_p2p::api::peer::PeerIdentity;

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

    fn make_peer(id: &str) -> PeerAddr {
        PeerAddr {
            id: PeerIdentity {
                id: id.to_string(),
                device_id: None,
            },
            addrs: Vec::new(),
        }
    }

    #[tokio::test]
    async fn remove_peer_forgets_a_cached_address() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);
        storage.save_peer(&make_peer("peer-a")).await.unwrap();

        storage.remove_peer("peer-a").await.unwrap();

        let remaining = storage.load_peers().await.unwrap();
        assert!(remaining.is_empty());
    }

    #[tokio::test]
    async fn remove_peer_only_affects_the_given_peer() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);
        storage.save_peer(&make_peer("peer-a")).await.unwrap();
        storage.save_peer(&make_peer("peer-b")).await.unwrap();

        storage.remove_peer("peer-a").await.unwrap();

        let remaining = storage.load_peers().await.unwrap();
        assert_eq!(remaining.len(), 1);
        assert_eq!(remaining[0].id.id, "peer-b");
    }

    #[tokio::test]
    async fn remove_peer_persists_across_reopen() {
        let blob_store: Arc<dyn SecureBlobStore> = Arc::new(FakeBlobStore::new());

        let storage = SecureP2pStorage::open(Arc::clone(&blob_store), None);
        storage.save_peer(&make_peer("peer-a")).await.unwrap();
        storage.save_peer(&make_peer("peer-b")).await.unwrap();
        storage.remove_peer("peer-a").await.unwrap();

        let reopened = SecureP2pStorage::open(blob_store, None);
        let remaining = reopened.load_peers().await.unwrap();
        assert_eq!(remaining.len(), 1);
        assert_eq!(remaining[0].id.id, "peer-b");
    }

    #[tokio::test]
    async fn removing_an_unknown_peer_is_a_no_op() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);
        storage.save_peer(&make_peer("peer-a")).await.unwrap();

        storage.remove_peer("never-existed").await.unwrap();

        let remaining = storage.load_peers().await.unwrap();
        assert_eq!(remaining.len(), 1);
    }

    fn make_device_info(name: &str) -> DeviceInfo {
        DeviceInfo {
            name: name.to_string(),
            os: "android".to_string(),
            version: "1.0.0".to_string(),
        }
    }

    #[tokio::test]
    async fn device_info_persists_across_reopen() {
        let blob_store: Arc<dyn SecureBlobStore> = Arc::new(FakeBlobStore::new());

        let storage = SecureP2pStorage::open(Arc::clone(&blob_store), None);
        storage
            .save_device_info(
                &make_peer("peer-a").id,
                &make_device_info("Pixel do Vinicius"),
            )
            .await
            .unwrap();

        let reopened = SecureP2pStorage::open(blob_store, None);
        let loaded = reopened.load_device_info().await.unwrap();
        assert_eq!(loaded.len(), 1);
        assert_eq!(loaded[0].0.id, "peer-a");
        assert_eq!(loaded[0].1.name, "Pixel do Vinicius");
    }

    #[tokio::test]
    async fn save_device_info_upserts_by_id_instead_of_duplicating() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);

        storage
            .save_device_info(&make_peer("peer-a").id, &make_device_info("old-name"))
            .await
            .unwrap();
        storage
            .save_device_info(&make_peer("peer-a").id, &make_device_info("new-name"))
            .await
            .unwrap();

        let loaded = storage.load_device_info().await.unwrap();
        assert_eq!(loaded.len(), 1);
        assert_eq!(loaded[0].1.name, "new-name");
    }

    #[test]
    fn iroh_services_ticket_roundtrips_through_the_secure_store() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);

        assert_eq!(storage.load_iroh_services_ticket().unwrap(), None);

        storage
            .save_iroh_services_ticket("services-fake-ticket")
            .unwrap();
        assert_eq!(
            storage.load_iroh_services_ticket().unwrap(),
            Some("services-fake-ticket".to_string())
        );
    }

    #[test]
    fn clear_iroh_services_ticket_removes_it_and_is_idempotent() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);

        storage
            .save_iroh_services_ticket("services-fake-ticket")
            .unwrap();
        storage.clear_iroh_services_ticket().unwrap();
        assert_eq!(storage.load_iroh_services_ticket().unwrap(), None);

        // Calling again with nothing saved is not an error.
        storage.clear_iroh_services_ticket().unwrap();
    }

    #[tokio::test]
    async fn remove_peer_also_forgets_its_persisted_device_name() {
        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), None);
        storage.save_peer(&make_peer("peer-a")).await.unwrap();
        storage
            .save_device_info(
                &make_peer("peer-a").id,
                &make_device_info("Pixel do Vinicius"),
            )
            .await
            .unwrap();

        storage.remove_peer("peer-a").await.unwrap();

        assert!(storage.load_device_info().await.unwrap().is_empty());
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

    /// A directory holding the two legacy plain-text files, removed on drop.
    struct LegacyDir(std::path::PathBuf);

    impl LegacyDir {
        fn new(test: &str) -> Self {
            let path = std::env::temp_dir().join(format!(
                "acerola-legacy-storage-{test}-{}",
                std::process::id()
            ));
            std::fs::create_dir_all(&path).unwrap();
            std::fs::write(path.join("identity.seed"), b"legacy-seed").unwrap();
            let peers = serde_json::to_vec(&vec![make_peer("legacy-peer")]).unwrap();
            std::fs::write(path.join("peers.json"), peers).unwrap();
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

    #[tokio::test]
    async fn open_migrates_the_legacy_identity_and_peers_and_deletes_the_files() {
        let legacy = LegacyDir::new("migrate");

        let storage = SecureP2pStorage::open(Arc::new(FakeBlobStore::new()), Some(&legacy.0));

        assert_eq!(
            storage.load_identity().await.unwrap(),
            Some(b"legacy-seed".to_vec())
        );
        let peers = storage.load_peers().await.unwrap();
        assert_eq!(peers.len(), 1);
        assert_eq!(peers[0].id.id, "legacy-peer");
        assert!(!legacy.has("identity.seed"));
        assert!(!legacy.has("peers.json"));
    }

    #[tokio::test]
    async fn open_never_overwrites_the_secure_identity_with_the_legacy_one() {
        let legacy = LegacyDir::new("keep-current");
        let blob_store = Arc::new(FakeBlobStore::new());
        blob_store
            .save_blob(IDENTITY_KEY.to_string(), b"current-seed".to_vec())
            .unwrap();

        let storage = SecureP2pStorage::open(blob_store, Some(&legacy.0));

        assert_eq!(
            storage.load_identity().await.unwrap(),
            Some(b"current-seed".to_vec())
        );
        assert!(!legacy.has("identity.seed"));
    }

    #[test]
    fn open_keeps_the_legacy_files_when_the_secure_store_cannot_be_used() {
        for load_fails in [true, false] {
            let legacy = LegacyDir::new(&format!("broken-{load_fails}"));

            SecureP2pStorage::open(Arc::new(BrokenBlobStore { load_fails }), Some(&legacy.0));

            assert!(legacy.has("identity.seed"), "load_fails = {load_fails}");
            assert!(legacy.has("peers.json"), "load_fails = {load_fails}");
        }
    }

    /// A failing backend must surface as an error, never as "no identity yet" (which would make
    /// the node mint a new one and break every pairing).
    #[tokio::test]
    async fn backend_failures_are_reported_instead_of_looking_empty() {
        let storage = SecureP2pStorage::open(Arc::new(BrokenBlobStore { load_fails: true }), None);

        assert!(storage.load_identity().await.is_err());
        assert!(storage.save_identity(b"seed").await.is_err());
        assert!(storage.load_iroh_services_ticket().is_err());
        assert!(storage.clear_iroh_services_ticket().is_err());
        assert!(storage.save_peer(&make_peer("peer-a")).await.is_err());
    }

    #[tokio::test]
    async fn corrupted_blobs_open_as_empty_instead_of_failing() {
        let blob_store = Arc::new(FakeBlobStore::new());
        for key in [PEERS_KEY, DEVICE_INFO_KEY, IROH_SERVICES_TICKET_KEY] {
            blob_store
                .save_blob(key.to_string(), vec![0xff, 0xfe, b'{'])
                .unwrap();
        }

        let storage = SecureP2pStorage::open(blob_store, None);

        assert!(storage.load_peers().await.unwrap().is_empty());
        assert!(storage.load_device_info().await.unwrap().is_empty());
        assert_eq!(storage.load_iroh_services_ticket().unwrap(), None);
    }

    /// Root reads everything whatever the permissions, so there is nothing to check there.
    #[cfg(unix)]
    #[test]
    fn an_unreadable_legacy_file_is_kept() {
        use std::os::unix::fs::PermissionsExt;

        let legacy = LegacyDir::new("unreadable");
        let path = legacy.0.join("identity.seed");
        std::fs::set_permissions(&path, std::fs::Permissions::from_mode(0o000)).unwrap();
        if std::fs::read(&path).is_ok() {
            return;
        }
        let store: Arc<dyn SecureBlobStore> = Arc::new(FakeBlobStore::new());

        SecureP2pStorage::migrate_legacy_file(&store, &path, IDENTITY_KEY);

        assert!(path.exists());
        assert!(store.load_blob(IDENTITY_KEY.to_string()).unwrap().is_none());
    }
}
