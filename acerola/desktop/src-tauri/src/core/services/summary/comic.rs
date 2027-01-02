use std::collections::HashMap;

use sqlx::SqlitePool;

use crate::{
    data::{
        models::{
            category::category::Category,
            metadata::{author::AuthorMetadata, comic::ComicMetadata},
            views::ComicSummaryView,
        },
        repositories::{
            archive::chapter_archive_repo::ChapterRepository,
            category::CategoryRepository,
            metadata::MetadataRepository,
            views::{HomeRepository, SortCriteria},
        },
    },
    infra::error::ComicError,
};

pub struct HomeService {
    repo: HomeRepository,
    chapter_repo: ChapterRepository,
    metadata_repo: MetadataRepository,
    category_repo: CategoryRepository,
}

impl HomeService {
    pub fn new(pool: SqlitePool) -> Self {
        Self {
            repo: HomeRepository::new(pool.clone()),
            chapter_repo: ChapterRepository::new(pool.clone()),
            metadata_repo: MetadataRepository::new(pool.clone()),
            category_repo: CategoryRepository::new(pool),
        }
    }

    pub async fn get_all(
        &self, search: Option<String>,
    ) -> Result<
        (
            Vec<ComicSummaryView>,
            HashMap<i64, i64>,
            HashMap<i64, (ComicMetadata, Option<AuthorMetadata>, Option<i64>)>,
            HashMap<i64, Category>,
        ),
        ComicError,
    > {
        let comics = match search {
            Some(query) if !query.trim().is_empty() => self.repo.search_by_title(&query).await?,
            _ => self.repo.base.find_all().await?,
        };
        let counts = self.chapter_repo.get_all_counts().await?;

        let all_meta = self.metadata_repo.comic_repo.find_all().await?;
        let mut meta_map = HashMap::new();
        for m in all_meta {
            if let Some(fk) = m.comic_directory_fk {
                let author = self
                    .metadata_repo
                    .get_author_metadata_by_comic_metadata_id(m.id)
                    .await?
                    .into_iter()
                    .next();
                // Rating is not fetched here to avoid N+1 on the home grid;
                // it is only resolved on the detail screen (get_by_folder_name).
                meta_map.insert(fk, (m, author, None));
            }
        }

        let bookmark_map = self.category_repo.get_all_comic_bookmarks().await?;

        Ok((comics, counts, meta_map, bookmark_map))
    }

    pub async fn get_all_sorted(
        &self, criteria: SortCriteria, show_hidden: bool, metadata_source: Option<String>,
    ) -> Result<
        (
            Vec<ComicSummaryView>,
            HashMap<i64, i64>,
            HashMap<i64, (ComicMetadata, Option<AuthorMetadata>, Option<i64>)>,
            HashMap<i64, Category>,
        ),
        ComicError,
    > {
        let comics = self.repo.find_all_sorted(criteria, show_hidden, metadata_source).await?;
        let counts = self.chapter_repo.get_all_counts().await?;

        let all_meta = self.metadata_repo.comic_repo.find_all().await?;
        let mut meta_map = HashMap::new();
        for m in all_meta {
            if let Some(fk) = m.comic_directory_fk {
                let author = self
                    .metadata_repo
                    .get_author_metadata_by_comic_metadata_id(m.id)
                    .await?
                    .into_iter()
                    .next();
                meta_map.insert(fk, (m, author, None));
            }
        }

        let bookmark_map = self.category_repo.get_all_comic_bookmarks().await?;

        Ok((comics, counts, meta_map, bookmark_map))
    }

