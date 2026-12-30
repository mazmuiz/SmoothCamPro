package com.fgcam.app.processing

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * AI Super Resolution 2x (ABPN x2, quantized UINT8).
 * - Membaca parameter quantization dari model saat runtime.
 * - Diproses per tile sesuai ukuran input model.
 * - Output dibatasi 24 MP; di atas itu tidak diproses.
 * - Gagal atau tidak cocok -> null, pemanggil memakai foto asli.
 */
class SuperResolution(private val context: Context) {

    private var interpreter: Interpreter? = null
    private var tileH = 64
    private var tileW = 64
    private var scale = 2
    private var inScale = 1f / 255f
    private var inZero = 0
    private var outScale = 1f / 255f
    private var outZero = 0
    private var outIsUint8 = true

    @Synchronized
    private fun ensureLoaded(): Interpreter? {
        interpreter?.let { return it }
        val it = TfliteModelLoader.load(context, MODEL_PATH, threads = 2) ?: return null
        val inT = it.getInputTensor(0)
        val outT = it.getOutputTensor(0)
        val inShape = inT.shape()
        val outShape = outT.shape()
        if (inShape.size != 4 || inShape[3] != 3 || outShape.size != 4 || outShape[3] != 3 ||
            inShape[1] == 0 || outShape[1] % inShape[1] != 0) {
            Timber.w("Bentuk tensor SR tidak dikenal: in=%s out=%s", inShape.joinToString(), outShape.joinToString())
            it.close()
            return null
        }
        tileH = inShape[1]; tileW = inShape[2]
        scale = outShape[1] / inShape[1]
        if (inT.dataType() != DataType.UINT8) {
            Timber.w("Input SR bukan UINT8: %s", inT.dataType())
            it.close(); return null
        }
        inT.quantizationParams().let { inScale = it.scale; inZero = it.zeroPoint }
        outIsUint8 = outT.dataType() == DataType.UINT8
        outT.quantizationParams().let { outScale = it.scale; outZero = it.zeroPoint }
        interpreter = it
        return it
    }

    /** Mengembalikan bitmap 2x hasil SR, atau null jika dilewati/gagal. Bitmap input tidak diubah. */
    fun apply(input: Bitmap): Bitmap? {
        val w = input.width
        val h = input.height
        if (w.toLong() * h * scale * scale > MAX_OUTPUT_PIXELS) {
            Timber.i("Super resolution dilewati: output melebihi 24 MP")
            return null
        }
        val interp = ensureLoaded() ?: return null
        return try {
            val ow = w * scale
            val oh = h * scale
            val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            val dst = IntArray(ow * oh)
            val inPx = IntArray(w * h)
            input.getPixels(inPx, 0, w, 0, 0, w, h)
            val tilePx = IntArray(tileW * tileH)
            val outPx = IntArray(tileW * scale * tileH * scale)
            val pad = 8
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val cw = minOf(tileW - 2 * pad, w - x)
                    val ch = minOf(tileH - 2 * pad, h - y)
                    for (ty in 0 until tileH) {
                        val sy = (y + ty - pad).coerceIn(0, h - 1)
                        for (tx in 0 until tileW) {
                            tilePx[ty * tileW + tx] = inPx[sy * w + (x + tx - pad).coerceIn(0, w - 1)]
                        }
                    }
                    val inBuf = toInputBuffer(tilePx)
                    val outW = tileW * scale
                    val outH = tileH * scale
                    val outBuf = ByteBuffer.allocateDirect(outW * outH * 3).order(ByteOrder.nativeOrder())
                    interp.run(inBuf, outBuf)
                    outBuf.rewind()
                    fromOutputBuffer(outBuf, outPx)
                    // Tulis area valid tile ke posisi hasil (koordinat diskalakan).
                    val vw = cw * scale; val vh = ch * scale
                    for (ty in 0 until vh) {
                        for (tx in 0 until vw) {
                            dst[(y * scale + ty) * ow + (x * scale + tx)] = outPx[(ty + pad * scale) * outW + tx + pad * scale]
                        }
                    }
                    x += tileW - 2 * pad
                }
                y += tileH - 2 * pad
            }
            out.setPixels(dst, 0, ow, 0, 0, ow, oh)
            out
        } catch (e: Throwable) {
            Timber.e(e, "Super resolution gagal, memakai foto asli")
            null
        }
    }

    private fun toInputBuffer(px: IntArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(tileW * tileH * 3).order(ByteOrder.nativeOrder())
        for (p in px) {
            for (shift in intArrayOf(16, 8, 0)) {
                val v = ((p shr shift) and 0xFF) / 255f
                val q = Math.round(v / inScale) + inZero
                buf.put(q.coerceIn(0, 255).toByte())
            }
        }
        buf.rewind()
        return buf
    }

    private fun fromOutputBuffer(buf: ByteBuffer, px: IntArray) {
        val n = px.size
        for (i in 0 until n) {
            val rgb = IntArray(3)
            for (c in 0 until 3) {
                val q = buf.get().toInt() and 0xFF
                val real = (q - outZero) * outScale
                rgb[c] = (real * 255f + 0.5f).toInt().coerceIn(0, 255)
            }
            px[i] = (0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
        }
    }

    @Synchronized
    fun release() { interpreter?.close(); interpreter = null }

    companion object {
        const val MODEL_PATH = "models/sr_abpn_x2_quant.tflite"
        const val MAX_OUTPUT_PIXELS = 24_000_000L
    }
}
