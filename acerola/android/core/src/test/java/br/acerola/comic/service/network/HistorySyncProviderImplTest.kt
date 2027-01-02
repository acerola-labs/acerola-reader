package br.acerola.comic.service.network

import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.dao.history.ReadingHistoryDao
import br.acerola.comic.local.entity.archive.ComicDirectory
import br.acerola.comic.local.entity.history.ChapterRead
import br.acerola.comic.local.entity.history.ReadingHistory
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Test
import p2p.FfiChapterReadEntry
import p2p.FfiReadingProgressEntry

class HistorySyncProviderImplTest {
    private val comicDirectoryDao = mockk<ComicDirectoryDao>()
    private val readingHistoryDao = mockk<ReadingHistoryDao>(relaxed = true)
    private val provider = HistorySyncProviderImpl(comicDirectoryDao, readingHistoryDao)

    private val comic =
        ComicDirectory(
            id = 7,
            name = "Berserk",
            path = "path",
            cover = null,
            banner = null,
            lastModified = 1L,
            archiveTemplateFk = null,
        )
    private val history = ReadingHistory(comicDirectoryFk = 7, chapterSort = "3", lastPage = 12, isCompleted = true, updatedAt = 100L)
    private val entry = FfiReadingProgressEntry(comicName = "Berserk", chapterSort = "3", lastPage = 12, isCompleted = true, updatedAt = 100L)

    @Before
    fun setup() {
        every { comicDirectoryDao.getAllDirectories() } returns flowOf(listOf(comic))
        coEvery { comicDirectoryDao.getDirectoryByName("Berserk") } returns comic
        coEvery { comicDirectoryDao.getDirectoryByName("Unknown") } returns null
    }

    @Test
    fun `progress is keyed by comic name and orphans are skipped`() {
        every { readingHistoryDao.observeAllRecentHistories() } returns flowOf(listOf(history, history.copy(comicDirectoryFk = 99)))

        assertThat(provider.getReadingProgress()).containsExactly(entry)
    }

    @Test
    fun `chapter reads are keyed by comic name and orphans are skipped`() {
        every { readingHistoryDao.observeAllChapterReads() } returns
            flowOf(listOf(ChapterRead(comicDirectoryFk = 7, chapterSort = "2", createdAt = 5L), ChapterRead(99, "1", createdAt = 6L)))

        assertThat(provider.getChaptersRead()).containsExactly(FfiChapterReadEntry(comicName = "Berserk", chapterSort = "2", createdAt = 5L))
    }

    @Test
    fun `progress is only sent when its chapter was selected`() {
        every { readingHistoryDao.observeHistoryByDirectoryId(7) } returns flowOf(history)

        assertThat(provider.getReadingProgressForChapters("Berserk", listOf("3", "4"))).containsExactly(entry)
        assertThat(provider.getReadingProgressForChapters("Berserk", listOf("4"))).isEmpty()
        assertThat(provider.getReadingProgressForChapters("Unknown", listOf("3"))).isEmpty()
    }

    @Test
    fun `remote progress is written to the local comic of the same name`() {
        assertThat(provider.applyReadingProgress(entry)).isTrue()

        coVerify { readingHistoryDao.upsertHistory(history) }
    }

    @Test
    fun `remote chapter read keeps its original date`() {
        assertThat(provider.applyChapterRead(FfiChapterReadEntry(comicName = "Berserk", chapterSort = "2", createdAt = 5L))).isTrue()

        coVerify { readingHistoryDao.upsertChapterRead(ChapterRead(comicDirectoryFk = 7, chapterSort = "2", createdAt = 5L)) }
    }

    @Test
    fun `remote entries for an unknown comic write nothing`() {
        assertThat(provider.applyReadingProgress(entry.copy(comicName = "Unknown"))).isFalse()
        assertThat(provider.applyChapterRead(FfiChapterReadEntry(comicName = "Unknown", chapterSort = "2", createdAt = 5L))).isFalse()

        coVerify(exactly = 0) { readingHistoryDao.upsertHistory(any()) }
        coVerify(exactly = 0) { readingHistoryDao.upsertChapterRead(any()) }
    }
}
