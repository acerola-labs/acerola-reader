package br.acerola.comic.service.network

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.adapter.contract.gateway.ComicSingleSyncGateway
import br.acerola.comic.config.preference.ComicDirectoryPreference
import br.acerola.comic.local.dao.archive.ChapterArchiveDao
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.entity.archive.ChapterArchive
import br.acerola.comic.local.entity.archive.ComicDirectory
import br.acerola.comic.local.entity.relation.LibrarySummaryRow
import br.acerola.comic.usecase.network.RegisterSyncedChapterUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class FileSyncProviderImplTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val comicDirectoryDao = mockk<ComicDirectoryDao>(relaxed = true)
    private val chapterArchiveDao = mockk<ChapterArchiveDao>(relaxed = true)
    private val registerSyncedChapter = mockk<RegisterSyncedChapterUseCase>()
    private val comicInfoEngine = mockk<ComicSingleSyncGateway>(relaxed = true)

    private val root = mockk<DocumentFile>(relaxed = true)
    private val folder = mockk<DocumentFile>(relaxed = true)
    private val tempFile = mockk<DocumentFile>(relaxed = true)
    private val written = ByteArrayOutputStream()

    private val comic =
        ComicDirectory(
            id = 7,
            name = "Berserk",
            path = "content://tree/berserk",
            cover = null,
            banner = null,
            lastModified = 1L,
            archiveTemplateFk = null,
        )

    private lateinit var provider: FileSyncProviderImpl

    @Before
    fun setup() {
        mockkStatic(DocumentFile::class)
        mockkObject(ComicDirectoryPreference)
        every { context.contentResolver } returns resolver
        every { ComicDirectoryPreference.folderUriFlow(any()) } returns flowOf("content://tree/root")
        every { DocumentFile.fromTreeUri(context, Uri.parse("content://tree/root")) } returns root
        every { DocumentFile.fromTreeUri(context, Uri.parse(comic.path)) } returns folder
        coEvery { comicDirectoryDao.getDirectoryByName("Berserk") } returns comic
        coEvery { comicDirectoryDao.getDirectoryByName("Unknown") } returns null
        coEvery { registerSyncedChapter(any(), any(), any(), any(), any()) } returns 1L

        every { tempFile.uri } returns Uri.parse("content://file/temp")
        every { tempFile.renameTo(any()) } answers {
            every { tempFile.name } returns firstArg()
            true
        }
        every { folder.uri } returns Uri.parse("content://doc/berserk")
        every { folder.findFile(any()) } returns null
        every { folder.createFile(any(), any()) } returns tempFile
        every { resolver.openOutputStream(Uri.parse("content://file/temp"), "wt") } returns written

        provider = FileSyncProviderImpl(context, comicDirectoryDao, chapterArchiveDao, registerSyncedChapter, comicInfoEngine)
    }

    @After
    fun tearDown() {
        unmockkStatic(DocumentFile::class)
        unmockkObject(ComicDirectoryPreference)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(separator = "") { "%02x".format(it) }

    private fun chapter(
        name: String,
        checksum: String?,
    ) = ChapterArchive(chapter = name, path = "content://file/$name", chapterSort = name, checksum = checksum, folderPathFk = 7)

    private fun serveChapter(stream: InputStream) {
        coEvery { chapterArchiveDao.getChapterByDirectoryAndChapter(7, "1") } returns chapter("1", "abc")
        every { resolver.openInputStream(Uri.parse("content://file/1")) } returns stream
    }

    private fun receiveTemp(bytes: ByteArray) {
        every { resolver.openInputStream(Uri.parse("content://file/temp")) } answers { ByteArrayInputStream(bytes) }
    }

    @Test
    fun `a chapter is read in chunks until an empty one`() {
        serveChapter(ByteArrayInputStream(byteArrayOf(1, 2, 3)))

        val handle = provider.openChapterForRead("Berserk", "1")

        assertThat(provider.readChapterChunk(handle, 2u)).isEqualTo(byteArrayOf(1, 2))
        assertThat(provider.readChapterChunk(handle, 2u)).isEqualTo(byteArrayOf(3))
        assertThat(provider.readChapterChunk(handle, 2u)).isEmpty()
        provider.closeReadHandle(handle)
        assertThat(provider.readChapterChunk(handle, 2u)).isEmpty()
    }

    @Test
    fun `a zero byte read does not end the chapter`() {
        var calls = 0
        serveChapter(
            object : InputStream() {
                override fun read(): Int = -1

                override fun read(b: ByteArray): Int {
                    calls++
                    if (calls == 1) return 0
                    b[0] = 5
                    return 1
                }
            },
        )

        val handle = provider.openChapterForRead("Berserk", "1")

        assertThat(provider.readChapterChunk(handle, 4u)).isEqualTo(byteArrayOf(5))
    }

    @Test
    fun `an unknown comic cannot be opened for reading`() {
        assertThat(provider.openChapterForRead("Unknown", "1")).isEqualTo(-1L)
    }

    @Test
    fun `the manifest leaves out chapters without checksum or file`() {
        every { comicDirectoryDao.getAllDirectories() } returns flowOf(listOf(comic))
        coEvery { chapterArchiveDao.getChaptersListByDirectoryId(7) } returns
            listOf(chapter("1", "abc"), chapter("2", null), chapter("3", "def"))
        val present = mockk<DocumentFile>()
        every { present.exists() } returns true
        every { present.name } returns "1.cbz"
        every { present.length() } returns 10L
        val gone = mockk<DocumentFile>()
        every { gone.exists() } returns false
        every { DocumentFile.fromSingleUri(context, Uri.parse("content://file/1")) } returns present
        every { DocumentFile.fromSingleUri(context, Uri.parse("content://file/3")) } returns gone

        val manifest = provider.getFileManifest()

        assertThat(manifest.map { it.chapter }).containsExactly("1")
        assertThat(manifest.single().fileName).isEqualTo("1.cbz")
        assertThat(manifest.single().sizeBytes).isEqualTo(10uL)
    }

    @Test
    fun `the library summary comes from the database only`() {
        coEvery { chapterArchiveDao.getLibrarySummary() } returns listOf(LibrarySummaryRow("Berserk", 3, 9L))

        val summary = provider.getLibrarySummary().single()

        assertThat(summary.comicName).isEqualTo("Berserk")
        assertThat(summary.chapterCount).isEqualTo(3u)
        assertThat(summary.coverVersion).isEqualTo(9L)
        verify(exactly = 0) { DocumentFile.fromSingleUri(any(), any()) }
    }

    @Test
    fun `nothing is received without a library folder`() {
        every { ComicDirectoryPreference.folderUriFlow(any()) } returns flowOf(null)

        assertThat(provider.beginChapterWrite("Berserk", "1", "1.cbz", "abc", 3uL)).isEqualTo(-1L)
    }

    @Test
    fun `a chapter with the right checksum is renamed and registered`() {
        val bytes = byteArrayOf(1, 2, 3)
        receiveTemp(bytes)

        val handle = provider.beginChapterWrite("Berserk", "1", "1.cbz", sha256(bytes), 3uL)
        assertThat(provider.writeChapterChunk(handle, bytes)).isTrue()
        val finished = provider.finalizeChapterWrite(handle)

        assertThat(finished).isTrue()
        assertThat(written.toByteArray()).isEqualTo(bytes)
        verify { folder.createFile("application/octet-stream", "1.cbz.part") }
        verify { tempFile.renameTo("1.cbz") }
        verify(exactly = 0) { root.createDirectory(any()) }
        coVerify { registerSyncedChapter("Berserk", "1", sha256(bytes), "content://file/temp", "content://doc/berserk") }
    }

    @Test
    fun `a chapter with the wrong checksum is discarded`() {
        receiveTemp(byteArrayOf(9))

        val handle = provider.beginChapterWrite("Berserk", "1", "1.cbz", sha256(byteArrayOf(1)), 1uL)
        val finished = provider.finalizeChapterWrite(handle)

        assertThat(finished).isFalse()
        verify { tempFile.delete() }
        verify(exactly = 0) { tempFile.renameTo(any()) }
        coVerify(exactly = 0) { registerSyncedChapter(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `an aborted write deletes the partial file and refuses more chunks`() {
        val handle = provider.beginChapterWrite("Berserk", "1", "1.cbz", "abc", 3uL)

        provider.abortChapterWrite(handle)

        verify { tempFile.delete() }
        assertThat(provider.writeChapterChunk(handle, byteArrayOf(1))).isFalse()
        assertThat(provider.finalizeChapterWrite(handle)).isFalse()
    }

    @Test
    fun `an unknown extra kind is refused`() {
        val handle = provider.beginExtraWrite("Berserk", "script", "x.sh", "abc", 1uL)

        assertThat(handle).isEqualTo(-1L)
        verify(exactly = 0) { folder.createFile(any(), any()) }
    }

    @Test
    fun `a received cover replaces the old one and updates the comic`() {
        val bytes = byteArrayOf(4, 5)
        receiveTemp(bytes)
        val oldCover = mockk<DocumentFile>(relaxed = true)
        every { oldCover.name } returns "cover.png"
        every { oldCover.renameTo(any()) } returns true
        val page = mockk<DocumentFile>(relaxed = true)
        every { page.name } returns "001.jpg"
        every { folder.listFiles() } returns arrayOf(oldCover, page)

        val handle = provider.beginExtraWrite("Berserk", "cover", "whatever.png", sha256(bytes), 2uL)
        val finished = provider.finalizeExtraWrite(handle)

        assertThat(finished).isTrue()
        verify { oldCover.delete() }
        verify(exactly = 0) { page.delete() }
        verify(exactly = 0) { page.renameTo(any()) }
        verify { tempFile.renameTo("cover.jpg") }
        coVerify { comicDirectoryDao.update(match { it.id == 7L && it.cover == "content://file/temp" && it.lastModified > 1L }) }
    }

    private fun receiveOverExistingChapter(): Pair<DocumentFile, Boolean> {
        val bytes = byteArrayOf(1, 2, 3)
        receiveTemp(bytes)
        val current = mockk<DocumentFile>(relaxed = true)
        every { current.name } returns "1.cbz"
        every { current.renameTo(any()) } returns true
        every { folder.findFile("1.cbz") } returns current

        val handle = provider.beginChapterWrite("Berserk", "1", "1.cbz", sha256(bytes), 3uL)
        provider.writeChapterChunk(handle, bytes)
        return current to provider.finalizeChapterWrite(handle)
    }

    @Test
    fun `the current chapter is deleted only after the received one is in place`() {
        val (current, finished) = receiveOverExistingChapter()

        assertThat(finished).isTrue()
        verifyOrder {
            current.renameTo("1.cbz.acerola-old")
            tempFile.renameTo("1.cbz")
            current.delete()
        }
    }

    @Test
    fun `the current chapter comes back when the received one cannot be renamed`() {
        every { tempFile.renameTo(any()) } returns false

        val (current, finished) = receiveOverExistingChapter()

        assertThat(finished).isFalse()
        verify(exactly = 0) { current.delete() }
        verify { current.renameTo("1.cbz") }
        verify { tempFile.delete() }
        coVerify(exactly = 0) { registerSyncedChapter(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a rename accepted under another name counts as a failure`() {
        every { tempFile.renameTo(any()) } returns true
        every { tempFile.name } returns "1 (1).cbz"

        val (current, finished) = receiveOverExistingChapter()

        assertThat(finished).isFalse()
        verify(exactly = 0) { current.delete() }
        verify { current.renameTo("1.cbz") }
    }
}
