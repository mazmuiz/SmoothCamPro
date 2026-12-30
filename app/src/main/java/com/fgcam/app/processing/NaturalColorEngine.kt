package com.fgcam.app.processing

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Conservative Hybrid color finishing for photo output. Applies restrained chroma
 * compression, very mild midtone contrast and a subtle warm-neutral highlight bias.
 */
object NaturalColorEngine {
    suspend fun apply(source: Bitmap, strength: Float = 0.18f, saturationScale: Float = 1.0f): Bitmap = withContext(Dispatchers.Default) {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return@withContext source
        val amount = strength.coerceIn(0f, 0.35f)
        if (amount <= 0.001f) return@withContext source

        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xff
            val r = ((p ushr 16) and 0xff) / 255f
            val g = ((p ushr 8) and 0xff) / 255f
            val b = (p and 0xff) / 255f
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            // Restrained chroma compression prevents neon foliage and oversaturated skin.
            val excess = ((chroma - 0.48f) / 0.52f).coerceIn(0f, 1f)
            val scale = (1f - amount * excess) * saturationScale.coerceIn(0.7f, 1.3f)
            // Gentle midtone contrast; leave deep shadows and specular highlights protected.
            val midtone = (1f - kotlin.math.abs(2f * y - 1f)).coerceIn(0f, 1f)
            val contrastOffset = (y - 0.5f) * (0.035f * amount / 0.35f) * midtone
            // A tiny warm-neutral lift only in brighter values; intentionally not a teal/orange LUT.
            val highlight = ((y - 0.55f) / 0.45f).coerceIn(0f, 1f) * (0.004f * amount / 0.35f)
            val nr = (y + (r - y) * scale + contrastOffset + highlight).coerceIn(0f, 1f)
            val ng = (y + (g - y) * scale + contrastOffset + highlight * 0.12f).coerceIn(0f, 1f)
            val nb = (y + (b - y) * scale + contrastOffset - highlight * 0.55f).coerceIn(0f, 1f)
            pixels[i] = (a shl 24) or
                ((nr * 255f + 0.5f).toInt() shl 16) or
                ((ng * 255f + 0.5f).toInt() shl 8) or
                (nb * 255f + 0.5f).toInt()
        }

        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }
}
