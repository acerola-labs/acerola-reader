package br.acerola.comic.service.archive

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import arrow.core.left
import arrow.core.right
import br.acerola.comic.error.message.IoError
import br.acerola.comic.fixtures.LookupFixtures
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.service.artwork.CoverSaver
import br.acerola.comic.service.file.FileStorageHandler
import io.mockk.MockKAnnotations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CoverSaverTest {
    @MockK lateinit var context: Context

    @MockK lateinit var directoryDao: ComicDirectoryDao

    @MockK lateinit var fileStorageHandler: FileStorageHandler

    private lateinit var service: CoverSaver

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        service = CoverSaver(directoryDao, fileStorageHandler, context)
        mockkStatic(DocumentFile::class)
        // The android.jar stub returns null here, and core-ktx's `toUri()` rejects null since 1.20.
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk()
    }

    @After
    fun tearDown() = unmockkStatic(DocumentFile::class, Uri::class)

    @Test
    fun `processCover should save image to disk and update database successfully`() =
        runTest {
            // Arrange
            val rootUri = mockk<Uri>()
            val coverDto = LookupFixtures.createCoverDto()
            val bytes = byteArrayOf(0, 1, 2)
            val comicDir = MangaDirectoryFixtures.createMangaDirectory(id = 1, name = "One Piece")

            val comicDoc = mockk<DocumentFile>()
            val savedFileDoc = mockk<DocumentFile>()
            val fileUri = mockk<Uri>()
            val dirUri = mockk<Uri>()

            every { DocumentFile.fromTreeUri(context, any()) } returns comicDoc
            every { comicDoc.isDirectory } returns true
            every { comicDoc.uri } returns dirUri
            every { comicDoc.listFiles() } returns emptyArray()
            every { comicDoc.findFile(any()) } returns savedFileDoc
            every { savedFileDoc.uri } returns fileUri
            every { fileUri.toString() } returns "content://cover/1"

            coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns "content://cover/1".right()
            coEvery { directoryDao.getDirectoryById(1) } returns comicDir
            coEvery { directoryDao.update(any()) } returns Unit

            // Act
            val result = service.processCover(rootUri, 1, bytes, coverDto.url, "One Piece", 100)

            // Assert
            assertTrue(result.isRight())
            result.onRight { assertEquals(1L, it) }
            coVerify { fileStorageHandler.saveFile(comicDoc, "cover.jpg", "image/jpeg", bytes) }
            coVerify { directoryDao.update(match { it.cover == "content://cover/1" }) }
        }

    @Test
    fun `processCover should return FileNotFound if unable to access FS`() =
        runTest {
            // Arrange
            val rootUri = mockk<Uri>()
            val bytes = byteArrayOf(0, 1, 2)
            val coverUrl = "https://mangadex.org/covers/1/a.jpg"
            val comicDir = MangaDirectoryFixtures.createMangaDirectory(id = 1, name = "One Piece")

            coEvery { directoryDao.getDirectoryById(1) } returns comicDir
            every { DocumentFile.fromTreeUri(context, any()) } returns null

            // Act
            val result = service.processCover(rootUri, 1, bytes, coverUrl, "One Piece", 100)

            // Assert
            assertTrue(result.isLeft())
            result.onLeft { assertTrue(it is IoError.FileNotFound) }
        }

    @Test
    fun `processCover removes the old cover only after saving and keeps loose images`() =
        runTest {
            val comicDoc = mockk<DocumentFile>()
            val oldCover = mockk<DocumentFile>()
            val page = mockk<DocumentFile>()
            every { DocumentFile.fromTreeUri(context, any()) } returns comicDoc
            every { comicDoc.isDirectory } returns true
            every { comicDoc.uri } returns mockk()
            every { comicDoc.listFiles() } returns arrayOf(oldCover, page)
            every { oldCover.name } returns "cover.png"
            every { oldCover.uri } returns mockk()
            every { oldCover.delete() } returns true
            every { page.name } returns "001.jpg"
            coEvery { directoryDao.getDirectoryById(1) } returns MangaDirectoryFixtures.createMangaDirectory(id = 1, name = "One Piece")
            coEvery { directoryDao.update(any()) } returns Unit

            coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns IoError.FileWriteError("cover.jpg").left()
            assertTrue(service.processCover(mockk(), 1, byteArrayOf(1), "https://cover", "One Piece", 100).isLeft())
            verify(exactly = 0) { oldCover.delete() }

            coEvery { fileStorageHandler.saveFile(any(), any(), any(), any()) } returns "content://cover/1".right()
            assertTrue(service.processCover(mockk(), 1, byteArrayOf(1), "https://cover", "One Piece", 100).isRight())
            verify(exactly = 1) { oldCover.delete() }
            verify(exactly = 0) { page.delete() }
        }
}
