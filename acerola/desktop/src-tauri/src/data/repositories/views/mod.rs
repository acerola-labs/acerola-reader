use sqlx::{query_as, AssertSqlSafe, SqlitePool};

use crate::{
    data::{
        models::views::ComicSummaryView,
        repositories::{Entity, Repository},
    },
    infra::error::DbError,
};

/// Sort criteria for the library on the Home screen.
#[derive(Debug, Clone, Copy, Default)]
pub enum SortCriteria {
    #[default]
    TitleAsc,
    TitleDesc,
    ChapterCountAsc,
    ChapterCountDesc,
    LastUpdatedAsc,
    LastUpdatedDesc,
}

#[derive(Clone)]
pub struct HomeRepository {
    pub base: Repository<ComicSummaryView>,
    pool: SqlitePool,
}

impl HomeRepository {
    pub fn new(pool: SqlitePool) -> Self {
        Self { base: Repository::new(pool.clone()), pool }
    }

    pub async fn search_by_title(&self, query_str: &str) -> Result<Vec<ComicSummaryView>, DbError> {
        let table = ComicSummaryView::table_name();
        let cols = ComicSummaryView::columns().join(", ");
        let wanted = query_str.to_lowercase();

        // Filtered here: SQLite only knows the case of ASCII letters, so `LOWER('É')` stays `É`.
        let mut result =
            query_as::<_, ComicSummaryView>(AssertSqlSafe(format!("SELECT {cols} FROM {table}")))
                .fetch_all(&self.pool)
                .await?;
        result.retain(|comic| {
            comic.folder_name.to_lowercase().contains(&wanted)
                || comic
                    .metadata_title
                    .as_ref()
                    .is_some_and(|title| title.to_lowercase().contains(&wanted))
        });
        Ok(result)
    }

