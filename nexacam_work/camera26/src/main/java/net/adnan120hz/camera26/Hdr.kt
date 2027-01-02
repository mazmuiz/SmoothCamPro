package net.adnan120hz.camera26

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max

/** Memory-bounded HDR fusion for the three exposure-bracketed JPEG frames. */
object Hdr {
    /** Keep fusion below 3264 px on the long edge for mid-range RAM budgets. */
    fun limit(b: Bitmap): Bitmap {
        val f = 3264f / max(b.width, b.height)
        return if (f >= 1f) b
        else Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1),
            (b.height * f).toInt().coerceAtLeast(1), true)
    }

    /**
     * Exposure-aware fusion. Frames are exposure-bracketed, not motion-aligned;
     * moving subjects can therefore still show ghosting in the fused result.
     */
    fun fuse(shots: List<Bitmap>): Bitmap {
        require(shots.size >= 2) { "HDR requires at least two frames" }
        val reference = shots[shots.size / 2]
        val w = reference.width
        val h = reference.height
        require(shots.all { it.width == w && it.height == h }) { "HDR frame dimensions differ" }

        // Bobot per tingkat kecerahan dihitung sekali, bukan per piksel.
        val weightOf = FloatArray(256) { l ->
            val t = 1f - abs(l - 128f) / 128f
            0.08f + t * t
        }
        val out = IntArray(w * h)
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val workers = (0 until cores).map { t ->
            Thread {
                val rows = shots.map { IntArray(w) }
                var y = t
                while (y < h) {
                    shots.forEachIndexed { i, bitmap -> bitmap.getPixels(rows[i], 0, w, 0, y, w, 1) }
                    val base = y * w
                    for (x in 0 until w) {
                        var r = 0f; var g = 0f; var b = 0f; var sum = 0f
                        for (i in rows.indices) {
                            val p = rows[i][x]
                            val l = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8
                            val wgt = weightOf[l]
                            r += (p shr 16 and 255) * wgt
                            g += (p shr 8 and 255) * wgt
                            b += (p and 255) * wgt
                            sum += wgt
                        }
                        val rr = (r / sum).toInt().coerceIn(0, 255)
                        val gg = (g / sum).toInt().coerceIn(0, 255)
                        val bb = (b / sum).toInt().coerceIn(0, 255)
                        out[base + x] = -0x1000000 or (rr shl 16) or (gg shl 8) or bb
                    }
                    y += cores
                }
            }.apply { start() }
        }
        workers.forEach { it.join() }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }
}
