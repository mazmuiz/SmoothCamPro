package com.fgcam.app.processing

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Motion deblur (NTIRE 2020 Mobile Deblur, small_1_256).
 * Memproses gambar dalam tile sesuai ukuran input model. Jika model gagal
 * atau tidak cocok, mengembalikan null sehingga foto asli dipakai (fallback).
 */
class MotionDeblur(private val context: Context) {

    private var interpreter: Interpreter? = null
    private var tileH = 256
    private var tileW = 256
    private var inputIsFloat = true
    private var outputIsFloat = true

    @Synchronized
    private fun ensureLoaded(): Interpreter? {
        interpreter?.let { return it }
        val it = TfliteModelLoader.load(context, MODEL_PATH, threads = 2) ?: return null
        val inT = it.getInputTensor(0)
        val shape = inT.shape()
        if (shape.size != 4 || shape[3] != 3) {
            Timber.w("Bentuk input deblur tidak dikenal: %s", shape.joinToString())
            it.close()
            return null
        }
        tileH = shape[1]; tileW = shape[2]
        inputIsFloat = inT.dataType() == DataType.FLOAT32
        outputIsFloat = it.getOutputTensor(0).dataType() == DataType.FLOAT32
        interpreter = it
        return it
    }

    /** Mengembalikan bitmap baru hasil deblur, atau null jika gagal. Bitmap input tidak diubah. */
    fun apply(input: Bitmap): Bitmap? {
        val interp = ensureLoaded() ?: return null
        return try {
            val w = input.width
            val h = input.height
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val dst = IntArray(w * h)
            val inPx = IntArray(w * h)
            input.getPixels(inPx, 0, w, 0, 0, w, h)
            val tilePx = IntArray(tileW * tileH)
            val pad = 8
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val cw = minOf(tileW - 2 * pad, w - x)
                    val ch = minOf(tileH - 2 * pad, h - y)
                    // Salin tile ke buffer input; area di luar gambar diisi tepi terdekat (clamp).
                    for (ty in 0 until tileH) {
                        val sy = (y + ty - pad).coerceIn(0, h - 1)
                        for (tx in 0 until tileW) {
                            val sx = (x + tx - pad).coerceIn(0, w - 1)
                            tilePx[ty * tileW + tx] = inPx[sy * w + sx]
                        }
                    }
                    val inBuf = toInputBuffer(tilePx)
                    val outBuf = if (outputIsFloat) ByteBuffer.allocateDirect(tileH * tileW * 3 * 4).order(ByteOrder.nativeOrder())
                                 else ByteBuffer.allocateDirect(tileH * tileW * 3).order(ByteOrder.nativeOrder())
                    interp.run(inBuf, outBuf)
                    outBuf.rewind()
                    val outTile = fromOutputBuffer(outBuf)
                    // Tulis hanya area valid tile ke posisi asalnya.
                    for (ty in 0 until ch) {
                        for (tx in 0 until cw) {
                            dst[(y + ty) * w + (x + tx)] = outTile[(ty + pad) * tileW + tx + pad]
                        }
                    }
                    x += tileW - 2 * pad
                }
                y += tileH - 2 * pad
            }
            out.setPixels(dst, 0, w, 0, 0, w, h)
            out
        } catch (e: Throwable) {
            Timber.e(e, "Motion deblur gagal, memakai foto asli")
            null
        }
    }

    private fun toInputBuffer(px: IntArray): ByteBuffer {
        val buf = if (inputIsFloat) ByteBuffer.allocateDirect(tileW * tileH * 3 * 4)
                  else ByteBuffer.allocateDirect(tileW * tileH * 3)
        buf.order(ByteOrder.nativeOrder())
        for (p in px) {
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            if (inputIsFloat) { buf.putFloat(r / 255f); buf.putFloat(g / 255f); buf.putFloat(b / 255f) }
            else { buf.put(r.toByte()); buf.put(g.toByte()); buf.put(b.toByte()) }
        }
        buf.rewind()
        return buf
    }

    private fun fromOutputBuffer(buf: ByteBuffer): IntArray {
        val n = tileW * tileH
        val px = IntArray(n)
        for (i in 0 until n) {
            val r: Int; val g: Int; val b: Int
            if (outputIsFloat) {
                val fr = buf.float.coerceIn(0f, 1f)
                val fg = buf.float.coerceIn(0f, 1f)
                val fb = buf.float.coerceIn(0f, 1f)
                r = (fr * 255f + 0.5f).toInt(); g = (fg * 255f + 0.5f).toInt(); b = (fb * 255f + 0.5f).toInt()
            } else {
                r = buf.get().toInt() and 0xFF
                g = buf.get().toInt() and 0xFF
                b = buf.get().toInt() and 0xFF
            }
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return px
    }

    @Synchronized
    fun release() { interpreter?.close(); interpreter = null }

    companion object {
        const val MODEL_PATH = "models/motion_deblur_small_256.tflite"
    }
}
