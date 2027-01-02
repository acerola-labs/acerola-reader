package br.acerola.comic.service.file

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.error.message.IoError
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

class FileStorageHandlerTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val folder = mockk<DocumentFile>()
    private val file = mockk<DocumentFile>()
    private val fileUri = mockk<Uri>()
    private val handler = FileStorageHandler(context)

    @Before
    fun setUp() {
        every { context.contentResolver } returns resolver
        every { file.uri } returns fileUri
        every { file.delete() } returns true
        every { fileUri.toString() } returns "content://saved"
    }

    private suspend fun save() = handler.saveFile(folder, "cover.jpg", "image/jpeg", byteArrayOf(4, 5))

    @Test
    fun `saveFile overwrites an existing file instead of creating a duplicate`() =
        runTest {
            val output = ByteArrayOutputStream()
            every { folder.findFile("cover.jpg") } returns file
            every { resolver.openOutputStream(fileUri, "wt") } returns output

            val result = save()

            assertEquals("content://saved", result.getOrNull())
            assertArrayEquals(byteArrayOf(4, 5), output.toByteArray())
            verify(exactly = 0) { folder.createFile(any(), any()) }
        }

    @Test
    fun `saveFile creates the file when it is missing`() =
        runTest {
            val output = ByteArrayOutputStream()
            every { folder.findFile("cover.jpg") } returns null
            every { folder.createFile("image/jpeg", "cover.jpg") } returns file
            every { resolver.openOutputStream(fileUri, "wt") } returns output

            val result = save()

            assertTrue(result.isRight())
            assertArrayEquals(byteArrayOf(4, 5), output.toByteArray())
        }

    @Test
    fun `saveFile fails when the folder is not writable`() =
        runTest {
            every { folder.findFile("cover.jpg") } returns null
            every { folder.createFile("image/jpeg", "cover.jpg") } returns null
            every { folder.uri } returns mockk()

            val result = save()

            assertTrue(result.leftOrNull() is IoError.FileWriteError)
        }

    @Test
    fun `saveFile removes the file it created when writing fails`() =
        runTest {
            every { folder.findFile("cover.jpg") } returns null
            every { folder.createFile("image/jpeg", "cover.jpg") } returns file
            every { resolver.openOutputStream(fileUri, "wt") } throws IOException("full")

            val result = save()

            assertTrue(result.isLeft())
            verify(exactly = 1) { file.delete() }
        }

    @Test
    fun `saveFile never deletes a file of the user when overwriting fails`() =
        runTest {
            every { folder.findFile("cover.jpg") } returns file
            every { resolver.openOutputStream(fileUri, "wt") } throws IOException("full")

            val result = save()

            assertTrue(result.isLeft())
            verify(exactly = 0) { file.delete() }
        }

    @Test
    fun `saveFile fails when the file cannot be opened for writing`() =
        runTest {
            every { folder.findFile("cover.jpg") } returns file
            every { resolver.openOutputStream(fileUri, "wt") } returns null

            assertTrue(save().leftOrNull() is IoError.FileWriteError)
        }
}
