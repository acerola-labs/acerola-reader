package br.acerola.comic.local.database

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import br.acerola.comic.local.database.migrations.MIGRATION_1_2
import br.acerola.comic.local.database.migrations.MIGRATION_2_3
import br.acerola.comic.local.database.migrations.MIGRATION_3_4
import br.acerola.comic.local.database.migrations.MIGRATION_4_5
import br.acerola.comic.local.database.migrations.MIGRATION_5_6
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * Runs each migration on real SQLite and compares the result with the exported schemas.
 * Views are left out on purpose: this covers tables and their data only.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationsTest {
    private fun emptyDatabase(): SupportSQLiteDatabase {
        val callback =
            object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            }
        val configuration =
            SupportSQLiteOpenHelper.Configuration
                .builder(RuntimeEnvironment.getApplication())
                .name(null)
                .callback(callback)
                .build()
        return FrameworkSQLiteOpenHelperFactory().create(configuration).writableDatabase
    }

    private fun entities(version: Int): Map<String, JSONObject> {
        val file = File("schema/br.acerola.comic.local.database.AcerolaDatabase/$version.json")
        val array = JSONObject(file.readText()).getJSONObject("database").getJSONArray("entities")
        return (0 until array.length()).map { array.getJSONObject(it) }.associateBy { it.getString("tableName") }
    }

    private fun SupportSQLiteDatabase.createTables(
        version: Int,
        skip: Set<String> = emptySet(),
    ) {
        entities(version).filterKeys { it !in skip }.forEach { (table, entity) ->
            execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: return@forEach
            for (position in 0 until indices.length()) {
                execSQL(indices.getJSONObject(position).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
    }

    private fun SupportSQLiteDatabase.rows(sql: String): List<List<String?>> =
        query(sql).use { cursor ->
            val result = mutableListOf<List<String?>>()
            while (cursor.moveToNext()) {
                result.add((0 until cursor.columnCount).map { cursor.getString(it) })
            }
            result
        }

    private fun SupportSQLiteDatabase.shape(table: String): List<Set<List<String?>>> {
        // table_info: cid, name, type, notnull, dflt_value, pk
        val columns = rows("PRAGMA table_info(`$table`)").map { listOf(it[1], it[2], it[3], it[5]) }
        // foreign_key_list: id, seq, table, from, to, on_update, on_delete, match
        val foreignKeys = rows("PRAGMA foreign_key_list(`$table`)").map { listOf(it[2], it[3], it[4], it[6]) }
        // index_list: seq, name, unique, ...; index_info: seqno, cid, name
        val indices =
            rows("PRAGMA index_list(`$table`)").map { index ->
                listOf(index[1], index[2]) + rows("PRAGMA index_info(`${index[1]}`)").map { it[2] }
            }
        return listOf(columns.toSet(), foreignKeys.toSet(), indices.toSet())
    }

    private fun SupportSQLiteDatabase.tables(): Set<String> =
        rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT IN ('android_metadata', 'sqlite_sequence')")
            .mapNotNull { it[0] }
            .toSet()

    private fun SupportSQLiteDatabase.assertMatchesSchema(version: Int) {
        val expected = emptyDatabase().apply { createTables(version) }

        assertEquals(expected.tables(), tables())
        expected.tables().forEach { table -> assertEquals("Table $table", expected.shape(table), shape(table)) }
    }

    /** No `1.json` was exported: these are the version 1 tables as far as `MIGRATION_1_2` reads them. */
    private fun versionOneDatabase(): SupportSQLiteDatabase {
        val db = emptyDatabase()
        val rewritten =
            setOf(
                "archive_template",
                "comic_directory",
                "volume_archive",
                "chapter_archive",
                "chapter_read",
                "reading_history",
                "comic_category",
            )
        db.createTables(2, skip = rewritten)
        db.execSQL("CREATE TABLE chapter_template (id INTEGER PRIMARY KEY, label TEXT, pattern TEXT, is_default INTEGER, priority INTEGER)")
        db.execSQL(
            "CREATE TABLE comic_directory (id INTEGER PRIMARY KEY, name TEXT, path TEXT, cover TEXT, banner TEXT, " +
                "last_modified INTEGER, chapter_template_fk INTEGER, external_sync_enabled INTEGER, hidden INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE chapter_archive (id INTEGER PRIMARY KEY, chapter TEXT, path TEXT, chapter_sort TEXT, checksum TEXT, " +
                "fast_hash TEXT, comic_directory_fk INTEGER, last_modified INTEGER)",
        )
        db.execSQL("CREATE TABLE chapter_read (comic_directory_id INTEGER, chapter_archive_id INTEGER, created_at INTEGER)")
        db.execSQL(
            "CREATE TABLE reading_history (comic_directory_id INTEGER, chapter_archive_id INTEGER, last_page INTEGER, " +
                "is_completed INTEGER, updated_at INTEGER)",
        )
        db.execSQL("CREATE TABLE manga_category (id INTEGER PRIMARY KEY, comic_directory_fk INTEGER, category_id INTEGER)")
        return db
    }

    @Test
    fun `migration 1 to 2 keeps the library, progress and categories of the user`() {
        val db = versionOneDatabase()
        db.execSQL("INSERT INTO chapter_template VALUES (3, 'mine', 'Ch. {chapter}', 0, 1)")
        db.execSQL("INSERT INTO comic_directory VALUES (1, 'Akira', '/akira', 'c', 'b', 5, 3, 0, 1)")
        db.execSQL("INSERT INTO chapter_archive VALUES (7, '1', '/akira/1.cbz', '1', 'sum', 'fast', 1, 5)")
        db.execSQL("INSERT INTO chapter_read VALUES (1, 7, 100)")
        db.execSQL("INSERT INTO reading_history VALUES (1, 7, 12, 0, 200)")
        db.execSQL("INSERT INTO manga_category VALUES (2, 1, 4)")

        MIGRATION_1_2.migrate(db)

        assertEquals(listOf(listOf("3", "mine", "CHAPTER")), db.rows("SELECT id, label, type FROM archive_template"))
        assertEquals(
            listOf(listOf("Akira", "3", "0", "1")),
            db.rows("SELECT name, archive_template_fk, external_sync_enabled, hidden FROM comic_directory"),
        )
        assertEquals(listOf(listOf("7", "sum", "0", null)), db.rows("SELECT id, checksum, is_special, volume_id_fk FROM chapter_archive"))
        assertEquals(listOf(listOf("1", "1", "7", "100")), db.rows("SELECT * FROM chapter_read"))
        assertEquals(
            listOf(listOf("1", "7", "12", "200")),
            db.rows("SELECT chapter_sort, chapter_archive_id, last_page, updated_at FROM reading_history"),
        )
        assertEquals(listOf(listOf("2", "1", "4")), db.rows("SELECT id, comic_directory_fk, category_id FROM comic_category"))
    }

    @Test
    fun `migration 2 to 3 renames columns without losing rows`() {
        val db = emptyDatabase().apply { createTables(2) }
        db.execSQL("INSERT INTO comic_metadata VALUES (1, 'Akira', 'd', 'r', 'done', 1982, 'ANILIST', 1, 1)")
        db.execSQL("INSERT INTO mangadex_source (id, mangadex_id, comic_metadata_fk) VALUES (1, 'md', 1)")
        db.execSQL("INSERT INTO chapter_read VALUES (1, '1', 7, 100)")
        db.execSQL("INSERT INTO reading_history VALUES (1, '1', 7, 12, 0, 200)")
        db.execSQL("INSERT INTO comic_category VALUES (2, 1, 4)")

        MIGRATION_2_3.migrate(db)

        db.assertMatchesSchema(3)
        assertEquals(listOf(listOf("Akira", "1982")), db.rows("SELECT title, publication FROM comic_metadata"))
        assertEquals(listOf(listOf("md")), db.rows("SELECT mangadex_id FROM mangadex_source"))
        assertEquals(listOf(listOf("1", "1", "7", "100")), db.rows("SELECT * FROM chapter_read"))
        assertEquals(listOf(listOf("1", "12")), db.rows("SELECT comic_directory_fk, last_page FROM reading_history"))
        assertEquals(listOf(listOf("1", "4")), db.rows("SELECT comic_directory_fk, category_fk FROM comic_category"))
    }

    @Test
    fun `migration 3 to 4 drops the chapter metadata table`() {
        val db = emptyDatabase().apply { createTables(3) }

        MIGRATION_3_4.migrate(db)

        db.assertMatchesSchema(4)
    }

    @Test
    fun `migration 4 to 5 creates the sync history log`() {
        val db = emptyDatabase().apply { createTables(4) }

        MIGRATION_4_5.migrate(db)

        db.assertMatchesSchema(5)
    }

    @Test
    fun `migration 5 to 6 keeps the chapters and their volume`() {
        val db = emptyDatabase().apply { createTables(5) }
        db.execSQL("INSERT INTO chapter_archive VALUES (7, '1', '/1.cbz', '1', 1, 'sum', 1, 9, 5)")

        MIGRATION_5_6.migrate(db)

        db.assertMatchesSchema(6)
        assertEquals(
            listOf(listOf("7", "/1.cbz", "1", "sum", "9")),
            db.rows("SELECT id, path, is_special, checksum, volume_fk FROM chapter_archive"),
        )
    }
}
