package br.acerola.comic.config.permission

import android.content.ContentResolver
import android.content.Context
import android.content.UriPermission
import android.net.Uri
import br.acerola.comic.config.preference.ComicDirectoryPreference
import br.acerola.comic.error.message.LibrarySyncError
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FileSystemAccessManagerTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>(relaxed = true)
    private val uri = mockk<Uri>()
    private val manager = FileSystemAccessManager(context)

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkObject(ComicDirectoryPreference)
        every { context.contentResolver } returns resolver
        every { uri.toString() } returns "content://library"
        every { Uri.parse("content://library") } returns uri
        coEvery { ComicDirectoryPreference.saveFolderUri(any(), any()) } just runs
        coEvery { ComicDirectoryPreference.clearFolderUri(any()) } just runs
        every { ComicDirectoryPreference.folderUriFlow(any()) } returns flowOf("content://library")
    }

    @After
    fun tearDown() {
        unmockkStatic(Uri::class)
        unmockkObject(ComicDirectoryPreference)
    }

    private fun grant(canRead: Boolean) {
        val permission = mockk<UriPermission>()
        every { permission.uri } returns uri
        every { permission.isReadPermission } returns canRead
        every { resolver.persistedUriPermissions } returns listOf(permission)
    }

    @Test
    fun `saveFolderUri persists the granted folder`() =
        runTest {
            val result = manager.saveFolderUri(uri)

            assertTrue(result.isRight())
            assertEquals(uri, manager.folderUri)
            coVerify(exactly = 1) { ComicDirectoryPreference.saveFolderUri(context, "content://library") }
        }

    @Test
    fun `saveFolderUri saves nothing when the permission is denied`() =
        runTest {
            every { resolver.takePersistableUriPermission(uri, any()) } throws SecurityException("denied")

            val result = manager.saveFolderUri(uri)

            assertTrue(result.leftOrNull() is LibrarySyncError.FolderAccessDenied)
            assertNull(manager.folderUri)
            coVerify(exactly = 0) { ComicDirectoryPreference.saveFolderUri(any(), any()) }
        }

    @Test
    fun `saveFolderUri with null forgets the folder`() =
        runTest {
            manager.saveFolderUri(uri)

            manager.saveFolderUri(null)

            assertNull(manager.folderUri)
            coVerify(exactly = 1) { ComicDirectoryPreference.clearFolderUri(context) }
        }

    @Test
    fun `loadFolderUri restores a folder that still has read permission`() =
        runTest {
            grant(canRead = true)

            manager.loadFolderUri()

            assertEquals(uri, manager.folderUri)
        }

    @Test
    fun `loadFolderUri ignores a folder whose read permission was revoked`() =
        runTest {
            grant(canRead = false)

            manager.loadFolderUri()

            assertNull(manager.folderUri)
        }
}
