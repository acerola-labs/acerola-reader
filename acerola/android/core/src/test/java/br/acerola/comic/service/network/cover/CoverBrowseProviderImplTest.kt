package br.acerola.comic.service.network.cover

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.local.entity.archive.ComicDirectory
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException

private const val THUMBNAIL_FILE = "br.acerola.comic.service.network.cover.CoverThumbnailKt"

@RunWith(RobolectricTestRunner::class)
class CoverBrowseProviderImplTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val comicDirectoryDao = mockk<ComicDirectoryDao>()
    private val remoteCoverCache = mockk<RemoteCoverCache>()
    private val provider = CoverBrowseProviderImpl(context, comicDirectoryDao, remoteCoverCache)

    private val comic =
        ComicDirectory(
            id = 7,
            name = "Berserk",
            path = "path",
            cover = "content://file/cover",
            banner = null,
            lastModified = 42L,
            archiveTemplateFk = null,
        )

    @Before
    fun setup() {
        mockkStatic(THUMBNAIL_FILE)
        every { context.contentResolver } returns resolver
        coEvery { comicDirectoryDao.getDirectoryByName("Berserk") } returns comic
    }

    @After
    fun tearDown() {
        unmockkStatic(THUMBNAIL_FILE)
    }

    @Test
    fun `sends the thumbnail of the cover with the comic version`() {
        every { resolver.openInputStream(Uri.parse("content://file/cover")) } returns ByteArrayInputStream(byteArrayOf(1, 2))
        every { coverThumbnail(byteArrayOf(1, 2)) } returns byteArrayOf(9)

        val entry = provider.getLocalCover("Berserk")

        assertThat(entry.coverVersion).isEqualTo(42L)
        assertThat(entry.bytes).isEqualTo(byteArrayOf(9))
    }

    @Test
    fun `an unreadable cover is sent without bytes`() {
        every { resolver.openInputStream(any()) } throws FileNotFoundException("gone")

        val entry = provider.getLocalCover("Berserk")

        assertThat(entry.coverVersion).isEqualTo(42L)
        assertThat(entry.bytes).isNull()
    }

    @Test
    fun `an unknown comic has no cover and version zero`() {
        coEvery { comicDirectoryDao.getDirectoryByName("Unknown") } returns null

        val entry = provider.getLocalCover("Unknown")

        assertThat(entry.coverVersion).isEqualTo(0L)
        assertThat(entry.bytes).isNull()
    }

    @Test
    fun `a remote cover is stored in the cache and its uri returned`() {
        val bytes = byteArrayOf(3)
        every { remoteCoverCache.save("peer", "Berserk", 42L, bytes) } returns "file:///cache/cover.jpg"

        assertThat(provider.saveRemoteCover("peer", "Berserk", 42L, bytes)).isEqualTo("file:///cache/cover.jpg")
    }
}
