package com.fgcam.app.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.fgcam.app.processing.OpenCvEnhancer
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-frame untuk foto malam: menyelaraskan beberapa frame dengan phase correlation (OpenCV)
 * lalu merata-ratakan. Rata-rata beberapa frame menurunkan noise tanpa menambah ghosting
 * pada objek yang diam. Jika OpenCV tidak siap atau gerakan terlalu besar, mengembalikan null.
 */
object BurstAligner {
    private const val DOWN = 8
    private const val MAX_SHIFT_FRACTION = 0.05f

    /** Pergeseran tiap frame terhadap frame pertama, dalam piksel resolusi penuh. */
    fun shifts(paths: List<String>): List<Pair<Int, Int>>? {
        if (paths.isEmpty() || !OpenCvEnhancer.init()) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = DOWN }
        val grays = ArrayList<Mat>(paths.size)
        try {
            for (p in paths) {
                val b = BitmapFactory.decodeFile(p, opts) ?: return null
                grays.add(toGray(b))
                b.recycle()
            }
            val ref = grays[0]
            val maxDx = ref.cols() * DOWN * MAX_SHIFT_FRACTION
            val maxDy = ref.rows() * DOWN * MAX_SHIFT_FRACTION
            val result = ArrayList<Pair<Int, Int>>(grays.size)
            result.add(0 to 0)
            for (i in 1 until grays.size) {
                val p = Imgproc.phaseCorrelate(ref, grays[i], Mat())
                val dx = p.x.roundToInt() * DOWN
                val dy = p.y.roundToInt() * DOWN
                // Gerakan terlalu besar: penggabungan tidak aman
                if (abs(dx) > maxDx || abs(dy) > maxDy) return null
                result.add(dx to dy)
            }
            return result
        } finally {
            grays.forEach { it.release() }
        }
    }

    /** Merata-ratakan frame yang sudah diselaraskan. load(i) memuat frame ke-i resolusi penuh. */
    fun average(count: Int, shifts: List<Pair<Int, Int>>, load: (Int) -> Bitmap?): Bitmap? {
        val first = load(0) ?: return null
        val w = first.width
        val h = first.height
        val acc = IntArray(w * h)
        first.getPixels(acc, 0, w, 0, 0, w, h)
        first.recycle()
        val px = IntArray(w * h)
        for (k in 1 until count) {
            val b = load(k) ?: continue
            if (b.width != w || b.height != h) { b.recycle(); continue }
            b.getPixels(px, 0, w, 0, 0, w, h)
            b.recycle()
            val (dx, dy) = shifts[k]
            val n = k + 1
            for (y in 0 until h) {
                val sy = y + dy
                if (sy < 0 || sy >= h) continue
                for (x in 0 until w) {
                    val sx = x + dx
                    if (sx < 0 || sx >= w) continue
                    val i = y * w + x
                    acc[i] = blend(acc[i], px[sy * w + sx], n)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(acc, 0, w, 0, 0, w, h)
        return out
    }

    /** Rata-rata berjalan: hasil setelah n frame. */
    private fun blend(a: Int, b: Int, n: Int): Int {
        val r = (((a shr 16) and 0xFF) * (n - 1) + ((b shr 16) and 0xFF)) / n
        val g = (((a shr 8) and 0xFF) * (n - 1) + ((b shr 8) and 0xFF)) / n
        val bl = ((a and 0xFF) * (n - 1) + (b and 0xFF)) / n
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun toGray(b: Bitmap): Mat {
        val rgba = Mat()
        Utils.bitmapToMat(b, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val f32 = Mat()
        gray.convertTo(f32, CvType.CV_32F)
        rgba.release()
        gray.release()
        return f32
    }
}
