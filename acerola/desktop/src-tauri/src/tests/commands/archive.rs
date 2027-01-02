use anyhow::Result;
use serde_json::{json, Value};

use super::support::{build_webview, invoke_err, invoke_ok, invoke_ok_value};
use crate::{
    cmd::features::archive as archive_cmd,
    tests::utils::setup_test_db::setup_test_db_with_seeds,
};

async fn setup() -> Result<(
    tauri::App<tauri::test::MockRuntime>,
    tauri::WebviewWindow<tauri::test::MockRuntime>,
)> {
    let pool = setup_test_db_with_seeds().await;
    let builder = tauri::test::mock_builder().manage(pool).invoke_handler(
        tauri::generate_handler![
            archive_cmd::get_archive_templates,
            archive_cmd::create_archive_template,
            archive_cmd::delete_archive_template,
        ],
    );

    build_webview(builder)
}

#[tokio::test(flavor = "multi_thread")]
async fn test_creates_and_deletes_a_user_template() -> Result<()> {
    let (_app, webview) = setup().await?;
    let defaults = invoke_ok_value(&webview, "get_archive_templates", json!({}))?;

    let created: Value = invoke_ok(
        &webview,
        "create_archive_template",
        json!({ "label": "Tome", "pattern": "Tome {volume}", "sortType": "Volume" }),
    )?;
    assert_eq!(created["sort_type"], "Volume");
    assert_eq!(created["is_default"], false);

    let _: Value =
        invoke_ok(&webview, "delete_archive_template", json!({ "id": created["id"] }))?;
    let remaining = invoke_ok_value(&webview, "get_archive_templates", json!({}))?;
    assert_eq!(remaining, defaults);

    Ok(())
}

#[tokio::test(flavor = "multi_thread")]
async fn test_maps_template_errors_to_their_type() -> Result<()> {
    let (_app, webview) = setup().await?;

    let invalid = invoke_err(
        &webview,
        "create_archive_template",
        json!({ "label": "Broken", "pattern": "Broken", "sortType": "Chapter" }),
    )?;
    assert_eq!(invalid["errorType"], "InvalidRequest");

    let duplicated = invoke_err(
        &webview,
        "create_archive_template",
        json!({ "label": "Vol. 01", "pattern": "Vol. {volume}", "sortType": "Volume" }),
    )?;
    assert_eq!(duplicated["errorType"], "AlreadyExists");

    let protected = invoke_err(&webview, "delete_archive_template", json!({ "id": -1 }))?;
    assert_eq!(protected["errorType"], "InvalidRequest");

    let unknown = invoke_err(&webview, "delete_archive_template", json!({ "id": 999 }))?;
    assert_eq!(unknown["errorType"], "NotFound");

    Ok(())
}
