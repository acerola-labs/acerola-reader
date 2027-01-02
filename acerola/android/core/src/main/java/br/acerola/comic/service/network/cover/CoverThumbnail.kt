package br.acerola.comic.service.network.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_WIDTH = 480
private const val MAX_HEIGHT = 720
private const val JPEG_QUALITY = 80

/**
 * Shrinks a cover to what a library grid shows: the original can have several MB, and a whole
 * library of them takes minutes over a relay. Keeps the original when it is already small, when it
 * cannot be decoded or when the result would not be smaller. Same sizes as Desktop's
 * `cover_thumbnail.rs`.
 */
internal fun coverThumbnail(original: ByteArray): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(original, 0, original.size, bounds)
    val ratio = min(MAX_WIDTH.toDouble() / bounds.outWidth, MAX_HEIGHT.toDouble() / bounds.outHeight)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || ratio >= 1) return original

    // Decodes already reduced (powers of two), so a huge cover never sits whole in memory.
    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((1 / ratio).toInt()) }
    val decoded = BitmapFactory.decodeByteArray(original, 0, original.size, options) ?: return original
    val scaled =
        decoded.scale(
            max(1, (bounds.outWidth * ratio).roundToInt()),
            max(1, (bounds.outHeight * ratio).roundToInt()),
        )

    val output = ByteArrayOutputStream()
    val encoded = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
    if (scaled !== decoded) decoded.recycle()
    scaled.recycle()

    return if (encoded && output.size() < original.size) output.toByteArray() else original
}