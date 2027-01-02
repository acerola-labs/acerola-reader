package br.acerola.comic.service.compact

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.error.message.IoError
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

class CbzCompressorTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val folder = mockk<DocumentFile>()
    private val cbz = mockk<DocumentFile>()
    private val cbzUri = mockk<Uri>()
    private val compressor = CbzCompressor(context)

    @Before
    fun setUp() {
        every { context.contentResolver } returns resolver
        every { folder.createFile("application/octet-stream", "1.cbz") } returns cbz
        every { cbz.uri } returns cbzUri
        every { cbz.delete() } returns true
    }

    @Test
    fun `createCbz writes every page in order with its bytes`() =
        runTest {
            val output = ByteArrayOutputStream()
            every { resolver.openOutputStream(cbzUri) } returns output

            val result = compressor.createCbz(folder, "1.cbz", listOf("1.jpg" to byteArrayOf(1, 2), "2.jpg" to byteArrayOf(3)))

            assertTrue(result.isRight())
            val entries = mutableListOf<Pair<String, List<Byte>>>()
            ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    entries.add(entry.name to zip.readBytes().toList())
                    entry = zip.nextEntry
                }
            }
            assertEquals(listOf("1.jpg" to listOf<Byte>(1, 2), "2.jpg" to listOf<Byte>(3)), entries)
        }

    @Test
    fun `createCbz fails when the file cannot be created`() =
        runTest {
            every { folder.createFile("application/octet-stream", "1.cbz") } returns null

            val result = compressor.createCbz(folder, "1.cbz", listOf("1.jpg" to byteArrayOf(1)))

            assertTrue(result.leftOrNull() is IoError.FileWriteError)
        }

    @Test
    fun `createCbz removes the partial file when writing fails`() =
        runTest {
            every { resolver.openOutputStream(cbzUri) } throws IOException("disk full")

            val result = compressor.createCbz(folder, "1.cbz", listOf("1.jpg" to byteArrayOf(1)))

            assertTrue(result.leftOrNull() is IoError.FileWriteError)
            verify(exactly = 1) { cbz.delete() }
        }
}
