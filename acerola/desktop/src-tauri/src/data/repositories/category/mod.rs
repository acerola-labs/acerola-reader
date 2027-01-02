use sqlx::SqlitePool;

use crate::{
    data::{
        models::category::{category::Category, comic_category::ComicCategory},
        repositories::Repository,
    },
    infra::error::DbError,
};

/// Repository that manages categories (bookmarks) and their relation to comics.
pub struct CategoryRepository {
    pub comic_category_base: Repository<ComicCategory>,
    pub base: Repository<Category>,
    pool: SqlitePool,
}

impl CategoryRepository {
    /// Creates the repository.
    pub fn new(pool: SqlitePool) -> Self {
        Self {
            base: Repository::new(pool.clone()),
            comic_category_base: Repository::new(pool.clone()),
            pool,
        }
    }

    /// Removes a comic's association with its current category (if any).
    pub async fn remove_category_from_comic(&self, comic_id: i64) -> Result<(), DbError> {
        sqlx::query("DELETE FROM comic_category WHERE comic_directory_fk = ?")
            .bind(comic_id)
            .execute(&self.pool)
            .await?;
        Ok(())
    }

    /// Fetches the category associated with a comic, if any.
    pub async fn get_comic_category(&self, comic_id: i64) -> Result<Option<Category>, DbError> {
        let result = sqlx::query_as::<_, Category>(
            "SELECT c.id, c.name, c.color FROM category c
             INNER JOIN comic_category cc ON c.id = cc.category_id
             WHERE cc.comic_directory_fk = ?",
        )
        .bind(comic_id)
        .fetch_optional(&self.pool)
        .await?;

        Ok(result)
    }

    /// Fetches every category associated with each comic as a HashMap (comic_directory_fk -> Category).
    pub async fn get_all_comic_bookmarks(
        &self,
    ) -> Result<std::collections::HashMap<i64, Category>, DbError> {
        let rows = sqlx::query_as::<_, (i64, Option<i64>, String, i64)>(
            "SELECT cc.comic_directory_fk, c.id, c.name, c.color FROM category c
             INNER JOIN comic_category cc ON c.id = cc.category_id",
        )
        .fetch_all(&self.pool)
        .await?;

        let mut map = std::collections::HashMap::new();
        for (comic_directory_fk, id, name, color) in rows {
            map.insert(comic_directory_fk, Category { id, name, color });
        }
        Ok(map)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::tests::utils::setup_test_db::{insert_comic_directory, setup_test_db_with_comic};

    /// Comics 1 and 2 bookmarked as "Reading" and "Done".
    async fn setup() -> (CategoryRepository, i64, i64) {
        let pool = setup_test_db_with_comic().await;
        insert_comic_directory(&pool, 2, "Other", "/other").await;
        let repo = CategoryRepository::new(pool);
        let mut ids = Vec::new();

        for (comic_id, name, color) in [(1, "Reading", 10), (2, "Done", 20)] {
            let category = Category { id: None, name: name.to_string(), color };
            let category_id = repo.base.insert(&category).await.unwrap().id.unwrap();
            let link =
                ComicCategory { id: None, comic_directory_fk: comic_id, category_id };
            repo.comic_category_base.insert(&link).await.unwrap();
            ids.push(category_id);
        }

        (repo, ids[0], ids[1])
    }

    #[tokio::test]
    async fn bookmarks_are_keyed_by_comic() {
        let (repo, reading, done) = setup().await;

        let bookmarks = repo.get_all_comic_bookmarks().await.unwrap();

        assert_eq!(bookmarks.len(), 2);
        assert_eq!(bookmarks[&1].id, Some(reading));
        assert_eq!(bookmarks[&1].name, "Reading");
        assert_eq!(bookmarks[&2].id, Some(done));
        assert_eq!(bookmarks[&2].color, 20);
    }

    #[tokio::test]
    async fn removing_a_bookmark_leaves_the_other_comics_alone() {
        let (repo, _, done) = setup().await;

        repo.remove_category_from_comic(1).await.unwrap();

        assert!(repo.get_comic_category(1).await.unwrap().is_none());
        assert_eq!(repo.get_comic_category(2).await.unwrap().unwrap().id, Some(done));
        assert_eq!(repo.base.count().await.unwrap(), 2);
    }

    #[tokio::test]
    async fn deleting_a_category_cascades_to_its_assignments_only() {
        let (repo, reading, _) = setup().await;

        repo.base.delete(reading).await.unwrap();

        let links = repo.comic_category_base.find_all().await.unwrap();
        assert_eq!(links.len(), 1);
        assert_eq!(links[0].comic_directory_fk, 2);
    }
}
