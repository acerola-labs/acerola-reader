use anyhow::Result;
use serde_json::{json, Value};

use super::support::{build_webview, invoke_err, invoke_ok, invoke_ok_value};
use crate::{
    cmd::features::category as category_cmd,
    tests::utils::setup_test_db::setup_test_db_with_comic,
};

async fn setup() -> Result<(
    tauri::App<tauri::test::MockRuntime>,
    tauri::WebviewWindow<tauri::test::MockRuntime>,
)> {
    let pool = setup_test_db_with_comic().await;
    let builder = tauri::test::mock_builder().manage(pool).invoke_handler(
        tauri::generate_handler![
            category_cmd::create_category,
            category_cmd::get_categories,
            category_cmd::delete_category,
            category_cmd::assign_category_to_comic,
            category_cmd::remove_category_from_comic,
            category_cmd::get_comic_category,
            category_cmd::get_all_comic_categories,
        ],
    );

    build_webview(builder)
}

#[tokio::test(flavor = "multi_thread")]
async fn test_assigns_reads_and_removes_a_comic_category() -> Result<()> {
    let (_app, webview) = setup().await?;
    let category: Value =
        invoke_ok(&webview, "create_category", json!({ "name": "Reading", "color": 255 }))?;
    let category_id = category["id"].clone();

    let _: Value = invoke_ok(
        &webview,
        "assign_category_to_comic",
        json!({ "comicId": "1", "categoryId": category_id }),
    )?;

    let assigned = invoke_ok_value(&webview, "get_comic_category", json!({ "comicId": "1" }))?;
    assert_eq!(assigned["name"], "Reading");
    let all = invoke_ok_value(&webview, "get_all_comic_categories", json!({}))?;
    assert_eq!(all[0]["comic_directory_fk"], "1");

    let _: Value = invoke_ok(&webview, "remove_category_from_comic", json!({ "comicId": "1" }))?;

    let removed = invoke_ok_value(&webview, "get_comic_category", json!({ "comicId": "1" }))?;
    assert!(removed.is_null());
    let categories = invoke_ok_value(&webview, "get_categories", json!({}))?;
    assert_eq!(categories[0]["color"], 255);

    let _: Value = invoke_ok(&webview, "delete_category", json!({ "id": category_id }))?;
    let categories = invoke_ok_value(&webview, "get_categories", json!({}))?;
    assert_eq!(categories, json!([]));

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_rejects_invalid_comic_ids_and_unknown_references() -> Result<()> {
    let (_app, webview) = setup().await?;

    let calls = [
        ("assign_category_to_comic", json!({ "comicId": "abc", "categoryId": 1 })),
        ("remove_category_from_comic", json!({ "comicId": "abc" })),
        ("get_comic_category", json!({ "comicId": "abc" })),
    ];
    for (command, body) in calls {
        let error = invoke_err(&webview, command, body)?;
        assert_eq!(error["errorType"], "ParseError", "{command}");
    }

    let error = invoke_err(
        &webview,
        "assign_category_to_comic",
        json!({ "comicId": "1", "categoryId": 999 }),
    )?;
    assert_eq!(error["errorType"], "IntegrityViolation");

    Ok(())
}
