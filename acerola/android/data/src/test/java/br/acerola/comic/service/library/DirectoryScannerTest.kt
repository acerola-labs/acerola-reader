package br.acerola.comic.service.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import arrow.core.left
import arrow.core.right
import br.acerola.comic.error.message.IoError
import br.acerola.comic.local.entity.archive.ArchiveTemplate
import br.acerola.comic.service.template.TemplateMatcher
import br.acerola.comic.util.file.ContentQueryHelper
import br.acerola.comic.util.file.FastFileMetadata
import br.acerola.comic.util.sort.SortType
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DirectoryScannerTest {
    private val context = mockk<Context>(relaxed = true)
    private val rootUri = mockk<Uri>()
    private val scanner = DirectoryScanner(context, TemplateMatcher())

    @Before
    fun setUp() {
        mockkStatic(DocumentsContract::class)
        mockkStatic(DocumentFile::class)
        mockkObject(ContentQueryHelper)
        every { DocumentsContract.getTreeDocumentId(rootUri) } returns "root"
        every { ContentQueryHelper.listFiles(any(), any(), any()) } returns emptyList<FastFileMetadata>().right()
    }

    @After
    fun tearDown() {
        unmockkStatic(DocumentsContract::class, DocumentFile::class)
        unmockkObject(ContentQueryHelper)
    }

    private fun folder(
        id: String,
        name: String,
    ) = FastFileMetadata(id = id, name = name, size = 0, lastModified = 0, mimeType = DocumentsContract.Document.MIME_TYPE_DIR)

    private fun file(
        id: String,
        name: String,
    ) = FastFileMetadata(id = id, name = name, size = 1, lastModified = 0, mimeType = "application/octet-stream")

    private fun children(
        docId: String,
        vararg items: FastFileMetadata,
    ) {
        every { ContentQueryHelper.listFiles(context, rootUri, docId) } returns items.toList().right()
    }

    private fun document(
        docId: String,
        name: String,
    ) {
        val uri = mockk<Uri>()
        val documentUri = mockk<Uri>()
        val doc = mockk<DocumentFile>()
        every { DocumentsContract.buildDocumentUriUsingTree(rootUri, docId) } returns uri
        every { DocumentFile.fromSingleUri(context, uri) } returns doc
        every { documentUri.toString() } returns "content://$docId"
        every { doc.uri } returns documentUri
        every { doc.name } returns name
        every { doc.lastModified() } returns 10L
    }

    private fun template(
        id: Long,
        pattern: String,
        type: SortType,
    ) = ArchiveTemplate(id = id, label = "t$id", pattern = pattern, type = type)

    @Test
    fun `finds a comic inside a category folder with its artwork and chapter template`() =
        runTest {
            children("root", folder("category", "Shonen"))
            children("category", folder("comic", "One Piece"))
            children("comic", file("cover", "cover.jpg"), file("banner", "banner.png"), file("c1", "Ch. 1.cbz"))
            document("comic", "One Piece")
            document("cover", "cover.jpg")
            document("banner", "banner.png")

            val result = scanner.buildLibrary(rootUri, listOf(template(3L, "Ch. {chapter}{extension}", SortType.CHAPTER)))

            val comic = result.single()
            assertEquals("One Piece", comic.name)
            assertEquals("content://comic", comic.path)
            assertEquals("content://cover", comic.cover)
            assertEquals("content://banner", comic.banner)
            assertEquals(3L, comic.archiveTemplateFk)
        }

    @Test
    fun `treats a folder of volume folders as a single comic`() =
        runTest {
            children("root", folder("comic", "Berserk"))
            children("comic", folder("v1", "Vol. 1"))
            children("v1", file("c1", "1.cbz"))
            document("comic", "Berserk")

            val result = scanner.buildLibrary(rootUri, emptyList())

            assertEquals(listOf("Berserk"), result.map { it.name })
        }

    @Test
    fun `ignores folders without any supported archive`() =
        runTest {
            children("root", folder("pictures", "Pictures"))
            children("pictures", file("a", "holiday.jpg"), file("b", "notes.txt"))

            val result = scanner.buildLibrary(rootUri, emptyList())

            assertTrue(result.isEmpty())
        }

    @Test
    fun `keeps scanning siblings when one folder cannot be listed`() =
        runTest {
            children("root", folder("broken", "Broken"), folder("comic", "Akira"))
            every { ContentQueryHelper.listFiles(context, rootUri, "broken") } returns IoError.FileReadError("broken").left()
            children("comic", file("c1", "1.cbz"))
            document("comic", "Akira")

            val result = scanner.buildLibrary(rootUri, emptyList())

            assertEquals(listOf("Akira"), result.map { it.name })
        }

    @Test
    fun `isVolumeName accepts configured templates and volume prefixes only`() {
        val templates = listOf("Tome {volume}")

        assertTrue(scanner.isVolumeName("Tome 2", templates))
        assertTrue(scanner.isVolumeName("vol. 3", emptyList()))
        assertTrue(scanner.isVolumeName("V01", emptyList()))
        assertFalse(scanner.isVolumeName("Extras", templates))
    }
}
