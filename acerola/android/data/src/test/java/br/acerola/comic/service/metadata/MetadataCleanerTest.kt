package br.acerola.comic.service.metadata

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.dao.metadata.ComicMetadataDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class MetadataCleanerTest {
    private val context = mockk<Context>()
    private val directoryDao = mockk<ComicDirectoryDao>(relaxed = true)
    private val comicMetadataDao = mockk<ComicMetadataDao>()
    private val folderUri = mockk<Uri>()
    private val cleaner = MetadataCleaner(context, directoryDao, comicMetadataDao)
    private val comic = MangaDirectoryFixtures.createMangaDirectory(id = 4L, cover = "content://cover", banner = "content://banner")

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentFile::class)
        every { Uri.parse(comic.path) } returns folderUri
        coEvery { comicMetadataDao.deleteByDirectoryId(4L) } returns 1
        coEvery { directoryDao.getDirectoryById(4L) } returns comic
    }

    @After
    fun tearDown() = unmockkStatic(Uri::class, DocumentFile::class)

    private fun document(name: String): DocumentFile {
        val doc = mockk<DocumentFile>()
        every { doc.name } returns name
        every { doc.delete() } returns true
        return doc
    }

    @Test
    fun `clearMetadata deletes only metadata files and keeps chapters and other images`() =
        runTest {
            val metadataFiles = listOf(document("comicinfo.XML"), document("cover.jpg"), document("banner.png"))
            val userFiles = listOf(document("Ch. 1.cbz"), document("001.jpg"), document("discovery.png"), document("notes.xml"))
            val folder = mockk<DocumentFile>()
            every { folder.listFiles() } returns (metadataFiles + userFiles).toTypedArray()
            every { DocumentFile.fromTreeUri(context, folderUri) } returns folder

            cleaner.clearMetadata(4L)

            metadataFiles.forEach { verify(exactly = 1) { it.delete() } }
            userFiles.forEach { verify(exactly = 0) { it.delete() } }
            coVerify(exactly = 1) { comicMetadataDao.deleteByDirectoryId(4L) }
            coVerify(exactly = 1) { directoryDao.update(comic.copy(cover = null, banner = null)) }
        }

    @Test
    fun `clearMetadata still clears the database when the folder cannot be read`() =
        runTest {
            every { DocumentFile.fromTreeUri(context, folderUri) } throws SecurityException("revoked")

            cleaner.clearMetadata(4L)

            coVerify(exactly = 1) { comicMetadataDao.deleteByDirectoryId(4L) }
            coVerify(exactly = 1) { directoryDao.update(comic.copy(cover = null, banner = null)) }
        }

    @Test
    fun `clearMetadata updates no directory when it does not exist`() =
        runTest {
            coEvery { directoryDao.getDirectoryById(4L) } returns null

            cleaner.clearMetadata(4L)

            coVerify(exactly = 0) { directoryDao.update(any()) }
        }
}