    pub async fn get_by_folder_name(
        &self, folder_name: &str,
    ) -> Result<
        Option<(
            ComicSummaryView,
            i64,
            Option<(ComicMetadata, Option<AuthorMetadata>, Option<i64>)>,
            Option<Category>,
        )>,
        ComicError,
    > {
        let comics = self.repo.base.find_all().await?;
        let comic = comics.into_iter().find(|comic| comic.folder_name == folder_name);

        if let Some(view) = comic {
            let count = self.chapter_repo.count_by_directory_id(view.directory_fk).await?;
            let meta = self.metadata_repo.get_comic_metadata_by_comic_id(view.directory_fk).await?;
            let author = if let Some(m) = &meta {
                self.metadata_repo
                    .get_author_metadata_by_comic_metadata_id(m.id)
                    .await?
                    .into_iter()
                    .next()
            } else {
                None
            };
            let rating = if let Some(m) = &meta {
                self.metadata_repo
                    .get_anilist_source_by_comic_metadata_id(m.id)
                    .await?
                    .and_then(|source| source.average_score)
            } else {
                None
            };
            let bookmark = self.category_repo.get_comic_category(view.directory_fk).await?;
            Ok(Some((view, count, meta.map(|m| (m, author, rating)), bookmark)))
        } else {
            Ok(None)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::tests::utils::setup_test_db::{insert_comic_with_chapters, setup_test_db};

    async fn setup() -> (SqlitePool, HomeService) {
        let pool = setup_test_db().await;
        insert_comic_with_chapters(&pool, 1, "Berserk", "Berserk Title", 2).await;
        insert_comic_with_chapters(&pool, 2, "Vinland", "Vinland Title", 1).await;

        sqlx::query(
            "INSERT INTO author (id, name, type, comic_metadata_fk) VALUES (1, 'Miura', 'writer', 1)",
        )
        .execute(&pool)
        .await
        .unwrap();
        sqlx::query(
            "INSERT INTO anilist_source (id, anilist_id, average_score, comic_metadata_fk)
             VALUES (1, 30002, 94, 1)",
        )
        .execute(&pool)
        .await
        .unwrap();

        (pool.clone(), HomeService::new(pool))
    }

    #[tokio::test]
    async fn detail_joins_count_metadata_author_and_rating_of_that_comic() {
        let (_pool, service) = setup().await;

        let (view, count, meta, bookmark) =
            service.get_by_folder_name("Berserk").await.unwrap().unwrap();

        assert_eq!(view.directory_fk, 1);
        assert_eq!(count, 2);
        let (metadata, author, rating) = meta.unwrap();
        assert_eq!(metadata.title, "Berserk Title");
        assert_eq!(author.map(|author| author.name), Some("Miura".to_string()));
        assert_eq!(rating, Some(94));
        assert!(bookmark.is_none());
        assert!(service.get_by_folder_name("Unknown").await.unwrap().is_none());
    }

    #[tokio::test]
    async fn blank_search_returns_the_whole_library() {
        let (_pool, service) = setup().await;

        let (all, counts, meta, _) = service.get_all(Some("   ".to_string())).await.unwrap();
        assert_eq!(all.len(), 2);
        assert_eq!(counts.get(&1), Some(&2));
        assert_eq!(meta.get(&2).map(|entry| entry.0.title.as_str()), Some("Vinland Title"));

        let (found, ..) = service.get_all(Some("vinland".to_string())).await.unwrap();
        assert_eq!(found.len(), 1);
        assert_eq!(found[0].directory_fk, 2);
    }

    #[tokio::test]
    async fn sorted_listing_leaves_hidden_comics_out_unless_asked() {
        let (pool, service) = setup().await;
        sqlx::query("UPDATE comic_directory SET hidden = 1 WHERE id = 1")
            .execute(&pool)
            .await
            .unwrap();

        let (visible, ..) =
            service.get_all_sorted(SortCriteria::TitleAsc, false, None).await.unwrap();
        assert_eq!(visible.len(), 1);
        assert_eq!(visible[0].directory_fk, 2);

        let (all, ..) = service.get_all_sorted(SortCriteria::TitleAsc, true, None).await.unwrap();
        assert_eq!(all.len(), 2);
    }
}
