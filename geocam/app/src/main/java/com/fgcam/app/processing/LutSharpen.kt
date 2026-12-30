package com.fgcam.app.processing

import android.graphics.Bitmap

/** Unsharp mask ringan untuk hasil LUT. Diproses per baris agar hemat memori. */
object LutSharpen {
    fun apply(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        if (amount <= 0.01f || w < 3 || h < 3) return source
        val k = (amount.coerceAtMost(1f) * 160f).toInt()
        val out = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        var up = IntArray(w)
        var mid = IntArray(w)
        var down = IntArray(w)
        val result = IntArray(w)
        source.getPixels(up, 0, w, 0, 0, w, 1)
        source.getPixels(mid, 0, w, 0, 1, w, 1)
        for (y in 1 until h - 1) {
            source.getPixels(down, 0, w, 0, y + 1, w, 1)
            mid.copyInto(result)
            for (x in 1 until w - 1) {
                val c = mid[x]
                var pixel = c and -0x1000000
                for (shift in intArrayOf(16, 8, 0)) {
                    val v = (c shr shift) and 255
                    val around = (((up[x] shr shift) and 255) + ((down[x] shr shift) and 255) +
                        ((mid[x - 1] shr shift) and 255) + ((mid[x + 1] shr shift) and 255)) / 4
                    val sharp = (v + (v - around) * k / 100).coerceIn(0, 255)
                    pixel = pixel or (sharp shl shift)
                }
                result[x] = pixel
            }
            out.setPixels(result, 0, w, 0, y, w, 1)
            val old = up
            up = mid
            mid = down
            down = old
        }
        return out
    }
}
