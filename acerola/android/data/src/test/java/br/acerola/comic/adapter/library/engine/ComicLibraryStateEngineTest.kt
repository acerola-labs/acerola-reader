package br.acerola.comic.adapter.library.engine

import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.error.message.LibrarySyncError
import br.acerola.comic.fixtures.MangaDirectoryFixtures
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ComicLibraryStateEngineTest {
    private val context = mockk<Context>(relaxed = true)
    private val directoryDao = mockk<ComicDirectoryDao>(relaxed = true)
    private val folderUri = mockk<Uri>()
    private val folderDoc = mockk<DocumentFile>()
    private val engine = ComicLibraryStateEngine(directoryDao, context)
    private val comic = MangaDirectoryFixtures.createMangaDirectory(id = 7L)

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentFile::class)
        every { Uri.parse(comic.path) } returns folderUri
        every { DocumentFile.fromSingleUri(context, folderUri) } returns folderDoc
        every { folderDoc.delete() } returns true
        coEvery { directoryDao.getDirectoryById(7L) } returns comic
    }

    @After
    fun tearDown() = unmockkStatic(Uri::class, DocumentFile::class)

    @Test
    fun `deleteManga deletes the comic folder and then its row`() =
        runTest {
            val result = engine.deleteManga(7L)

            assertTrue(result.isRight())
            coVerifyOrder {
                folderDoc.delete()
                directoryDao.delete(comic)
            }
        }

    @Test
    fun `deleteManga touches nothing when the comic is unknown`() =
        runTest {
            coEvery { directoryDao.getDirectoryById(99L) } returns null

            val result = engine.deleteManga(99L)

            assertTrue(result.isRight())
            coVerify(exactly = 0) { folderDoc.delete() }
            coVerify(exactly = 0) { directoryDao.delete(any()) }
        }

    @Test
    fun `deleteManga keeps the row when deleting the folder throws`() =
        runTest {
            every { folderDoc.delete() } throws SecurityException("revoked")

            val result = engine.deleteManga(7L)

            assertTrue(result.leftOrNull() is LibrarySyncError.UnexpectedError)
            coVerify(exactly = 0) { directoryDao.delete(any()) }
        }

    @Test
    fun `setMangaHidden only flags the row and never deletes files`() =
        runTest {
            engine.setMangaHidden(7L, hidden = true)

            coVerify(exactly = 1) { directoryDao.setDirectoryHidden(7L, hidden = true) }
            coVerify(exactly = 0) { folderDoc.delete() }
            coVerify(exactly = 0) { directoryDao.delete(any()) }
        }

    @Test
    fun `hideManga hides a visible comic`() =
        runTest {
            engine.hideManga(7L)

            coVerify(exactly = 1) { directoryDao.setDirectoryHidden(7L, hidden = true) }
            coVerify(exactly = 0) { folderDoc.delete() }
        }

    @Test
    fun `hideManga shows a hidden comic again`() =
        runTest {
            coEvery { directoryDao.getDirectoryById(7L) } returns comic.copy(hidden = true)

            engine.hideManga(7L)

            coVerify(exactly = 1) { directoryDao.setDirectoryHidden(7L, hidden = false) }
        }

    @Test
    fun `updateMangaSettings persists the external sync flag`() =
        runTest {
            engine.updateMangaSettings(7L, externalSyncEnabled = false)

            coVerify(exactly = 1) { directoryDao.update(comic.copy(externalSyncEnabled = false)) }
        }

    @Test
    fun `updateMangaSettings reports database failures`() =
        runTest {
            coEvery { directoryDao.update(any()) } throws SQLiteException("locked")

            val result = engine.updateMangaSettings(7L, externalSyncEnabled = false)

            assertTrue(result.leftOrNull() is LibrarySyncError.DatabaseError)
        }

    @Test
    fun `deleteManga keeps the row when the folder is still there`() =
        runTest {
            every { folderDoc.delete() } returns false
            every { folderDoc.exists() } returns true

            val result = engine.deleteManga(7L)

            assertTrue(result.isLeft())
            coVerify(exactly = 0) { directoryDao.delete(any()) }
        }

    @Test
    fun `deleteManga removes the row when the folder was already gone`() =
        runTest {
            every { folderDoc.delete() } returns false
            every { folderDoc.exists() } returns false

            val result = engine.deleteManga(7L)

            assertTrue(result.isRight())
            coVerify(exactly = 1) { directoryDao.delete(comic) }
        }
}
