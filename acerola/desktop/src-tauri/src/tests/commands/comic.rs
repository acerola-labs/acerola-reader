use anyhow::Result;
use serde_json::{json, Value};
use sqlx::SqlitePool;
use tempfile::TempDir;

use super::support::{build_webview, invoke_err, invoke_ok};
use crate::{
    cmd::{
        events::summary::{ChapterDto, ChapterPageDto, VolumeViewType},
        features::comic as comic_cmd,
    },
    core::services::summary::{ChapterCacheKey, ChapterCacheService},
    tests::utils::setup_test_db::{insert_comic_directory, setup_test_db},
};

/// Above JavaScript's `Number.MAX_SAFE_INTEGER`, like real path-hash ids.
const LARGE_ID: i64 = 9_007_199_254_740_993;

struct Fixture {
    pool: SqlitePool,
    cache: ChapterCacheService,
    library: TempDir,
    webview: tauri::WebviewWindow<tauri::test::MockRuntime>,
    _app: tauri::App<tauri::test::MockRuntime>,
}

/// One comic (`LARGE_ID`) with an empty folder inside a temp library.
async fn setup() -> Result<Fixture> {
    let pool = setup_test_db().await;
    let library = tempfile::tempdir()?;
    let directory = library.path().join("Berserk");
    std::fs::create_dir_all(&directory)?;
    insert_comic_directory(&pool, LARGE_ID, "Berserk", &directory.to_string_lossy()).await;

    let cache = ChapterCacheService::new();
    let builder = tauri::test::mock_builder()
        .manage(pool.clone())
        .manage(cache.clone())
        .invoke_handler(tauri::generate_handler![
            comic_cmd::update_comics_visibility,
            comic_cmd::delete_comics,
            comic_cmd::toggle_comic_external_sync,
            comic_cmd::rescan_comic,
            comic_cmd::regenerate_comic_cover,
            comic_cmd::regenerate_volume_covers,
        ]);
    let (app, webview) = build_webview(builder)?;

    Ok(Fixture { pool, cache, library, webview, _app: app })
}

async fn flags(pool: &SqlitePool) -> Result<Vec<(bool, bool)>> {
    Ok(sqlx::query_as("SELECT hidden, external_sync_enabled FROM comic_directory")
        .fetch_all(pool)
        .await?)
}

#[tokio::test(flavor = "multi_thread")]
async fn test_invalid_ids_are_rejected_without_touching_anything() -> Result<()> {
    let fixture = setup().await?;
    let ids = json!([LARGE_ID.to_string(), "abc"]);

    let calls = [
        ("update_comics_visibility", json!({ "ids": ids, "hidden": true })),
        ("delete_comics", json!({ "ids": ids })),
        ("toggle_comic_external_sync", json!({ "id": "abc", "enabled": true })),
        ("rescan_comic", json!({ "id": "abc" })),
        ("regenerate_comic_cover", json!({ "id": "abc" })),
        ("regenerate_volume_covers", json!({ "id": "abc" })),
    ];
    for (command, body) in calls {
        let error = invoke_err(&fixture.webview, command, body)?;
        assert_eq!(error["errorType"], "SystemFailure", "{command}");
    }

    assert_eq!(flags(&fixture.pool).await?, [(false, false)]);
    assert!(fixture.library.path().join("Berserk").exists());

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_large_string_ids_reach_the_exact_comic() -> Result<()> {
    let fixture = setup().await?;
    let id = LARGE_ID.to_string();

    let updated: usize = invoke_ok(
        &fixture.webview,
        "update_comics_visibility",
        json!({ "ids": [id], "hidden": true }),
    )?;
    let _: Value = invoke_ok(
        &fixture.webview,
        "toggle_comic_external_sync",
        json!({ "id": id, "enabled": true }),
    )?;
    assert_eq!(updated, 1);
    assert_eq!(flags(&fixture.pool).await?, [(true, true)]);

    let deleted: usize = invoke_ok(&fixture.webview, "delete_comics", json!({ "ids": [id] }))?;
    assert_eq!(deleted, 1);
    assert!(flags(&fixture.pool).await?.is_empty());
    assert!(!fixture.library.path().join("Berserk").exists());

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_service_errors_are_mapped_to_their_type() -> Result<()> {
    let fixture = setup().await?;

    for command in ["rescan_comic", "regenerate_comic_cover", "regenerate_volume_covers"] {
        let error = invoke_err(&fixture.webview, command, json!({ "id": "1" }))?;
        assert_eq!(error["errorType"], "NotFound", "{command}");
    }

    let error = invoke_err(
        &fixture.webview,
        "regenerate_comic_cover",
        json!({ "id": LARGE_ID.to_string() }),
    )?;
    assert_eq!(error["errorType"], "SystemFailure");

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_rescan_forgets_the_cached_chapters_even_when_it_fails() -> Result<()> {
    let fixture = setup().await?;
    let key = |comic_directory_fk| ChapterCacheKey {
        comic_directory_fk,
        volume_id: None,
        sort_by: "number_asc".to_string(),
        search_query: None,
        page: 0,
        page_size: 20,
    };
    let page = ChapterDto {
        archive: ChapterPageDto {
            items: vec![],
            volumes: vec![],
            page_size: 20,
            page: 0,
            total: 0,
            volume_sections: vec![],
        },
        show_volume_headers: false,
        has_volume_structure: false,
        effective_view_mode: VolumeViewType::Chapter,
    };
    fixture.cache.put(key(1), page.clone());
    fixture.cache.put(key(2), page);

    invoke_err(&fixture.webview, "rescan_comic", json!({ "id": "1" }))?;

    assert!(fixture.cache.get(&key(1)).is_none());
    assert!(fixture.cache.get(&key(2)).is_some());

    Ok(())
}
