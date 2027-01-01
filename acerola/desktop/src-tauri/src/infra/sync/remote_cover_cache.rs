use std::{
    io,
    path::PathBuf,
    sync::atomic::{AtomicU64, Ordering},
};

use crate::infra::hash::sha256_hex;

/// Covers of other devices already downloaded, in `<app_data_dir>/remote_covers` (never the user's
/// tree). Survives restarts: a cover is only downloaded again when its version changes.
#[derive(Clone)]
pub struct RemoteCoverCache {
    dir: PathBuf,
}

impl RemoteCoverCache {
    pub fn new(dir: PathBuf) -> Self {
        Self { dir }
    }

    /// Hash of the raw names: replacing special characters made different titles share a file.
    fn key(peer_id: &str, comic_name: &str) -> String {
        sha256_hex(format!("{peer_id}\n{comic_name}").as_bytes())[..32].to_string()
    }

    /// Path of this exact version, if it was already downloaded. Version 0 means "unknown".
    pub async fn find(
        &self, peer_id: &str, comic_name: &str, cover_version: i64,
    ) -> Option<String> {
        if cover_version == 0 {
            return None;
        }
        let path = self.dir.join(format!("{}_{cover_version}.jpg", Self::key(peer_id, comic_name)));
        let metadata = tokio::fs::metadata(&path).await.ok()?;
        (metadata.is_file() && metadata.len() > 0).then(|| path.to_string_lossy().to_string())
    }

    /// Writes to a temporary file and renames it, so `find` never sees half a cover.
    pub async fn save(
        &self, peer_id: &str, comic_name: &str, cover_version: i64, bytes: &[u8],
    ) -> io::Result<String> {
        static NEXT_TEMP: AtomicU64 = AtomicU64::new(0);

        tokio::fs::create_dir_all(&self.dir).await?;
        let key = Self::key(peer_id, comic_name);
        let file_name = format!("{key}_{cover_version}.jpg");
        let path = self.dir.join(&file_name);
        let temp =
            self.dir.join(format!("{key}.{}.tmp", NEXT_TEMP.fetch_add(1, Ordering::Relaxed)));

        let written = match tokio::fs::write(&temp, bytes).await {
            Ok(()) => tokio::fs::rename(&temp, &path).await,
            Err(error) => Err(error),
        };
        if let Err(error) = written {
            let _ = tokio::fs::remove_file(&temp).await;
            return Err(error);
        }

        self.remove_stale(peer_id, &key, &file_name).await;
        Ok(path.to_string_lossy().to_string())
    }

    /// Best-effort: drops older versions of this cover and this peer's files in the previous
    /// naming (`<peer>_<title>_<version>.jpg`), which nothing reads anymore.
    async fn remove_stale(&self, peer_id: &str, key: &str, current: &str) {
        let (same_cover, previous_naming) = (format!("{key}_"), format!("{peer_id}_"));
        let Ok(mut entries) = tokio::fs::read_dir(&self.dir).await else { return };
        while let Ok(Some(entry)) = entries.next_entry().await {
            let name = entry.file_name().to_string_lossy().to_string();
            if name != current
                && (name.starts_with(&same_cover) || name.starts_with(&previous_naming))
            {
                let _ = tokio::fs::remove_file(entry.path()).await;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn cache() -> (RemoteCoverCache, tempfile::TempDir) {
        let dir = tempfile::tempdir().unwrap();
        (RemoteCoverCache::new(dir.path().join("remote_covers")), dir)
    }

    fn file_count(cache: &RemoteCoverCache) -> usize {
        std::fs::read_dir(&cache.dir).unwrap().count()
    }

    #[tokio::test]
    async fn finds_only_the_saved_version_of_the_saved_cover() {
        let (cache, _dir) = cache();
        assert_eq!(cache.find("peer", "Berserk", 7).await, None);

        let path = cache.save("peer", "Berserk", 7, b"cover").await.unwrap();

        assert_eq!(cache.find("peer", "Berserk", 7).await, Some(path));
        assert_eq!(cache.find("peer", "Berserk", 8).await, None);
        assert_eq!(cache.find("other", "Berserk", 7).await, None);
    }

    #[tokio::test]
    async fn titles_with_only_special_characters_do_not_share_a_file() {
        let (cache, _dir) = cache();
        let first = cache.save("peer", "進撃", 7, b"first").await.unwrap();
        let second = cache.save("peer", "巨人", 7, b"second").await.unwrap();

        assert_eq!(std::fs::read(first).unwrap(), b"first");
        assert_eq!(std::fs::read(second).unwrap(), b"second");
    }

    #[tokio::test]
    async fn a_new_version_replaces_the_old_file_and_the_previous_naming() {
        let (cache, _dir) = cache();
        cache.save("peer", "Berserk", 7, b"old").await.unwrap();
        cache.save("peer", "Claymore", 1, b"kept").await.unwrap();
        std::fs::write(cache.dir.join("peer_Berserk_6.jpg"), b"previous naming").unwrap();

        cache.save("peer", "Berserk", 8, b"new").await.unwrap();

        assert_eq!(cache.find("peer", "Berserk", 7).await, None);
        assert!(cache.find("peer", "Berserk", 8).await.is_some());
        assert!(cache.find("peer", "Claymore", 1).await.is_some());
        assert_eq!(file_count(&cache), 2);
    }

    #[tokio::test]
    async fn an_unknown_version_is_never_served_from_the_cache() {
        let (cache, _dir) = cache();
        cache.save("peer", "Berserk", 0, b"cover").await.unwrap();

        assert_eq!(cache.find("peer", "Berserk", 0).await, None);
    }
}
