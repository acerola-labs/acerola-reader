use std::path::Path;

/// Keeps a directory existing but impossible to list until it is dropped.
pub struct UnreadableDir {
    #[cfg(windows)]
    _handle: std::fs::File,
    #[cfg(unix)]
    path: std::path::PathBuf,
}

impl UnreadableDir {
    /// Opens the directory without sharing, so any other attempt to list it is refused.
    #[cfg(windows)]
    pub fn new(path: &Path) -> Self {
        use std::os::windows::fs::OpenOptionsExt;

        const FILE_FLAG_BACKUP_SEMANTICS: u32 = 0x0200_0000;
        let handle = std::fs::OpenOptions::new()
            .read(true)
            .share_mode(0)
            .custom_flags(FILE_FLAG_BACKUP_SEMANTICS)
            .open(path)
            .unwrap();
        assert!(std::fs::read_dir(path).is_err(), "the directory is still readable");
        Self { _handle: handle }
    }

    #[cfg(unix)]
    pub fn new(path: &Path) -> Self {
        use std::os::unix::fs::PermissionsExt;

        std::fs::set_permissions(path, std::fs::Permissions::from_mode(0o000)).unwrap();
        assert!(std::fs::read_dir(path).is_err(), "the directory is still readable");
        Self { path: path.to_path_buf() }
    }
}

#[cfg(unix)]
impl Drop for UnreadableDir {
    fn drop(&mut self) {
        use std::os::unix::fs::PermissionsExt;

        let _ = std::fs::set_permissions(&self.path, std::fs::Permissions::from_mode(0o755));
    }
}
