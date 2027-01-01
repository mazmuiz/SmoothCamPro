package net.adnan120hz.camera26

import android.content.Context
import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max

/**
 * Lightweight post-AI detail finishing for mid-range devices.
 * Conventional edge-aware luminance sharpening, not neural deblurring.
 * Processes one row at a time and never modifies the source bitmap.
 */
object NexaSmartFinish {
    private const val PREFS = "nexa_smart_finish"
    private const val MAX_PIXELS = 12_000_000L
    private const val AMOUNT = 0.18f
    private const val THRESHOLD = 3.0f

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("enabled", true)

    fun setEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("enabled", value).apply()
    }

    fun apply(context: Context, source: Bitmap): Bitmap {
        if (!enabled(context) || source.width < 3 || source.height < 3 ||
            source.width.toLong() * source.height > MAX_PIXELS) return source

        return try {
            val w = source.width
            val h = source.height
            val prev = IntArray(w)
            val curr = IntArray(w)
            val next = IntArray(w)
            val row = IntArray(w)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

            for (y in 0 until h) {
                source.getPixels(prev, 0, w, 0, (y - 1).coerceAtLeast(0), w, 1)
                source.getPixels(curr, 0, w, 0, y, w, 1)
                source.getPixels(next, 0, w, 0, (y + 1).coerceAtMost(h - 1), w, 1)
                for (x in 0 until w) {
                    val p = curr[x]
                    if (x == 0 || x == w - 1 || y == 0 || y == h - 1) {
                        row[x] = p
                        continue
                    }
                    val center = luminance(p)
                    var sum = 0f
                    for (dy in -1..1) {
                        val pixels = when (dy) {
                            -1 -> prev
                            0 -> curr
                            else -> next
                        }
                        for (dx in -1..1) if (dx != 0 || dy != 0) {
                            sum += luminance(pixels[x + dx])
                        }
                    }
                    val detail = center - sum / 8f
                    if (abs(detail) < THRESHOLD) {
                        row[x] = p
                    } else {
                        val adjustment = (detail * AMOUNT).coerceIn(-10f, 10f)
                        val scale = ((center + adjustment) / max(center, 1f)).coerceIn(0.94f, 1.06f)
                        val r = ((p ushr 16 and 255) * scale).toInt().coerceIn(0, 255)
                        val g = ((p ushr 8 and 255) * scale).toInt().coerceIn(0, 255)
                        val b = ((p and 255) * scale).toInt().coerceIn(0, 255)
                        row[x] = (p and -0x1000000) or (r shl 16) or (g shl 8) or b
                    }
                }
                out.setPixels(row, 0, w, 0, y, w, 1)
            }
            out
        } catch (_: OutOfMemoryError) {
            source
        } catch (_: Throwable) {
            source
        }
    }

    private fun luminance(pixel: Int): Float =
        ((pixel ushr 16 and 255) * 0.2126f +
            (pixel ushr 8 and 255) * 0.7152f +
            (pixel and 255) * 0.0722f)
}
