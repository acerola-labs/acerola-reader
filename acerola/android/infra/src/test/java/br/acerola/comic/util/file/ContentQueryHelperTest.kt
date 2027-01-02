package br.acerola.comic.util.file

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import br.acerola.comic.error.message.IoError
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ContentQueryHelperTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val treeUri = mockk<Uri>()
    private val childrenUri = mockk<Uri>()
    private val cursor = mockk<Cursor>(relaxed = true)

    private val columns =
        listOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

    @Before
    fun setUp() {
        mockkStatic(DocumentsContract::class)
        every { context.contentResolver } returns resolver
        every { DocumentsContract.getTreeDocumentId(treeUri) } returns "root"
        every { DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, any()) } returns childrenUri
        every { resolver.query(childrenUri, any(), any(), any(), any()) } returns cursor
        columns.forEachIndexed { index, column -> every { cursor.getColumnIndex(column) } returns index }
    }

    @After
    fun tearDown() = unmockkStatic(DocumentsContract::class)

    @Test
    fun `listFiles maps the rows, skipping the ones without id`() {
        every { cursor.moveToNext() } returnsMany listOf(true, true, true, false)
        every { cursor.getString(0) } returnsMany listOf("a", null, "c")
        every { cursor.getString(1) } returnsMany listOf("Ch. 1.cbz", null)
        every { cursor.getString(4) } returnsMany listOf("application/zip", DocumentsContract.Document.MIME_TYPE_DIR)
        every { cursor.getLong(2) } returns 10L
        every { cursor.getLong(3) } returns 20L

        val result = ContentQueryHelper.listFiles(context, treeUri).getOrNull()

        val expected =
            listOf(
                FastFileMetadata(id = "a", size = 10L, name = "Ch. 1.cbz", mimeType = "application/zip", lastModified = 20L),
                FastFileMetadata(
                    id = "c",
                    size = 10L,
                    name = "Unknown",
                    mimeType = DocumentsContract.Document.MIME_TYPE_DIR,
                    lastModified = 20L,
                ),
            )
        assertEquals(expected, result)
        assertEquals(listOf(true, false), result?.map { it.isFile })
        verify(exactly = 1) { cursor.close() }
    }

    @Test
    fun `listFiles lists the given parent instead of the tree root`() {
        every { cursor.moveToNext() } returns false

        ContentQueryHelper.listFiles(context, treeUri, "child")

        verify(exactly = 1) { DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, "child") }
    }

    @Test
    fun `listFiles returns a read error when the provider throws`() {
        every { resolver.query(childrenUri, any(), any(), any(), any()) } throws SecurityException("revoked")

        val result = ContentQueryHelper.listFiles(context, treeUri)

        assertTrue(result.leftOrNull() is IoError.FileReadError)
    }
}
