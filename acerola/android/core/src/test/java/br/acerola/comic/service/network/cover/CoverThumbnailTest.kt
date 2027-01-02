package br.acerola.comic.service.network.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverThumbnailTest {
    private fun png(
        width: Int,
        height: Int,
    ): ByteArray {
        // Noise, like a real cover: a repeated pattern compresses better as PNG than as JPEG.
        val random = Random(1)
        val pixels = IntArray(width * height) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        val bitmap = createBitmap(width, height).apply { setPixels(pixels, 0, width, 0, 0, width, height) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test
    fun `a large cover is shrunk and keeps its proportion`() {
        val original = png(1200, 1800)

        val thumbnail = coverThumbnail(original)

        val decoded = BitmapFactory.decodeByteArray(thumbnail, 0, thumbnail.size)
        assertThat(thumbnail.size).isLessThan(original.size)
        assertThat(decoded.width to decoded.height).isEqualTo(480 to 720)
    }

    @Test
    fun `a small or unreadable cover is kept`() {
        val small = png(200, 300)
        val broken = "not an image".toByteArray()

        assertThat(coverThumbnail(small)).isEqualTo(small)
        assertThat(coverThumbnail(broken)).isEqualTo(broken)
    }
}