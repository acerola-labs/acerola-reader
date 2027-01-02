use std::{
    future::Future,
    path::PathBuf,
    pin::Pin,
    sync::{Arc, Mutex, MutexGuard, PoisonError},
};

use tokio::{fs, sync::mpsc};

/// Represents a directory entry discovered during scanning.
///
/// Contains the directory path, the list of filtered files and the list of
/// immediate subdirectories.
pub struct DirectoryEntry {
    pub directory: PathBuf,
    pub files: Vec<PathBuf>,
    pub subdirs: Vec<PathBuf>,
}

/// Recursive file search engine for the filesystem.
///
/// `ScannerEngine` walks directory trees asynchronously, sending
/// notifications of found folders through a channel (`mpsc`).
pub struct ScannerEngine {
    /// Maximum allowed recursion depth. `None` means unlimited depth.
    pub max_depth: Option<usize>,
}

impl ScannerEngine {
    pub fn new() -> Self {
        Self { max_depth: None }
    }

    /// Starts the recursive scan from `root`.
    ///
    /// # Arguments
    /// * `root` - The starting point on the filesystem.
    /// * `tx` - Channel used to send the found results.
    /// * `filter` - Filter function deciding which files must be included in the scan.
    ///
    /// Returns the paths below `root` that exist but could not be read: what is inside them is
    /// unknown, not gone, even when the error is "not found" (a drive unplugged during the
    /// scan). Fails when `root` itself cannot be read.
    pub async fn scan<F>(
        &self, root: PathBuf, tx: mpsc::Sender<DirectoryEntry>, filter: F,
    ) -> Result<Vec<PathBuf>, std::io::Error>
    where
        F: Fn(&PathBuf) -> bool + Send + Sync + 'static,
    {
        let shared_filter = Arc::new(filter);
        let unreadable = Arc::new(Mutex::new(Vec::new()));
        self.walk(root, tx, 0, shared_filter, unreadable.clone()).await?;

        let paths = std::mem::take(&mut *lock(&unreadable));
        Ok(paths)
    }

    /// Internal recursive function that walks the directory tree.
    fn walk<F>(
        &self, path: PathBuf, tx: mpsc::Sender<DirectoryEntry>, depth: usize, filter: Arc<F>,
        unreadable: Arc<Mutex<Vec<PathBuf>>>,
    ) -> Pin<Box<dyn Future<Output = Result<bool, std::io::Error>> + Send + '_>>
    where
        F: Fn(&PathBuf) -> bool + Send + Sync + 'static,
    {
        Box::pin(async move {
            if let Some(max) = self.max_depth {
                if depth > max {
                    return Ok(false);
                }
            }

            let mut entries = fs::read_dir(&path).await?;
            let mut subdirs: Vec<PathBuf> = vec![];
            let mut files: Vec<PathBuf> = vec![];

            while let Some(entry) = entries.next_entry().await? {
                let entry_path = entry.path();
                let metadata = match entry.metadata().await {
                    Ok(m) => m,
                    Err(err) => {
                        tracing::warn!("Scanner error reading {:?}: {}", entry_path, err);
                        lock(&unreadable).push(entry_path);
                        continue;
                    },
                };

                if metadata.is_dir() {
                    subdirs.push(entry_path);
                    continue;
                }

                if metadata.is_file() && filter(&entry_path) {
                    files.push(entry_path);
                }
            }

            let mut child_found = false;
            for subdirectory in subdirs.clone() {
                let walked = self
                    .walk(
                        subdirectory.clone(),
                        tx.clone(),
                        depth + 1,
                        filter.clone(),
                        unreadable.clone(),
                    )
                    .await;
                match walked {
                    Ok(true) => child_found = true,
                    Ok(false) => {},
                    Err(err) => {
                        tracing::warn!("Scanner error reading {:?}: {}", subdirectory, err);
                        lock(&unreadable).push(subdirectory);
                    },
                }
            }

            let should_emit = !files.is_empty() || child_found;

            if should_emit {
                let _ = tx.send(DirectoryEntry { directory: path, files, subdirs }).await;
            }

            Ok(should_emit)
        })
    }
}

fn lock(paths: &Mutex<Vec<PathBuf>>) -> MutexGuard<'_, Vec<PathBuf>> {
    paths.lock().unwrap_or_else(PoisonError::into_inner)
}

#[cfg(test)]
mod tests {
    use std::fs;

    use tempfile::tempdir;
    use tokio::sync::mpsc;

