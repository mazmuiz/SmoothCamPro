package com.fgcam.app.processing

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Conservative skin-tone balancing for saved photos. This is a lightweight chroma
 * correction, not AI face/skin segmentation; it deliberately leaves luminance and
 * fine texture untouched and only makes a very small correction on likely skin pixels.
 */
object NaturalSkinTone {
    fun apply(source: Bitmap): Bitmap? {
        if (source.isRecycled || source.width < 2 || source.height < 2) return null
        return runCatching {
            val width = source.width
            val height = source.height
            val pixels = IntArray(width * height)
            source.getPixels(pixels, 0, width, 0, 0, width, height)
            val changed = java.util.concurrent.atomic.AtomicBoolean(false)
            val n = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
            (0 until n).map { t -> kotlin.concurrent.thread {
            for (i in (pixels.size.toLong() * t / n).toInt() until (pixels.size.toLong() * (t + 1) / n).toInt()) {
                val color = pixels[i]
                val a = color ushr 24 and 0xff
                val r = color ushr 16 and 0xff
                val g = color ushr 8 and 0xff
                val b = color and 0xff
                // Broad YCbCr-like skin gate; conservative thresholds avoid most backgrounds.
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
                val likelySkin = r > 45 && g > 25 && b > 15 && r >= g &&
                    cr in 132f..180f && cb in 75f..135f && (r - b) > 8
                if (!likelySkin) continue
                // Nudge excess red/yellow chroma toward neutral by at most ~2 levels.
                val redExcess = (r - g - 18).coerceAtLeast(0)
                val yellowExcess = (g - b - 24).coerceAtLeast(0)
                val correction = (redExcess * 0.025f + yellowExcess * 0.018f).coerceIn(0f, 2f)
                if (correction > 0.15f) {
                    val nr = (r - correction * 0.25f).toInt().coerceIn(0, 255)
                    val ng = (g + correction * 0.10f).toInt().coerceIn(0, 255)
                    val nb = (b + correction * 0.15f).toInt().coerceIn(0, 255)
                    pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                    changed.set(true)
                }
            }
            } }.forEach { it.join() }
            if (!changed.get()) return null
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}
