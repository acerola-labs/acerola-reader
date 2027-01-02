package br.acerola.comic.usecase.network

import br.acerola.comic.local.dao.archive.ChapterArchiveDao
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.entity.archive.ChapterArchive
import br.acerola.comic.local.entity.archive.ComicDirectory
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RegisterSyncedChapterUseCaseTest {
    private val comicDirectoryDao = mockk<ComicDirectoryDao>(relaxed = true)
    private val chapterArchiveDao = mockk<ChapterArchiveDao>(relaxed = true)
    private val useCase = RegisterSyncedChapterUseCase(comicDirectoryDao, chapterArchiveDao)

    @Test
    fun `creates the comic and the chapter when both are new`() =
        runTest {
            val comic = slot<ComicDirectory>()
            val chapter = slot<ChapterArchive>()
            coEvery { comicDirectoryDao.getDirectoryByName("Berserk") } returns null
            coEvery { comicDirectoryDao.insert(capture(comic)) } returns 7L
            coEvery { chapterArchiveDao.getChapterByDirectoryAndChapter(7L, "1") } returns null
            coEvery { chapterArchiveDao.insert(capture(chapter)) } returns 11L

            val id = useCase("Berserk", "1", "abc", "content://file", "content://folder")

            assertThat(id).isEqualTo(11L)
            assertThat(comic.captured.name).isEqualTo("Berserk")
            assertThat(comic.captured.path).isEqualTo("content://folder")
            assertThat(chapter.captured.folderPathFk).isEqualTo(7L)
            assertThat(chapter.captured.path).isEqualTo("content://file")
            assertThat(chapter.captured.checksum).isEqualTo("abc")
            assertThat(chapter.captured.chapterSort).isEqualTo("1")
        }

    @Test
    fun `updating a chapter keeps its order, special flag and volume`() =
        runTest {
            val comic = ComicDirectory(7, "Berserk", "folder", null, null, 1L, null)
            val existing =
                ChapterArchive(id = 5, chapter = "1", path = "old", chapterSort = "0.5", isSpecial = true, folderPathFk = 7, volumeFk = 3)
            val chapter = slot<ChapterArchive>()
            coEvery { comicDirectoryDao.getDirectoryByName("Berserk") } returns comic
            coEvery { chapterArchiveDao.getChapterByDirectoryAndChapter(7L, "1") } returns existing
            coEvery { chapterArchiveDao.update(capture(chapter)) } returns Unit

            val id = useCase("Berserk", "1", "abc", "new", "folder")

            assertThat(id).isEqualTo(5L)
            assertThat(chapter.captured)
                .isEqualTo(existing.copy(path = "new", checksum = "abc", lastModified = chapter.captured.lastModified))
            coVerify(exactly = 0) { comicDirectoryDao.insert(any()) }
            coVerify(exactly = 0) { chapterArchiveDao.insert(any()) }
        }
}