    use super::{DirectoryEntry, ScannerEngine};
    use crate::tests::utils::unreadable_dir::UnreadableDir;

    async fn collect(root: std::path::PathBuf) -> Vec<DirectoryEntry> {
        let (tx, mut rx) = mpsc::channel(32);
        let engine = ScannerEngine::new();

        tokio::spawn(async move {
            engine.scan(root, tx, |_| true).await.unwrap();
        });

        let mut result = vec![];
        while let Some(entry) = rx.recv().await {
            result.push(entry);
        }
        result
    }

    #[tokio::test]
    async fn test_finds_files_in_root() {
        let root = tempdir().unwrap();

        fs::write(root.path().join("cap1.cbz"), b"").unwrap();
        fs::write(root.path().join("cap2.cbz"), b"").unwrap();

        let entries = collect(root.path().to_path_buf()).await;

        assert_eq!(entries.len(), 1);
        assert_eq!(entries[0].files.len(), 2);
    }

    #[tokio::test]
    async fn test_associates_files_with_parent_directory() {
        let root = tempdir().unwrap();

        let berserk = root.path().join("Berserk");
        let hq = root.path().join("HQ");
        fs::create_dir_all(&berserk).unwrap();
        fs::create_dir_all(&hq).unwrap();

        fs::write(berserk.join("cap1.cbz"), b"").unwrap();
        fs::write(berserk.join("cap2.cbz"), b"").unwrap();
        fs::write(hq.join("hq1.cbz"), b"").unwrap();

        let mut entries = collect(root.path().to_path_buf()).await;
        entries.sort_by_key(|e| e.directory.clone());

        assert_eq!(entries.len(), 3);

        let paths: Vec<_> = entries.iter().map(|e| e.directory.clone()).collect();
        assert!(paths.contains(&root.path().to_path_buf()));
        assert!(paths.contains(&berserk));
        assert!(paths.contains(&hq));
    }

    #[tokio::test]
    async fn test_scans_in_depth() {
        let root = tempdir().unwrap();

        let mangas = root.path().join("Mangas").join("Berserk");
        fs::create_dir_all(&mangas).unwrap();
        fs::write(mangas.join("cap1.cbz"), b"").unwrap();

        let entries = collect(root.path().to_path_buf()).await;

        assert_eq!(entries.len(), 3);
        let paths: Vec<_> = entries.iter().map(|e| e.directory.clone()).collect();
        assert!(paths.contains(&mangas));
    }

    #[tokio::test]
    async fn test_respects_max_depth() {
        let root = tempdir().unwrap();

        let level1 = root.path().join("Mangas");
        let level2 = level1.join("Berserk");
        fs::create_dir_all(&level2).unwrap();

        fs::write(level1.join("cap1.cbz"), b"").unwrap();
        fs::write(level2.join("cap2.cbz"), b"").unwrap();

        let (tx, mut rx) = mpsc::channel(32);
        let engine = ScannerEngine { max_depth: Some(1) };
        let root_path = root.path().to_path_buf();

        tokio::spawn(async move {
            engine.scan(root_path, tx, |_| true).await.unwrap();
        });

        let mut entries = vec![];
        while let Some(entry) = rx.recv().await {
            entries.push(entry);
        }

        assert_eq!(entries.len(), 2);
    }

    #[tokio::test]
    async fn test_reports_unreadable_folders_and_fails_on_an_unreadable_root() {
        let root = tempdir().unwrap();
        let berserk = root.path().join("Berserk");
        fs::create_dir_all(&berserk).unwrap();
        fs::write(root.path().join("cap1.cbz"), b"").unwrap();
        let (tx, mut rx) = mpsc::channel(32);

        let locked = UnreadableDir::new(&berserk);
        let scanned =
            ScannerEngine::new().scan(root.path().to_path_buf(), tx.clone(), |_| true).await;
        drop(locked);
        let locked = UnreadableDir::new(root.path());
        let failed = ScannerEngine::new().scan(root.path().to_path_buf(), tx, |_| true).await;
        drop(locked);

        assert_eq!(scanned.unwrap(), vec![berserk]);
        assert_eq!(rx.recv().await.unwrap().files.len(), 1);
        assert!(failed.is_err());
    }

    #[tokio::test]
    async fn test_empty_directory_does_not_emit_entry() {
        let root = tempdir().unwrap();
        fs::create_dir_all(root.path().join("vazio")).unwrap();

        let entries = collect(root.path().to_path_buf()).await;

        assert_eq!(entries.len(), 0);
    }
}