    /// Fetches every comic with sorting and filters.
    pub async fn find_all_sorted(
        &self, criteria: SortCriteria, show_hidden: bool, metadata_source: Option<String>,
    ) -> Result<Vec<ComicSummaryView>, DbError> {
        let table = ComicSummaryView::table_name();
        let cols = ComicSummaryView::columns()
            .iter()
            .map(|c| format!("v.{}", c))
            .collect::<Vec<_>>()
            .join(", ");

        // Build WHERE clause with filters on joined tables
        let mut filters = Vec::new();
        // Comes from the frontend, so it is bound as a parameter, never formatted into the SQL.
        let mut source_filter = None;
        if !show_hidden {
            filters.push("d.hidden = 0".to_string());
        }
        match metadata_source.as_deref() {
            Some("no_metadata") => filters.push("v.active_source IS NULL".to_string()),
            Some(source) if !source.is_empty() => {
                filters.push("LOWER(v.active_source) = ?".to_string());
                source_filter = Some(source.to_lowercase());
            },
            _ => {},
        }
        let where_clause = if filters.is_empty() {
            String::new()
        } else {
            format!("WHERE {}", filters.join(" AND "))
        };

        let sql = match criteria {
            SortCriteria::TitleAsc | SortCriteria::TitleDesc => {
                let dir = if matches!(criteria, SortCriteria::TitleAsc) { "ASC" } else { "DESC" };
                format!(
                    "SELECT {} FROM {} v JOIN comic_directory d ON v.directory_fk = d.id {} ORDER BY COALESCE(v.metadata_title, v.folder_name) {}",
                    cols, table, where_clause, dir
                )
            },
            SortCriteria::ChapterCountAsc | SortCriteria::ChapterCountDesc => {
                let dir =
                    if matches!(criteria, SortCriteria::ChapterCountAsc) { "ASC" } else { "DESC" };
                format!(
                    "SELECT {} FROM {} v JOIN comic_directory d ON v.directory_fk = d.id LEFT JOIN (SELECT comic_directory_fk, COUNT(*) as chapter_count FROM chapter_archive GROUP BY comic_directory_fk) c ON v.directory_fk = c.comic_directory_fk {} ORDER BY COALESCE(c.chapter_count, 0) {}",
                    cols, table, where_clause, dir
                )
            },
            SortCriteria::LastUpdatedAsc | SortCriteria::LastUpdatedDesc => {
                let dir =
                    if matches!(criteria, SortCriteria::LastUpdatedAsc) { "ASC" } else { "DESC" };
                format!(
                    "SELECT {} FROM {} v JOIN comic_directory d ON v.directory_fk = d.id {} ORDER BY d.last_modified {}",
                    cols, table, where_clause, dir
                )
            },
        };

        let mut query = query_as::<_, ComicSummaryView>(AssertSqlSafe(sql));
        if let Some(source) = source_filter {
            query = query.bind(source);
        }

        Ok(query.fetch_all(&self.pool).await?)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::tests::utils::setup_test_db::{
        insert_comic_directory, insert_comic_metadata, insert_comic_with_chapters, setup_test_db,
    };

    async fn setup() -> (SqlitePool, HomeRepository) {
        let pool = setup_test_db().await;
        let repo = HomeRepository::new(pool.clone());
        (pool, repo)
    }

    #[tokio::test]
    async fn test_search_by_title_lower_and_upper() {
        let (pool, repo) = setup().await;

        insert_comic_directory(&pool, 1, "One Piece", "/mangas/one piece").await;
        insert_comic_metadata(&pool, 1, 1, "One Piece - Piratas").await;

        insert_comic_directory(&pool, 2, "NARUTO", "/mangas/naruto").await;

        let results_upper = repo.search_by_title("PIECE").await.unwrap();
        assert_eq!(results_upper.len(), 1);
        assert_eq!(results_upper[0].folder_name, "One Piece");

        let results_lower = repo.search_by_title("naruto").await.unwrap();
        assert_eq!(results_lower.len(), 1);
        assert_eq!(results_lower[0].folder_name, "NARUTO");

        let results_empty = repo.search_by_title("Dragon Ball").await.unwrap();
        assert_eq!(results_empty.len(), 0);
    }

    #[tokio::test]
    async fn test_sorting_by_title_asc() {
        let (pool, repo) = setup().await;

        insert_comic_with_chapters(&pool, 1, "Zatch Bell", "Zatch Bell", 1).await;
        insert_comic_with_chapters(&pool, 2, "Attack on Titan", "Attack on Titan", 1).await;
        insert_comic_with_chapters(&pool, 3, "Berserk", "Berserk", 1).await;

        let result = repo.find_all_sorted(SortCriteria::TitleAsc, false, None).await.unwrap();
        assert_eq!(result.len(), 3);
        assert_eq!(result[0].metadata_title, Some("Attack on Titan".to_string()));
        assert_eq!(result[1].metadata_title, Some("Berserk".to_string()));
        assert_eq!(result[2].metadata_title, Some("Zatch Bell".to_string()));
    }

    #[tokio::test]
    async fn test_sorting_by_title_desc() {
        let (pool, repo) = setup().await;

        insert_comic_with_chapters(&pool, 1, "Zatch Bell", "Zatch Bell", 1).await;
        insert_comic_with_chapters(&pool, 2, "Attack on Titan", "Attack on Titan", 1).await;
        insert_comic_with_chapters(&pool, 3, "Berserk", "Berserk", 1).await;

        let result = repo.find_all_sorted(SortCriteria::TitleDesc, false, None).await.unwrap();
        assert_eq!(result.len(), 3);
        assert_eq!(result[0].metadata_title, Some("Zatch Bell".to_string()));
        assert_eq!(result[1].metadata_title, Some("Berserk".to_string()));
        assert_eq!(result[2].metadata_title, Some("Attack on Titan".to_string()));
    }

    #[tokio::test]
    async fn test_sorting_by_chapter_count_asc() {
        let (pool, repo) = setup().await;

        insert_comic_with_chapters(&pool, 1, "Manga A", "Manga A", 5).await;
        insert_comic_with_chapters(&pool, 2, "Manga B", "Manga B", 2).await;
        insert_comic_with_chapters(&pool, 3, "Manga C", "Manga C", 10).await;

        let result =
            repo.find_all_sorted(SortCriteria::ChapterCountAsc, false, None).await.unwrap();
        assert_eq!(result.len(), 3);
        // Sorted by count: B (2), A (5), C (10)
        assert_eq!(result[0].folder_name, "Manga B");
        assert_eq!(result[1].folder_name, "Manga A");
        assert_eq!(result[2].folder_name, "Manga C");
    }

    #[tokio::test]
    async fn test_sorting_by_chapter_count_desc() {
        let (pool, repo) = setup().await;

        insert_comic_with_chapters(&pool, 1, "Manga A", "Manga A", 5).await;
        insert_comic_with_chapters(&pool, 2, "Manga B", "Manga B", 2).await;
        insert_comic_with_chapters(&pool, 3, "Manga C", "Manga C", 10).await;

        let result =
            repo.find_all_sorted(SortCriteria::ChapterCountDesc, false, None).await.unwrap();
        assert_eq!(result.len(), 3);
        // Sorted by count: C (10), A (5), B (2)
        assert_eq!(result[0].folder_name, "Manga C");
        assert_eq!(result[1].folder_name, "Manga A");
        assert_eq!(result[2].folder_name, "Manga B");
    }

    #[tokio::test]
    async fn test_filter_by_metadata_source_is_case_insensitive_and_bound() {
        let (pool, repo) = setup().await;
        insert_comic_directory(&pool, 1, "Berserk", "/Berserk").await;
        insert_comic_directory(&pool, 2, "Vinland", "/Vinland").await;
        insert_comic_metadata(&pool, 1, 1, "Berserk").await;
        sqlx::query("UPDATE comic_metadata SET sync_source = 'AniList' WHERE id = 1")
            .execute(&pool)
            .await
            .unwrap();

        for criteria in
            [SortCriteria::TitleAsc, SortCriteria::ChapterCountAsc, SortCriteria::LastUpdatedAsc]
        {
            let source = Some("ANILIST".to_string());
            let result = repo.find_all_sorted(criteria, true, source).await.unwrap();
            assert_eq!(result.len(), 1);
            assert_eq!(result[0].folder_name, "Berserk");

            // Formatted into the SQL, this value would match every comic.
            let injection = Some("x' OR '1'='1".to_string());
            let result = repo.find_all_sorted(criteria, true, injection).await.unwrap();
            assert!(result.is_empty());
        }
    }

    #[tokio::test]
    async fn test_sorting_by_last_updated_and_filtering_without_metadata() {
        let (pool, repo) = setup().await;
        insert_comic_directory(&pool, 1, "Old", "/Old").await;
        insert_comic_directory(&pool, 2, "New", "/New").await;
        sqlx::query("UPDATE comic_directory SET last_modified = id * 100")
            .execute(&pool)
            .await
            .unwrap();
        insert_comic_metadata(&pool, 1, 1, "Old").await;
        sqlx::query("UPDATE comic_metadata SET sync_source = 'AniList' WHERE id = 1")
            .execute(&pool)
            .await
            .unwrap();

        let names = |views: Vec<ComicSummaryView>| {
            views.into_iter().map(|view| view.folder_name).collect::<Vec<_>>()
        };
        let ascending = repo.find_all_sorted(SortCriteria::LastUpdatedAsc, false, None).await;
        assert_eq!(names(ascending.unwrap()), ["Old", "New"]);
        let descending = repo.find_all_sorted(SortCriteria::LastUpdatedDesc, false, None).await;
        assert_eq!(names(descending.unwrap()), ["New", "Old"]);

        let source = Some("no_metadata".to_string());
        let unsynced = repo.find_all_sorted(SortCriteria::TitleAsc, false, source).await;
        assert_eq!(names(unsynced.unwrap()), ["New"]);
    }

    #[tokio::test]
    async fn search_ignores_case_in_accented_letters() {
        let pool = crate::tests::utils::setup_test_db::setup_test_db().await;
        crate::tests::utils::setup_test_db::insert_comic_with_chapters(
            &pool,
            1,
            "Éden",
            "ÉDEN: It's an Endless World",
            1,
        )
        .await;
        let repo = HomeRepository::new(pool);

        assert_eq!(repo.search_by_title("éden").await.unwrap().len(), 1);
        assert_eq!(repo.search_by_title("ÉDEN").await.unwrap().len(), 1);
        assert!(repo.search_by_title("%").await.unwrap().is_empty());
    }
}
