package br.acerola.comic.util.file

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class FileHashTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val file = mockk<DocumentFile>()
    private val uri = mockk<Uri>()
    private val abcHash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Before
    fun setUp() {
        every { context.contentResolver } returns resolver
        every { file.uri } returns uri
    }

    @Test
    fun `sha256 returns the lowercase hex digest of the content`() {
        every { resolver.openInputStream(uri) } returns ByteArrayInputStream("abc".toByteArray())

        assertEquals(abcHash, file.sha256(context))
    }

    @Test
    fun `sha256 keeps reading after an empty read`() {
        val chunks = ArrayDeque(listOf("a", "", "bc"))
        val stream =
            object : InputStream() {
                override fun read(): Int = throw UnsupportedOperationException()

                override fun read(buffer: ByteArray): Int {
                    val chunk = chunks.removeFirstOrNull()?.toByteArray() ?: return -1
                    chunk.copyInto(buffer)
                    return chunk.size
                }
            }
        every { resolver.openInputStream(uri) } returns stream

        assertEquals(abcHash, file.sha256(context))
    }

    @Test
    fun `sha256 fails instead of hashing nothing when the file cannot be opened`() {
        every { resolver.openInputStream(uri) } returns null

        assertThrows(IllegalStateException::class.java) { file.sha256(context) }
    }
}
