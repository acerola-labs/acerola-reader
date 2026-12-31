use tauri_plugin_sql::{Migration, MigrationKind};

pub fn get_migrations() -> Vec<Migration> {
    let mut migrations = vec![];
    migrations.extend(archive_migrations());
    migrations.extend(metadata_migrations());
    migrations.extend(category_migrations());
    migrations.extend(history_migrations());
    migrations.extend(view_migrations());
    migrations.extend(seed_migrations());
    migrations.extend(sync_migrations());
    migrations
}

fn archive_migrations() -> Vec<Migration> {
    vec![
        Migration {
            version: 1,
            description: "create_archive_template",
            sql: include_str!("./migrations/models/archive/001_create_chapter_template.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 2,
            description: "create_comic_directory",
            sql: include_str!("./migrations/models/archive/002_create_comic_directory.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 3,
            description: "create_chapter_archive",
            sql: include_str!("./migrations/models/archive/003_create_chapter_archive.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 4,
            description: "create_volume_archive",
            sql: include_str!("./migrations/models/archive/004_create_volume_archive.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 19,
            description: "rename_volume_id_fk_to_volume_fk",
            sql: include_str!(
                "./migrations/models/archive/005_rename_volume_id_fk_to_volume_fk.sql"
            ),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 22,
            description: "normalize_chapter_sort",
            sql: include_str!("./migrations/models/archive/006_normalize_chapter_sort.sql"),
            kind: MigrationKind::Up,
        },
    ]
}

fn metadata_migrations() -> Vec<Migration> {
    vec![
        Migration {
            version: 5,
            description: "create_comic_metadata",
            sql: include_str!("./migrations/models/metadata/001_create_comic_metadata.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 6,
            description: "create_chapter_metadata",
            sql: include_str!("./migrations/models/metadata/002_create_chapter_metadata.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 7,
            description: "create_anilist_source",
            sql: include_str!("./migrations/models/metadata/source/001_create_anilist_source.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 8,
            description: "create_mangadex_source",
            sql: include_str!("./migrations/models/metadata/source/003_create_mangadex_source.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 9,
            description: "create_genre",
            sql: include_str!("./migrations/models/metadata/relationship/001_create_genre.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 10,
            description: "create_author",
            sql: include_str!("./migrations/models/metadata/relationship/004_create_author.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 17,
            description: "drop_chapter_metadata",
            sql: "DROP TABLE IF EXISTS chapter_metadata;",
            kind: MigrationKind::Up,
        },
    ]
}

fn category_migrations() -> Vec<Migration> {
    vec![
        Migration {
            version: 11,
            description: "create_category",
            sql: include_str!("./migrations/models/category/001_create_category.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 12,
            description: "create_comic_category",
            sql: include_str!("./migrations/models/category/002_create_comic_category.sql"),
            kind: MigrationKind::Up,
        },
    ]
}

fn history_migrations() -> Vec<Migration> {
    vec![
        Migration {
            version: 13,
            description: "create_reading_history",
            sql: include_str!("./migrations/models/history/001_create_reading_history.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 14,
            description: "create_chapter_read",
            sql: include_str!("./migrations/models/history/002_create_chapter_read.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 23,
            description: "convert_history_timestamps_to_millis",
            sql: include_str!(
                "./migrations/models/history/003_convert_history_timestamps_to_millis.sql"
            ),
            kind: MigrationKind::Up,
        },
    ]
}

fn view_migrations() -> Vec<Migration> {
    vec![
        Migration {
            version: 15,
            description: "create_comic_summary_view",
            sql: include_str!("./migrations/views/001_create_comic_summary_view.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 20,
            description: "drop_comic_summary_view",
            sql: include_str!("./migrations/views/002_drop_comic_summary_view.sql"),
            kind: MigrationKind::Up,
        },
        Migration {
            version: 21,
            description: "recreate_comic_summary_view_with_fk_names",
            sql: include_str!(
                "./migrations/views/003_recreate_comic_summary_view_with_fk_names.sql"
            ),
            kind: MigrationKind::Up,
        },
    ]
}

fn seed_migrations() -> Vec<Migration> {
    vec![Migration {
        version: 16,
        description: "seed_archive_template",
        sql: include_str!("./migrations/seeds/001_seed_chapter_template.sql"),
        kind: MigrationKind::Up,
    }]
}

fn sync_migrations() -> Vec<Migration> {
    vec![Migration {
        version: 18,
        description: "create_sync_history_log",
        sql: include_str!("./migrations/models/sync/001_create_sync_history_log.sql"),
        kind: MigrationKind::Up,
    }]
}

#[cfg(test)]
mod tests {
    use std::borrow::Cow;

    use sqlx::{migrate::Migrator, sqlite::SqlitePoolOptions, AssertSqlSafe, SqlSafeStr};

    use super::*;
    use crate::infra::hash::to_hex;

    /// SHA-384 of migrations 1 to 21, in order, as already recorded in the `_sqlx_migrations`
    /// table of every installed app. Never change a line: a new migration only adds one.
    const RECORDED_CHECKSUMS: [&str; 21] = [
        "e86521dedc685f380a61a1555143b22e2d44e29dc58672bc3cf5138b97873868e46f4fc791f856b3432c87c9b3615107",
        "efa9f6aac43b51ce929244c78e34e63aa058fededa38ce1c4ebfe7a9274c5897d88e2b6e15b19ebc8fac3ac06e7fdab4",
        "c27f33d85ece82d0d79d9fac763cbc9f8e509a76598e9c8bbd7dfdbcb872ed36edfe709421d661c250e3618a7c946564",
        "0b2346b00bcacceab4e9214bfd0a9c678ef09dd173dc11ac1543e259435fb48535e27a81ec1faba6f192d9193df59c39",
        "2ef0068fa8d037903f6031eb3df383e69931a9e431c48ec5e45044200d6d8fa9d189b560e1c37ef3bf2cc08a427c3a01",
        "5e264d881e14313f2ef0cb9b1ab99ec19e1d1b04a7b54c2f7c5191c74bf54070fa8ade8afa5f5f800bca09e022285bc9",
        "ed1ca10172f41f837c39307b6e83969ef530e3c740ce16e4af37d2a87e891f8322e286930b203cbbf89cc6181f300af6",
        "8cde650d015b899b1353ead72e9ba5082bda2e6248fd7ddc350cac7d99b1826182460e51efa7b2139921217afcef13c1",
        "8abea7edfaf94c8425800c74c5c345c4796b82cc8bd416e3db96958a3ba7b6e8b30ec43568a6d06035ca2da905ed1840",
        "47f524624268061ec03b34d74d997779426205fa775282f8166006b556680c6ecb4372c30f1534f7080db76ce7749f3e",
        "1d808dcf7a7edec2846f7e243bac1413bebd6c9858d250c80a62af3f2f2064abfce63333eb71e444185d382d3b31cfd2",
        "df0ffb0defbcb5aff6225c542a55daf8b3c151acb78d70ba6b5d300e76c8bd56ea3b5bcce1b5d4271b032eaed23b661b",
        "6b3db9801ac422995405b7ecbb4c7e4dd5583ea43702bf7b15a49192f29f100b406fe73aa605a4b78ae968c0dd1c1733",
        "071e857f784aa6a5c252c97e138ce251ba5c6cb3161b91ff50b5680b7fe9fbbf9175807ba8956031ca76e5b3212c16e9",
        "9dc22501ce8fd427a775db1ebad617476a28a0d2766f7fd5a2a98002e31c665e9baf5d0eb1a1b2dc4745cd0f9fa2c371",
        "415b5178b557273fea8b2f39613426ed87896ea26c5b2686799349756291a331a3c8c9634bb4384822f0c335b08dbe35",
        "fb1aa5d39dd5cdf5c8d868472e59a948ddf68754ee661a643b6b8eb4f0cd47c64f23dbf35876fa1072dab7937f5bfe89",
        "379c23f93847e9062fd43464ea8edc2288df5a82ab22f1567feb457f276ba03d5cbe35c97b1856103d7ac6dcd8e5c281",
        "91140842fe9574c43680111f7f4b718d4004e4a5079142ab6ff41c32be461ba505ec1d203996d598b22e76c365aa6de1",
        "65a99fab8e812491388bae1194dce944c5889e6892d5afb13fc2a467e3056a7aa87c48d89f07c50554971b24b2dc4880",
        "b9beb1217bdd05929721a06f8f1dcbc1ec821a8b8361239830b57a71807e0d22ece3bd235eafa8dc86e21f9fa5120edc",
    ];

    /// Same conversion `tauri-plugin-sql` does before running the migrations.
    fn migrator() -> Migrator {
        let mut migrations: Vec<_> = get_migrations()
            .into_iter()
            .map(|migration| {
                sqlx::migrate::Migration::new(
                    migration.version,
                    migration.description.into(),
                    migration.kind.into(),
                    migration.sql.into_sql_str(),
                    false,
                )
            })
            .collect();
        migrations.sort_by_key(|migration| migration.version);
        Migrator { migrations: Cow::Owned(migrations), ..Migrator::DEFAULT }
    }

    #[test]
    fn migration_checksums_match_the_ones_recorded_on_user_machines() {
        let checksums: Vec<String> =
            migrator().iter().map(|migration| to_hex(&migration.checksum)).collect();

        assert_eq!(checksums[..RECORDED_CHECKSUMS.len()], RECORDED_CHECKSUMS);
    }

    /// Rebuilds a database as sqlx 0.8 left it and opens it with the current sqlx: nothing may
    /// run again, fail or touch the saved rows.
    #[tokio::test]
    async fn database_migrated_by_an_older_version_still_opens() {
        let pool =
            SqlitePoolOptions::new().max_connections(1).connect("sqlite::memory:").await.unwrap();
        sqlx::query(
            "CREATE TABLE _sqlx_migrations (
                version BIGINT PRIMARY KEY,
                description TEXT NOT NULL,
                installed_on TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                success BOOLEAN NOT NULL,
                checksum BLOB NOT NULL,
                execution_time BIGINT NOT NULL
            )",
        )
        .execute(&pool)
        .await
        .unwrap();

        let mut migrations = get_migrations();
        migrations.sort_by_key(|migration| migration.version);
        for (migration, checksum) in migrations.iter().zip(RECORDED_CHECKSUMS) {
            sqlx::raw_sql(migration.sql).execute(&pool).await.unwrap();
            sqlx::query(AssertSqlSafe(format!(
                "INSERT INTO _sqlx_migrations (version, description, success, checksum, execution_time)
                 VALUES (?, ?, TRUE, X'{checksum}', 1)"
            )))
            .bind(migration.version)
            .bind(migration.description)
            .execute(&pool)
            .await
            .unwrap();
        }
        sqlx::query(
            "INSERT INTO comic_directory (id, name, path, last_modified, external_sync_enabled, hidden)
             VALUES (1, 'Berserk', '/Berserk', 0, 0, 0)",
        )
        .execute(&pool)
        .await
        .unwrap();

        for (id, sort) in ["01", "002", "0.5", "00", "10", "3.0", "1.10", "0.01"].iter().enumerate()
        {
            sqlx::query(
                "INSERT INTO chapter_archive (id, chapter, path, chapter_sort, comic_directory_fk)
                 VALUES (?, ?, 'p', ?, 1)",
            )
            .bind(id as i64)
            .bind(format!("Cap {sort}"))
            .bind(sort)
            .execute(&pool)
            .await
            .unwrap();
        }

        sqlx::raw_sql(
            "INSERT INTO reading_history VALUES (1, 1, 5, 0, 1798675283);
             INSERT INTO chapter_read VALUES (1, 1, 1798675283), (1, 2, 1798675260492);",
        )
        .execute(&pool)
        .await
        .unwrap();

        migrator().run(&pool).await.expect("an existing database must keep opening");

        let updated_at: i64 = sqlx::query_scalar("SELECT updated_at FROM reading_history")
            .fetch_one(&pool)
            .await
            .unwrap();
        assert_eq!(updated_at, 1_798_675_283_000);
        let read_at: Vec<i64> =
            sqlx::query_scalar("SELECT created_at FROM chapter_read ORDER BY chapter_archive_id")
                .fetch_all(&pool)
                .await
                .unwrap();
        assert_eq!(read_at, [1_798_675_283_000, 1_798_675_260_492]);

        let sorts: Vec<String> =
            sqlx::query_scalar("SELECT chapter_sort FROM chapter_archive ORDER BY id")
                .fetch_all(&pool)
                .await
                .unwrap();
        assert_eq!(sorts, ["1", "2", "0.5", "0", "10", "3", "1.10", "0.01"]);

        let name: String = sqlx::query_scalar("SELECT name FROM comic_directory WHERE id = 1")
            .fetch_one(&pool)
            .await
            .unwrap();
        assert_eq!(name, "Berserk");
    }
}
