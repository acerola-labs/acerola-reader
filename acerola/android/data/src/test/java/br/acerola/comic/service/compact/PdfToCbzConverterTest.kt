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
import java.io.FileNotFoundException

class PdfToCbzConverterTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val folder = mockk<DocumentFile>()
    private val pdf = mockk<DocumentFile>()
    private val pdfUri = mockk<Uri>()
    private val converter = PdfToCbzConverter(context)

    @Before
    fun setUp() {
        every { context.contentResolver } returns resolver
        every { pdf.uri } returns pdfUri
        every { pdf.name } returns "book.pdf"
    }

    @Test
    fun `convertPdfToCbz creates nothing when the PDF has no descriptor`() =
        runTest {
            every { resolver.openFileDescriptor(pdfUri, "r") } returns null

            val result = converter.convertPdfToCbz(folder, pdf, "book.cbz")

            val error = result.leftOrNull() as IoError.FileReadError
            assertEquals("book.pdf", error.path)
            verify(exactly = 0) { folder.createFile(any(), any()) }
        }

    @Test
    fun `convertPdfToCbz creates nothing when the PDF cannot be opened`() =
        runTest {
            every { resolver.openFileDescriptor(pdfUri, "r") } throws FileNotFoundException("gone")

            val result = converter.convertPdfToCbz(folder, pdf, "book.cbz")

            assertTrue(result.isLeft())
            verify(exactly = 0) { folder.createFile(any(), any()) }
        }
}
