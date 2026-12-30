package com.fgcam.app.processing

import android.content.Context
import android.graphics.Bitmap
import android.os.Trace
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.domain.model.Lut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import timber.log.Timber

/** High-quality .cube LUT renderer. Capture/export uses the original bitmap resolution. */
class LutApplier(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val bitmapPool: BitmapPool
) {
    suspend fun apply(
        source: Bitmap,
        lut: Lut,
        intensity: Float,
        @Suppress("UNUSED_PARAMETER") deviceTier: DeviceTier
    ): Bitmap = withContext(Dispatchers.Default) {
        Trace.beginSection("LutApplier.apply")
        try {
            val strength = intensity.coerceIn(0f, 1f)
            val size = lut.cubeSize
            val data = lut.data
            if (strength <= 0.001f || size !in 2..65 || data.size < size * size * size * 3) {
                timber.log.Timber.w("LUT dilewati: intensitas=%.3f ukuran=%d data=%d", strength, size, data.size)
                return@withContext source
            }

            val width = source.width
            val height = source.height
            val output = bitmapPool.acquire(width, height, Bitmap.Config.ARGB_8888)
            val maxIndex = (size - 1).toFloat()
            val rowsPerBand = 64
            val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
            val input = IntArray(width * rowsPerBand)

            try {
                for (top in 0 until height step rowsPerBand) {
                    val rows = minOf(rowsPerBand, height - top)
                    source.getPixels(input, 0, width, 0, top, width, rows)
                    coroutineScope {
                        val stripe = (rows + workers - 1) / workers
                        (0 until workers).map { worker ->
                            async(Dispatchers.Default) {
                                val y0 = worker * stripe
                                val y1 = minOf(rows, y0 + stripe)
                                for (y in y0 until y1) {
                                    val offset = y * width
                                    for (x in 0 until width) {
                                        val pixel = input[offset + x]
                                        val alpha = pixel ushr 24
                                        val red = ((pixel ushr 16) and 255) / 255f
                                        val green = ((pixel ushr 8) and 255) / 255f
                                        val blue = (pixel and 255) / 255f

                                        val rx = red * maxIndex
                                        val gx = green * maxIndex
                                        val bx = blue * maxIndex
                                        val r0 = rx.toInt().coerceIn(0, size - 2)
                                        val g0 = gx.toInt().coerceIn(0, size - 2)
                                        val b0 = bx.toInt().coerceIn(0, size - 2)
                                        val fr = rx - r0
                                        val fg = gx - g0
                                        val fb = bx - b0

                                        // .cube order is red-fastest, then green, then blue.
                                        val i000 = ((b0 * size + g0) * size + r0) * 3
                                        val i100 = i000 + 3
                                        val i010 = i000 + size * 3
                                        val i110 = i010 + 3
                                        val i001 = i000 + size * size * 3
                                        val i101 = i001 + 3
                                        val i011 = i001 + size * 3
                                        val i111 = i011 + 3

                                        val outR = trilinear(data, i000, i100, i010, i110, i001, i101, i011, i111, 0, fr, fg, fb)
                                        val outG = trilinear(data, i000, i100, i010, i110, i001, i101, i011, i111, 1, fr, fg, fb)
                                        val outB = trilinear(data, i000, i100, i010, i110, i001, i101, i011, i111, 2, fr, fg, fb)

                                        val rr = ((red * (1f - strength) + outR * strength) * 255f).toInt().coerceIn(0, 255)
                                        val gg = ((green * (1f - strength) + outG * strength) * 255f).toInt().coerceIn(0, 255)
                                        val bb = ((blue * (1f - strength) + outB * strength) * 255f).toInt().coerceIn(0, 255)
                                        input[offset + x] = (alpha shl 24) or (rr shl 16) or (gg shl 8) or bb
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    output.setPixels(input, 0, width, 0, top, width, rows)
                }
                Timber.d("LUT '%s' rendered at %dx%d, cube=%d, strength=%.2f", lut.name, width, height, size, strength)
                output
            } catch (error: Throwable) {
                bitmapPool.release(output)
                throw error
            }
        } finally {
            Trace.endSection()
        }
    }

    private fun trilinear(
        lut: FloatArray,
        i000: Int, i100: Int, i010: Int, i110: Int,
        i001: Int, i101: Int, i011: Int, i111: Int,
        channel: Int, fr: Float, fg: Float, fb: Float
    ): Float {
        val c00 = lut[i000 + channel] * (1f - fr) + lut[i100 + channel] * fr
        val c10 = lut[i010 + channel] * (1f - fr) + lut[i110 + channel] * fr
        val c01 = lut[i001 + channel] * (1f - fr) + lut[i101 + channel] * fr
        val c11 = lut[i011 + channel] * (1f - fr) + lut[i111 + channel] * fr
        val c0 = c00 * (1f - fg) + c10 * fg
        val c1 = c01 * (1f - fg) + c11 * fg
        return (c0 * (1f - fb) + c1 * fb).coerceIn(0f, 1f)
    }
}
