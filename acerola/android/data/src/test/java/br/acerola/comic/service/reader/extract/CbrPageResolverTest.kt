package br.acerola.comic.service.reader.extract

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import br.acerola.comic.dto.archive.ChapterFileDto
import br.acerola.comic.error.message.ChapterError
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

class CbrPageResolverTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()
    private val service = CbrPageResolver(context)
    private val chapter = ChapterFileDto(1, "ch", "content://library/ch.cbr", "1")

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.parse(chapter.path) } returns uri
        every { context.contentResolver } returns resolver
    }

    @After
    fun tearDown() = unmockkStatic(Uri::class)

    @Test
    fun `pages and files cannot be read before opening an archive`() =
        runTest {
            assertTrue(service.openPage(0).leftOrNull() is ChapterError.InvalidChapterData)
            assertTrue(service.getFileStream("ComicInfo.xml").leftOrNull() is ChapterError.InvalidChapterData)
            assertEquals(0, service.pageCount())
        }

    @Test
    fun `open reports the archive as corrupted when the uri cannot be read`() {
        every { resolver.openInputStream(uri) } returns null

        val error = service.open(chapter).leftOrNull()

        assertTrue(error is ChapterError.ArchiveCorrupted)
    }

    @Test
    fun `close deletes the temporary copy of a content archive`() {
        val cacheDir = temporaryFolder.newFolder()
        every { context.cacheDir } returns cacheDir
        every { resolver.openInputStream(uri) } returns ByteArrayInputStream(byteArrayOf(1, 2, 3))

        service.open(chapter)
        service.close()

        assertEquals(emptyList<String>(), cacheDir.list()?.toList())
    }
}
