use std::marker::PhantomData;

use sqlx::{
    query, query_as,
    sqlite::{SqliteArguments, SqliteRow},
    AssertSqlSafe, FromRow, Pool, Sqlite,
};

use crate::infra::error::DbError;

pub mod archive;
pub mod category;
pub mod history;
pub mod metadata;
pub mod sync;
pub mod views;

pub trait Entity {
    fn columns() -> &'static [&'static str];
    fn table_name() -> &'static str;
    fn id(&self) -> i64;
}

pub trait Bindable {
    fn bind_insert<'query>(
        &'query self, query: query::Query<'query, Sqlite, SqliteArguments>,
    ) -> query::Query<'query, Sqlite, SqliteArguments>;

    fn bind_update<'q>(
        &'q self, query: query::Query<'q, Sqlite, SqliteArguments>,
    ) -> query::Query<'q, Sqlite, SqliteArguments>;
}

pub struct Repository<T: Entity> {
    pool: Pool<Sqlite>,
    _marker: PhantomData<T>,
}

impl<T: Entity> Clone for Repository<T> {
    fn clone(&self) -> Self {
        Self { pool: self.pool.clone(), _marker: PhantomData }
    }
}

impl<T: Entity> Repository<T> {
    pub fn new(pool: Pool<Sqlite>) -> Self {
        Self { pool, _marker: PhantomData }
    }

    pub async fn count(&self) -> Result<i64, DbError> {
        let table = T::table_name();
        let result =
            query_as::<_, (i64,)>(AssertSqlSafe(format!("SELECT COUNT(*) FROM {}", table)))
                .fetch_one(&self.pool)
                .await?;
        Ok(result.0)
    }

    pub async fn find_all(&self) -> Result<Vec<T>, DbError>
    where
        T: Entity + for<'row> FromRow<'row, SqliteRow> + Send + Unpin,
    {
        let cols = T::columns().join(", ");
        let table = T::table_name();

        let result = query_as::<_, T>(AssertSqlSafe(format!("SELECT {} FROM {}", cols, table)))
            .fetch_all(&self.pool)
            .await?;

        Ok(result)
    }

    pub async fn insert(&self, entity: &T) -> Result<T, DbError>
    where
        T: Entity + Bindable + for<'row> FromRow<'row, SqliteRow> + Send + Unpin,
    {
        let table = T::table_name();
        let cols = T::columns().join(", ");
        let placeholders = T::columns().iter().map(|_| "?").collect::<Vec<_>>().join(", ");

        let sql = format!("INSERT INTO {} ({}) VALUES ({}) RETURNING *", table, cols, placeholders);
        let row = entity.bind_insert(query(AssertSqlSafe(sql))).fetch_one(&self.pool).await?;

        Ok(T::from_row(&row)?)
    }

    pub async fn update(&self, entity: &T) -> Result<T, DbError>
    where
        T: Entity + Bindable + for<'r> FromRow<'r, SqliteRow> + Send + Unpin,
    {
        let table = T::table_name();
        let set_clause = T::columns()
            .iter()
            .filter(|col| **col != "id")
            .map(|col| format!("{} = ?", col))
            .collect::<Vec<_>>()
            .join(", ");

        let sql = format!("UPDATE {} SET {} WHERE id = ? RETURNING *", table, set_clause);

        let row = entity.bind_update(query(AssertSqlSafe(sql))).fetch_one(&self.pool).await?;

        Ok(T::from_row(&row)?)
    }

    pub async fn delete(&self, id: i64) -> Result<(), DbError> {
        let table = T::table_name();
        query(AssertSqlSafe(format!("DELETE FROM {} WHERE id = ?", table)))
            .bind(id)
            .execute(&self.pool)
            .await?;
        Ok(())
    }

    pub async fn get_next_id(&self) -> Result<i64, DbError> {
        let table = T::table_name();
        let result: (Option<i64>,) =
            query_as(AssertSqlSafe(format!("SELECT MAX(id) FROM {}", table)))
                .fetch_one(&self.pool)
                .await?;
        Ok(result.0.unwrap_or(0) + 1)
    }
}

