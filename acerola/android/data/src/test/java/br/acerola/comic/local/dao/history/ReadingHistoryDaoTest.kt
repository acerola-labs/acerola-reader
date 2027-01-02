package br.acerola.comic.local.dao.history

import androidx.room.Room
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.database.AcerolaDatabase
import br.acerola.comic.local.entity.archive.ChapterArchive
import br.acerola.comic.local.entity.history.ChapterRead
import br.acerola.comic.local.entity.history.ReadingHistory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ReadingHistoryDaoTest {
    private lateinit var database: AcerolaDatabase
    private lateinit var dao: ReadingHistoryDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AcerolaDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.readingHistoryDao()
    }

    @After
    fun tearDown() = database.close()

    private suspend fun insertComic(id: Long) {
        database.comicDirectoryDao().insert(MangaDirectoryFixtures.createMangaDirectory(id = id, name = "Comic $id"))
    }

    private fun history(
        comicId: Long,
        page: Int,
        updatedAt: Long,
        sort: String = "1",
    ) = ReadingHistory(comicDirectoryFk = comicId, chapterSort = sort, lastPage = page, updatedAt = updatedAt)

    @Test
    fun `upsertHistory keeps a single entry per comic`() =
        runTest {
            insertComic(1L)

            dao.upsertHistory(history(1L, page = 3, updatedAt = 10L))
            dao.upsertHistory(history(1L, page = 7, updatedAt = 20L, sort = "2"))

            val all = dao.observeAllRecentHistories().first()
            assertEquals(listOf(history(1L, page = 7, updatedAt = 20L, sort = "2")), all)
        }

    @Test
    fun `histories with chapter are newest first and tolerate a missing file`() =
        runTest {
            insertComic(1L)
            insertComic(2L)
            database.chapterArchiveDao().insert(
                ChapterArchive(chapter = "Ch. 1", path = "/1.cbz", chapterSort = "1", folderPathFk = 1L),
            )

            dao.upsertHistory(history(1L, page = 1, updatedAt = 10L))
            dao.upsertHistory(history(2L, page = 2, updatedAt = 20L))

            val result = dao.observeAllRecentHistoriesWithChapter().first()
            assertEquals(listOf(2L, 1L), result.map { it.comicDirectoryId })
            assertNull(result[0].chapterName)
            assertEquals("Ch. 1", result[1].chapterName)
        }

    @Test
    fun `updating chapter ids by sort only touches the matching comic and chapter`() =
        runTest {
            insertComic(1L)
            insertComic(2L)
            dao.upsertHistory(history(1L, page = 1, updatedAt = 1L))
            dao.upsertHistory(history(2L, page = 1, updatedAt = 2L))
            dao.upsertChapterRead(ChapterRead(comicDirectoryFk = 1L, chapterSort = "1", createdAt = 1L))
            dao.upsertChapterRead(ChapterRead(comicDirectoryFk = 1L, chapterSort = "2", createdAt = 1L))

            dao.updateHistoryChapterIdBySort(comicId = 1L, chapterSort = "1", newId = 50L)
            dao.updateChapterReadIdBySort(comicId = 1L, chapterSort = "2", newId = 60L)

            assertEquals(50L, dao.observeHistoryByDirectoryId(1L).first()?.chapterArchiveFk)
            assertNull(dao.observeHistoryByDirectoryId(2L).first()?.chapterArchiveFk)
            val reads = dao.observeAllChapterReads().first().associate { it.chapterSort to it.chapterArchiveFk }
            assertEquals(mapOf("1" to null, "2" to 60L), reads)
        }

    @Test
    fun `deleteChapterRead unmarks only that chapter`() =
        runTest {
            insertComic(1L)
            dao.upsertChapterRead(ChapterRead(comicDirectoryFk = 1L, chapterSort = "1"))
            dao.upsertChapterRead(ChapterRead(comicDirectoryFk = 1L, chapterSort = "2"))

            dao.deleteChapterRead(comicId = 1L, chapterSort = "1")

            assertEquals(listOf("2"), dao.observeReadChaptersByDirectoryId(1L).first())
        }

    @Test
    fun `deleting a comic removes its history and read marks`() =
        runTest {
            val comic = MangaDirectoryFixtures.createMangaDirectory(id = 1L)
            database.comicDirectoryDao().insert(comic)
            dao.upsertHistory(history(1L, page = 1, updatedAt = 1L))
            dao.upsertChapterRead(ChapterRead(comicDirectoryFk = 1L, chapterSort = "1"))

            database.comicDirectoryDao().delete(comic)

            assertEquals(emptyList<ReadingHistory>(), dao.observeAllRecentHistories().first())
            assertEquals(emptyList<ChapterRead>(), dao.observeAllChapterReads().first())
        }
}
