use std::sync::Arc;

use anyhow::Result;
use serde_json::{json, Value};
use sqlx::SqlitePool;
use tempfile::TempDir;

use super::support::{build_webview, invoke_err, invoke_ok};
use crate::{
    cmd::features::metadata::{self as metadata_cmd, MetadataState},
    core::services::metadata::MetadataService,
    data::repositories::metadata::MetadataRepository,
    tests::utils::setup_test_db::{insert_comic_directory, insert_comic_metadata, setup_test_db},
};

struct Fixture {
    pool: SqlitePool,
    library: TempDir,
    webview: tauri::WebviewWindow<tauri::test::MockRuntime>,
    _app: tauri::App<tauri::test::MockRuntime>,
}

/// Comic 1 with synced metadata and a ComicInfo.xml inside a temp folder.
async fn setup() -> Result<Fixture> {
    let pool = setup_test_db().await;
    let library = tempfile::tempdir()?;
    std::fs::write(
        library.path().join("ComicInfo.xml"),
        "<ComicInfo><Title>From XML</Title></ComicInfo>",
    )?;
    insert_comic_directory(&pool, 1, "Berserk", &library.path().to_string_lossy()).await;
    insert_comic_metadata(&pool, 1, 1, "Berserk").await;

    let state = MetadataState {
        service: Arc::new(MetadataService::new(pool.clone())),
        repo: MetadataRepository::new(pool.clone()),
    };
    let builder = tauri::test::mock_builder().manage(state).invoke_handler(
        tauri::generate_handler![
            metadata_cmd::sync_metadata_mangadex,
            metadata_cmd::sync_metadata_anilist,
            metadata_cmd::sync_metadata_comic_info,
            metadata_cmd::clear_comic_metadata,
            metadata_cmd::clear_comics_metadata_batch,
        ],
    );
    let (app, webview) = build_webview(builder)?;

    Ok(Fixture { pool, library, webview, _app: app })
}

async fn titles(pool: &SqlitePool) -> Result<Vec<String>> {
    Ok(sqlx::query_scalar("SELECT title FROM comic_metadata").fetch_all(pool).await?)
}

#[tokio::test(flavor = "multi_thread")]
async fn test_invalid_ids_are_rejected_without_clearing_anything() -> Result<()> {
    let fixture = setup().await?;
    let sync = json!({
        "title": "Berserk",
        "comicId": "abc",
        "language": "en",
        "generateComicInfo": true
    });

    let calls = [
        ("sync_metadata_mangadex", sync.clone()),
        ("sync_metadata_anilist", sync),
        ("sync_metadata_comic_info", json!({ "comicId": "abc" })),
        ("clear_comic_metadata", json!({ "comicId": "abc" })),
        ("clear_comics_metadata_batch", json!({ "comicIds": ["1", "abc"] })),
    ];
    for (command, body) in calls {
        let error = invoke_err(&fixture.webview, command, body)?;
        assert_eq!(error["errorType"], "SystemFailure", "{command}");
    }

    assert_eq!(titles(&fixture.pool).await?, ["Berserk"]);
    assert!(fixture.library.path().join("ComicInfo.xml").exists());

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_syncs_from_comic_info_and_then_clears_it() -> Result<()> {
    let fixture = setup().await?;

    let synced: Value =
        invoke_ok(&fixture.webview, "sync_metadata_comic_info", json!({ "comicId": "1" }))?;
    assert_eq!(synced["title"], "From XML");
    assert_eq!(synced["comicDirectoryFk"], "1");

    let _: Value =
        invoke_ok(&fixture.webview, "clear_comic_metadata", json!({ "comicId": "1" }))?;
    assert!(titles(&fixture.pool).await?.is_empty());
    assert!(!fixture.library.path().join("ComicInfo.xml").exists());

    let missing =
        invoke_err(&fixture.webview, "sync_metadata_comic_info", json!({ "comicId": "1" }))?;
    assert_eq!(missing["errorType"], "ComicInfoNotFound");
    let unknown =
        invoke_err(&fixture.webview, "clear_comic_metadata", json!({ "comicId": "999" }))?;
    assert_eq!(unknown["errorType"], "NotFound");

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_batch_clear_reports_how_many_comics_were_cleared() -> Result<()> {
    let fixture = setup().await?;

    let cleared: usize = invoke_ok(
        &fixture.webview,
        "clear_comics_metadata_batch",
        json!({ "comicIds": ["1", "999"] }),
    )?;

    assert_eq!(cleared, 1);
    assert!(titles(&fixture.pool).await?.is_empty());

    Ok(())
}
