package net.adnan120hz.camera26

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.sqrt

/** Isolated still-photo focus effects; does not alter the existing camera pipelines. */
object CenterFocusProcessor {
    /** Keeps the centre sharp and blends progressively stronger blur toward the edges. */
    fun apply(src: Bitmap, strength01: Float, radius01: Float): Bitmap {
        val strength = strength01.coerceIn(0f, 1f)
        val radius = radius01.coerceIn(0.15f, 0.9f)
        if (strength <= 0.001f) return src
        val maxDim = 1600
        val scale = minOf(1f, maxDim.toFloat() / max(src.width, src.height))
        val work = if (scale < 1f) Bitmap.createScaledBitmap(
            src, (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1), true
        ) else src
        val w = work.width
        val h = work.height
        val blurred = blur(work, strength)
        val sharpPixels = IntArray(w * h)
        val blurPixels = IntArray(w * h)
        work.getPixels(sharpPixels, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val cx = (w - 1) * 0.5f
        val cy = (h - 1) * 0.5f
        val norm = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)
        for (y in 0 until h) for (x in 0 until w) {
            val d = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / norm
            val t = ((d - radius) / (1f - radius)).coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t) * strength
            val i = y * w + x
            val a = sharpPixels[i]; val b = blurPixels[i]
            val r = (((a ushr 16) and 255) * (1f - smooth) + ((b ushr 16) and 255) * smooth).toInt()
            val g = (((a ushr 8) and 255) * (1f - smooth) + ((b ushr 8) and 255) * smooth).toInt()
            val bl = ((a and 255) * (1f - smooth) + (b and 255) * smooth).toInt()
            out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        val focused = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(out, 0, w, 0, 0, w, h) }
        return if (focused.width == src.width && focused.height == src.height) focused
        else Bitmap.createScaledBitmap(focused, src.width, src.height, true)
    }

    private fun blur(src: Bitmap, strength: Float): Bitmap {
        var cur = src
        val divisor = 4f + strength * 13f
        repeat(2) {
            val small = Bitmap.createScaledBitmap(cur, max(1, src.width / divisor.toInt().coerceAtLeast(1)), max(1, src.height / divisor.toInt().coerceAtLeast(1)), true)
            cur = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        }
        return cur
    }
}
