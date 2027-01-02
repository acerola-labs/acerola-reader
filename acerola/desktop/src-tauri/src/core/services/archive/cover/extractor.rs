use std::{fs::File, io::Read, path::Path};

use zip::ZipArchive;

use crate::infra::{
    error::ComicError,
    pattern::{
        archive_format::ArchiveFormat, image_file_format::ImageFileFormat,
        natural_sort::natural_cmp,
    },
};

/// Extracts the bytes of the first page (in natural order) of a CBZ/CBR chapter file.
///
/// Used by manual cover generation (see [`crate::core::services::comic::ComicService`]) when
/// the user chooses to use the chapter page as the comic/volume cover.
/// Must not be called directly from an async context — it is a blocking I/O operation
/// (same reason `ReaderService` runs its file reads in `spawn_blocking`).
pub fn extract_first_page(archive_path: &Path) -> Result<(Vec<u8>, ImageFileFormat), ComicError> {
    let extension = archive_path
        .extension()
        .and_then(|extension| extension.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();

    match ArchiveFormat::from_extension(&extension) {
        Some(ArchiveFormat::Cbz) => extract_first_page_cbz(archive_path),
        Some(ArchiveFormat::Cbr) => extract_first_page_cbr(archive_path),
        _ => Err(ComicError::SystemFailure(format!(
            "Unsupported archive format for cover extraction: {extension}"
        ))),
    }
}

/// Persists the extracted bytes as `cover.{jpg,png}` inside the given directory,
/// replacing any pre-existing `cover.jpg`/`cover.jpeg`/`cover.png` in the folder
/// (even with an extension different from the one generated now, so no file is orphaned).
pub async fn persist_cover(
    directory: &Path, bytes: Vec<u8>, format: ImageFileFormat,
) -> Result<String, ComicError> {
    let extension = match format {
        ImageFileFormat::Jpeg => "jpg",
        ImageFileFormat::Png => "png",
    };
    let cover_path = directory.join(format!("cover.{extension}"));

    for stale_extension in ["jpg", "jpeg", "png"] {
        if stale_extension == extension {
            continue;
        }

        let stale_path = directory.join(format!("cover.{stale_extension}"));
        let _ = tokio::fs::remove_file(&stale_path).await;
    }

    tokio::fs::write(&cover_path, bytes).await?;

    Ok(cover_path.to_string_lossy().to_string())
}

fn extract_first_page_cbz(path: &Path) -> Result<(Vec<u8>, ImageFileFormat), ComicError> {
    let file = File::open(path)?;
    let mut archive =
        ZipArchive::new(file).map_err(|error| ComicError::SystemFailure(error.to_string()))?;

    let mut names: Vec<String> = Vec::new();
    for index in 0..archive.len() {
        let entry = archive
            .by_index(index)
            .map_err(|error| ComicError::SystemFailure(error.to_string()))?;

        let name = entry
            .name()
            .map_err(|error| ComicError::SystemFailure(error.to_string()))?
            .into_owned();

        if entry.is_file() && ImageFileFormat::from_path(Path::new(&name)).is_some() {
            names.push(name);
        }
    }
    names.sort_by(|left, right| natural_cmp(left, right));

    let name = names
        .first()
        .ok_or_else(|| ComicError::SystemFailure("CBZ has no image pages".to_string()))?;
    let format = ImageFileFormat::from_path(Path::new(name))
        .ok_or_else(|| ComicError::SystemFailure("Unsupported page image format".to_string()))?;

    let mut entry =
        archive.by_name(name).map_err(|error| ComicError::SystemFailure(error.to_string()))?;
    let mut bytes = Vec::new();
    entry.read_to_end(&mut bytes)?;

    Ok((bytes, format))
}

fn extract_first_page_cbr(path: &Path) -> Result<(Vec<u8>, ImageFileFormat), ComicError> {
    let listing = unrar::Archive::new(path)
        .open_for_listing()
        .map_err(|error| ComicError::SystemFailure(error.to_string()))?;

    let mut names = Vec::new();
    for entry in listing {
        let entry = entry.map_err(|error| ComicError::SystemFailure(error.to_string()))?;

        if entry.is_file() && ImageFileFormat::from_path(&entry.filename).is_some() {
            names.push(entry.filename);
        }
    }
    names.sort_by(|left, right| natural_cmp(&left.to_string_lossy(), &right.to_string_lossy()));

    let target = names
        .first()
        .cloned()
        .ok_or_else(|| ComicError::SystemFailure("CBR has no image pages".to_string()))?;
    let format = ImageFileFormat::from_path(&target)
        .ok_or_else(|| ComicError::SystemFailure("Unsupported page image format".to_string()))?;

    let mut archive = unrar::Archive::new(path)
        .open_for_processing()
        .map_err(|error| ComicError::SystemFailure(error.to_string()))?;

    loop {
        let Some(header) =
            archive.read_header().map_err(|error| ComicError::SystemFailure(error.to_string()))?
        else {
            break;
        };

        if header.entry().filename == target {
            let (bytes, _) =
                header.read().map_err(|error| ComicError::SystemFailure(error.to_string()))?;
            return Ok((bytes, format));
        }

        archive = header.skip().map_err(|error| ComicError::SystemFailure(error.to_string()))?;
    }

    Err(ComicError::SystemFailure("Page entry missing in CBR".to_string()))
}

#[cfg(test)]
mod tests {
    use std::path::PathBuf;

    use tempfile::tempdir;

    use super::*;
    use crate::tests::utils::archive_fixtures::{write_cbr, write_cbz};

    #[test]
    fn cbz_cover_is_the_first_image_in_natural_order() {
        let directory = tempdir().unwrap();
        let chapter = directory.path().join("chapter.cbz");
        write_cbz(
            &chapter,
            &[("10.jpg", b"ten"), ("000-notes.txt", b"notes"), ("2.PNG", b"two")],
        );

        let (bytes, format) = extract_first_page(&chapter).unwrap();

        assert_eq!(bytes, b"two");
        assert_eq!(format, ImageFileFormat::Png);
    }

    #[test]
    fn cbr_cover_is_the_first_image_in_natural_order() {
        let directory = tempdir().unwrap();
        let chapter = directory.path().join("chapter.CBR");
        write_cbr(&chapter, &[("10.jpg", b"ten"), ("000.txt", b"notes"), ("2.jpg", b"two")]);

        let (bytes, format) = extract_first_page(&chapter).unwrap();

        assert_eq!(bytes, b"two");
        assert_eq!(format, ImageFileFormat::Jpeg);
    }

    #[test]
    fn archive_without_images_yields_no_cover() {
        let directory = tempdir().unwrap();
        let cbz = directory.path().join("empty.cbz");
        let cbr = directory.path().join("empty.cbr");
        write_cbz(&cbz, &[("readme.txt", b"text")]);
        write_cbr(&cbr, &[("readme.txt", b"text")]);

        assert!(matches!(extract_first_page(&cbz), Err(ComicError::SystemFailure(_))));
        assert!(matches!(extract_first_page(&cbr), Err(ComicError::SystemFailure(_))));
    }

    #[test]
    fn unreadable_chapters_are_rejected() {
        let directory = tempdir().unwrap();
        let corrupt = directory.path().join("corrupt.cbz");
        std::fs::write(&corrupt, b"not a zip").unwrap();
        let pdf = directory.path().join("chapter.pdf");
        std::fs::write(&pdf, b"pdf").unwrap();

        assert!(matches!(extract_first_page(&corrupt), Err(ComicError::SystemFailure(_))));
        assert!(matches!(extract_first_page(&pdf), Err(ComicError::SystemFailure(_))));
        assert!(matches!(
            extract_first_page(&directory.path().join("missing.cbz")),
            Err(ComicError::Io(_))
        ));
    }

    #[tokio::test]
    async fn persisting_a_cover_replaces_other_covers_and_keeps_other_files() {
        let directory = tempdir().unwrap();
        for name in ["cover.jpg", "cover.jpeg", "banner.jpg", "001.jpg"] {
            std::fs::write(directory.path().join(name), b"old").unwrap();
        }

        let saved = persist_cover(directory.path(), b"new".to_vec(), ImageFileFormat::Png)
            .await
            .unwrap();

        assert_eq!(PathBuf::from(saved), directory.path().join("cover.png"));
        assert_eq!(std::fs::read(directory.path().join("cover.png")).unwrap(), b"new");
        assert!(!directory.path().join("cover.jpg").exists());
        assert!(!directory.path().join("cover.jpeg").exists());
        assert!(directory.path().join("banner.jpg").exists());
        assert!(directory.path().join("001.jpg").exists());
    }
}