#[cfg(test)]
mod tests {
    use sqlx::{query::Query, sqlite::SqliteArguments, FromRow, Sqlite};

    use crate::{
        data::repositories::{Bindable, Entity, Repository},
        infra::error::DbError,
        tests::utils::setup_test_db::setup_test_db,
    };

    #[derive(Debug, FromRow, PartialEq)]
    struct FakeEntity {
        id: i64,
        name: String,
    }

    impl Entity for FakeEntity {
        fn columns() -> &'static [&'static str] {
            &["id", "name"]
        }
        fn table_name() -> &'static str {
            "fake_entity"
        }
        fn id(&self) -> i64 {
            self.id
        }
    }

    impl Bindable for FakeEntity {
        fn bind_insert<'query>(
            &'query self, query: Query<'query, Sqlite, SqliteArguments>,
        ) -> Query<'query, Sqlite, SqliteArguments> {
            query.bind(self.id).bind(&self.name)
        }

        fn bind_update<'query>(
            &'query self, query: Query<'query, Sqlite, SqliteArguments>,
        ) -> Query<'query, Sqlite, SqliteArguments> {
            query.bind(&self.name).bind(self.id) // name in SET, id in WHERE
        }
    }

    async fn setup() -> (sqlx::SqlitePool, Repository<FakeEntity>) {
        let pool = setup_test_db().await;

        sqlx::query("CREATE TABLE fake_entity (id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
            .execute(&pool)
            .await
            .unwrap();

        let repo = Repository::<FakeEntity>::new(pool.clone());
        (pool, repo)
    }

    /// INFO: Success cases, happy-path tests
    #[tokio::test]
    async fn test_find_all() {
        let (pool, repo) = setup().await;

        sqlx::query("INSERT INTO fake_entity VALUES (1, 'Berserk'), (2, 'Vinland')")
            .execute(&pool)
            .await
            .unwrap();

        let result = repo.find_all().await.unwrap();

        assert_eq!(result.len(), 2);
        assert_eq!(result[0].name, "Berserk");
        assert_eq!(result[1].name, "Vinland");
    }

    #[tokio::test]
    async fn test_insert() {
        let (_, repo) = setup().await;

        let entity = FakeEntity { id: 1, name: "Berserk".to_string() };
        let result = repo.insert(&entity).await.unwrap();

        assert_eq!(result.id, 1);
        assert_eq!(result.name, "Berserk");
    }

    #[tokio::test]
    async fn test_update() {
        let (pool, repo) = setup().await;

        sqlx::query("INSERT INTO fake_entity VALUES (1, 'Berserk')").execute(&pool).await.unwrap();

        let updated = FakeEntity { id: 1, name: "Vinland".to_string() };
        let result = repo.update(&updated).await.unwrap();

        assert_eq!(result.id, 1);
        assert_eq!(result.name, "Vinland");
    }

    #[tokio::test]
    async fn test_delete() {
        let (pool, repo) = setup().await;

        sqlx::query("INSERT INTO fake_entity VALUES (1, 'Berserk')").execute(&pool).await.unwrap();

        repo.delete(1).await.unwrap();

        let result = repo.find_all().await.unwrap();
        assert_eq!(result.len(), 0);
    }

    /// INFO: Error cases
    #[tokio::test]
    async fn test_error_on_duplicate_insert() {
        let (_, repo) = setup().await;

        let entity = FakeEntity { id: 1, name: "Berserk".to_string() };
        repo.insert(&entity).await.unwrap();

        let result = repo.insert(&entity).await;

        assert!(
            matches!(result, Err(DbError::UniqueViolation)),
            "Should have returned UniqueViolation, but got: {:?}",
            result
        );
    }

    #[tokio::test]
    async fn test_error_on_updating_nonexistent() {
        let (_, repo) = setup().await;

        let entity = FakeEntity { id: 999, name: "Inexistente".to_string() };
        let result = repo.update(&entity).await;

        assert!(
            matches!(result, Err(DbError::NotFound)),
            "Should have returned NotFound, but got: {:?}",
            result
        );
    }
}
