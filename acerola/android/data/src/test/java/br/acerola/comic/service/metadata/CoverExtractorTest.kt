package br.acerola.comic.service.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import arrow.core.left
import arrow.core.right
import br.acerola.comic.error.message.IoError
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.dao.archive.ChapterArchiveDao
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.dao.archive.VolumeArchiveDao
import br.acerola.comic.local.entity.archive.ChapterArchive
import br.acerola.comic.local.entity.archive.VolumeArchive
import br.acerola.comic.local.entity.relation.ChapterVolumeJoin
import br.acerola.comic.service.file.FileStorageHandler
import br.acerola.comic.service.reader.ChapterSourceFactory
import br.acerola.comic.service.reader.contract.PageSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class CoverExtractorTest {
    private val context = mockk<Context>()
    private val directoryDao = mockk<ComicDirectoryDao>(relaxed = true)
    private val chapterArchiveDao = mockk<ChapterArchiveDao>()
    private val volumeArchiveDao = mockk<VolumeArchiveDao>(relaxed = true)
    private val fileStorageHandler = mockk<FileStorageHandler>()
    private val chapterSourceFactory = mockk<ChapterSourceFactory>()
    private val source = mockk<PageSource>(relaxed = true)
    private val folder = mockk<DocumentFile>()
    private val oldCover = mockk<DocumentFile>()
    private val chapterFile = mockk<DocumentFile>()
    private val comic = MangaDirectoryFixtures.createMangaDirectory(id = 1L)
    private val chapter = ChapterArchive(id = 2L, chapter = "1", path = "/c/1.cbz", chapterSort = "1", folderPathFk = 1L)
    private val extractor =
        CoverExtractor(context, directoryDao, chapterArchiveDao, volumeArchiveDao, fileStorageHandler, chapterSourceFactory)

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentFile::class)
        mockkStatic(BitmapFactory::class)
        every { Uri.parse(any()) } returns mockk()
        every { DocumentFile.fromTreeUri(context, any()) } returns folder
        every { folder.listFiles() } returns arrayOf(oldCover, chapterFile)
        every { oldCover.name } returns "cover.png"
        every { oldCover.delete() } returns true
        every { oldCover.uri } returns mockk()
        every { chapterFile.name } returns "1.cbz"
        coEvery { directoryDao.getDirectoryById(1L) } returns comic
        every { chapterArchiveDao.getChaptersByDirectoryId(1L) } returns flowOf(listOf(ChapterVolumeJoin(chapter)))
        every { chapterSourceFactory.create(any()) } returns source.right()
        coEvery { source.openPage(0) } returns ByteArrayInputStream(byteArrayOf(1)).right()
        every { BitmapFactory.decodeStream(any()) } returns mockk<Bitmap>(relaxed = true)
        coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns "content://new-cover".right()
    }

    @After
    fun tearDown() = unmockkStatic(Uri::class, DocumentFile::class, BitmapFactory::class)

    @Test
    fun `extractFirstPageAsCover replaces the old cover and keeps the chapters`() =
        runTest {
            val result = extractor.extractFirstPageAsCover(1L)

            assertTrue(result.isRight())
            verify(exactly = 1) { oldCover.delete() }
            verify(exactly = 0) { chapterFile.delete() }
            coVerify(exactly = 1) { fileStorageHandler.saveFile(folder, "cover.jpg", "image/jpeg", any()) }
            coVerify(exactly = 1) { directoryDao.update(match { it.cover == "content://new-cover" }) }
            verify(exactly = 1) { source.close() }
        }

    @Test
    fun `extractFirstPageAsCover keeps the old cover when the page is not an image`() =
        runTest {
            every { BitmapFactory.decodeStream(any()) } returns null

            val result = extractor.extractFirstPageAsCover(1L)

            assertTrue(result.leftOrNull() is IoError.FileReadError)
            verify(exactly = 0) { oldCover.delete() }
            coVerify(exactly = 0) { directoryDao.update(any()) }
            verify(exactly = 1) { source.close() }
        }

    @Test
    fun `extractFirstPageAsCover touches no file when the comic has no chapters`() =
        runTest {
            every { chapterArchiveDao.getChaptersByDirectoryId(1L) } returns flowOf(emptyList())

            val result = extractor.extractFirstPageAsCover(1L)

            assertTrue(result.leftOrNull() is IoError.FileNotFound)
            verify(exactly = 0) { oldCover.delete() }
        }

    @Test
    fun `extractVolumeCover saves the cover on the volume and not on the comic`() =
        runTest {
            val volume = VolumeArchive(id = 9L, name = "Vol. 1", path = "content://vol", volumeSort = "1", comicDirectoryFk = 1L)
            coEvery { volumeArchiveDao.getVolumeById(9L) } returns volume
            coEvery { chapterArchiveDao.getChaptersByVolumePaged(1L, 9L, 1, 0) } returns listOf(ChapterVolumeJoin(chapter, volume))

            val result = extractor.extractVolumeCover(comicId = 1L, volumeId = 9L)

            assertTrue(result.isRight())
            coVerify(exactly = 1) { volumeArchiveDao.update(match { it.id == 9L && it.cover == "content://new-cover" }) }
            coVerify(exactly = 0) { directoryDao.update(any()) }
        }

    @Test
    fun `extractFirstPageAsCover keeps loose images and the old cover when saving fails`() =
        runTest {
            val page = mockk<DocumentFile>()
            every { page.name } returns "001.jpg"
            every { folder.listFiles() } returns arrayOf(oldCover, page)
            coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns IoError.FileWriteError("cover.jpg").left()

            assertTrue(extractor.extractFirstPageAsCover(1L).isLeft())
            verify(exactly = 0) { oldCover.delete() }

            coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns "content://new-cover".right()
            assertTrue(extractor.extractFirstPageAsCover(1L).isRight())
            verify(exactly = 1) { oldCover.delete() }
            verify(exactly = 0) { page.delete() }
        }
}
