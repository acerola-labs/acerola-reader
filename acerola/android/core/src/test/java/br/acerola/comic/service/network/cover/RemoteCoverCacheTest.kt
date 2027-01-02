package br.acerola.comic.service.network.cover

import android.content.Context
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI

class RemoteCoverCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var cache: RemoteCoverCache

    @Before
    fun setup() {
        val context = mockk<Context>()
        every { context.cacheDir } returns folder.root
        cache = RemoteCoverCache(context)
    }

    private fun files() = File(folder.root, "remote_covers").list().orEmpty().toList()

    @Test
    fun `finds only the saved version of the saved cover`() {
        assertThat(cache.find("peer", "Berserk", 7)).isNull()

        val uri = cache.save("peer", "Berserk", 7, byteArrayOf(1))

        assertThat(cache.find("peer", "Berserk", 7)).isEqualTo(uri)
        assertThat(cache.find("peer", "Berserk", 8)).isNull()
        assertThat(cache.find("other", "Berserk", 7)).isNull()
    }

    @Test
    fun `titles with only special characters do not share a file`() {
        val first = cache.save("peer", "進撃", 7, byteArrayOf(1))
        val second = cache.save("peer", "巨人", 7, byteArrayOf(2))

        assertThat(File(URI(first)).readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(File(URI(second)).readBytes()).isEqualTo(byteArrayOf(2))
    }

    @Test
    fun `a new version replaces the old file and the previous naming`() {
        cache.save("peer", "Berserk", 7, byteArrayOf(1))
        cache.save("peer", "Claymore", 1, byteArrayOf(1))
        File(folder.root, "remote_covers/peer_Berserk_6.jpg").writeBytes(byteArrayOf(1))

        cache.save("peer", "Berserk", 8, byteArrayOf(2))

        assertThat(cache.find("peer", "Berserk", 7)).isNull()
        assertThat(cache.find("peer", "Berserk", 8)).isNotNull()
        assertThat(cache.find("peer", "Claymore", 1)).isNotNull()
        assertThat(files()).hasSize(2)
    }

    @Test
    fun `an unknown version is never served from the cache`() {
        cache.save("peer", "Berserk", 0, byteArrayOf(1))

        assertThat(cache.find("peer", "Berserk", 0)).isNull()
    }
}
