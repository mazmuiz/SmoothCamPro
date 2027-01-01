package net.adnan120hz.camera26

import android.graphics.Bitmap
import kotlin.math.abs

/** Exposure fusion: tiap piksel diambil paling banyak dari foto yang pencahayaannya pas. */
object Hdr {
    fun limit(b: Bitmap): Bitmap {
        val f = 3264f / maxOf(b.width, b.height)
        return if (f >= 1f) b
        else Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
    }

    fun fuse(shots: List<Bitmap>): Bitmap {
        val w = shots[0].width
        val h = shots[0].height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rows = shots.map { IntArray(w) }
        val res = IntArray(w)
        for (y in 0 until h) {
            shots.forEachIndexed { i, b -> b.getPixels(rows[i], 0, w, 0, y, w, 1) }
            for (x in 0 until w) {
                var r = 0f; var g = 0f; var b = 0f; var sum = 0f
                for (row in rows) {
                    val p = row[x]
                    val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255
                    val luma = (pr * 77 + pg * 150 + pb * 29) shr 8
                    val t = 1f - abs(luma - 128) / 128f
                    val wt = t * t + 0.02f
                    r += pr * wt; g += pg * wt; b += pb * wt; sum += wt
                }
                res[x] = -0x1000000 or ((r / sum).toInt() shl 16) or ((g / sum).toInt() shl 8) or (b / sum).toInt()
            }
            out.setPixels(res, 0, w, 0, y, w, 1)
        }
        return out
    }
}
