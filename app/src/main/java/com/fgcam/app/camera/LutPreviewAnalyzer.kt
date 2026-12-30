package com.fgcam.app.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.processing.LutApplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import timber.log.Timber

/**
 * Preview LUT ringan untuk perangkat kelas menengah/bawah.
 * Frame diambil pada resolusi analisis yang sudah rendah, dikonversi langsung
 * dari YUV ke RGB (tanpa JPEG encode/decode), lalu LUT diproses di worker.
 */
class LutPreviewAnalyzer(private val applier: LutApplier) {
    private val _frame = kotlinx.coroutines.flow.MutableStateFlow<Bitmap?>(null)
    val frame: kotlinx.coroutines.flow.StateFlow<Bitmap?> = _frame

    @Volatile var lut: Lut? = null
    @Volatile var mirror: Boolean = false
    @Volatile var intensity: Float = 0.8f
    @Volatile var sharpness: Float = 0.3f
    // Live LUT adalah monitor, bukan output rekaman. Batasi refresh agar
    // pemrosesan CPU dan update bitmap tidak mengganggu frame kamera/UI.
    private var lastSubmittedAtMs = 0L
    private val previewIntervalMs = 125L // target maksimum 8 fps; dibatasi satu frame aktif
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val processing = AtomicBoolean(false)

    fun process(image: ImageProxy) {
        val currentLut = lut
        if (currentLut == null) {
            if (_frame.value != null) _frame.value = null
            return
        }

        // Jangan antrekan frame. Sampling berbasis waktu lebih stabil daripada
        // menghitung setiap N frame karena FPS kamera bisa berubah-ubah.
        // Preview LUT hanya monitor warna; foto tersimpan tetap memakai pipeline
        // kualitas penuh. Maksimum 4 update/detik menjaga CameraX dan Compose lancar.
        val now = SystemClock.elapsedRealtime()
        if (now - lastSubmittedAtMs < previewIntervalMs) return
        if (!processing.compareAndSet(false, true)) return
        lastSubmittedAtMs = now

        var input: Bitmap? = null
        try {
            input = yuvToBitmapQuarter(image)
            if (input == null) {
                processing.set(false)
                return
            }
            val rotation = image.imageInfo.rotationDegrees
            val source: Bitmap = input ?: run {
                processing.set(false)
                return
            }
            input = null // ownership dipindahkan ke coroutine
            scope.launch {
                var upright: Bitmap? = null
                try {
                    upright = if (rotation == 0 && !mirror) source else {
                        val matrix = Matrix().apply {
                            postRotate(rotation.toFloat())
                            if (mirror) postScale(-1f, 1f)
                        }
                        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                    }
                    if (upright !== source && !source.isRecycled) source.recycle()

                    val graded = applier.apply(
                        upright,
                        currentLut,
                        intensity.coerceIn(0f, 1f),
                        DeviceTier.LOW_RAM
                    )
                    val published = if (graded === upright) {
                        graded.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        graded
                    }
                    if (upright !== published && !upright.isRecycled) upright.recycle()
                    upright = null
                    _frame.value = com.fgcam.app.processing.LutSharpen.apply(published, sharpness)
                } catch (e: Throwable) {
                    Timber.e(e, "LUT preview gagal")
                } finally {
                    if (upright != null && !upright.isRecycled) upright.recycle()
                    if (!source.isRecycled) source.recycle()
                    processing.set(false)
                }
            }
        } catch (e: Throwable) {
            Timber.e(e, "LUT preview gagal")
            processing.set(false)
        } finally {
            if (input != null && !input.isRecycled) input.recycle()
        }
    }

    /** Hentikan worker saat kamera dilepas. */
    fun release() {
        scope.cancel()
        _frame.value = null
    }

    /**
     * Downsamples to at most ~320x240 for the live monitor. The captured photo
     * always uses the original full-resolution image in ImageProcessor.
     */
    private fun yuvToBitmapQuarter(image: ImageProxy): Bitmap? {
        val sampleStep = maxOf(
            1,
            kotlin.math.ceil(image.width / 640.0).toInt(),
            kotlin.math.ceil(image.height / 480.0).toInt()
        )
        val width = image.width / sampleStep
        val height = image.height / sampleStep
        if (width < 2 || height < 2 || image.planes.size < 3) return null

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer.duplicate()
        val uBuffer = uPlane.buffer.duplicate()
        val vBuffer = vPlane.buffer.duplicate()
        val pixels = IntArray(width * height)

        var out = 0
        for (row in 0 until height) {
            val sourceY = row * sampleStep
            val yBase = sourceY * yPlane.rowStride
            val chromaBaseU = (sourceY / 2) * uPlane.rowStride
            val chromaBaseV = (sourceY / 2) * vPlane.rowStride
            for (col in 0 until width) {
                val sourceX = col * sampleStep
                val yy = (yBuffer.get(yBase + sourceX * yPlane.pixelStride).toInt() and 0xff) - 16
                val uu = (uBuffer.get(chromaBaseU + (sourceX / 2) * uPlane.pixelStride).toInt() and 0xff) - 128
                val vv = (vBuffer.get(chromaBaseV + (sourceX / 2) * vPlane.pixelStride).toInt() and 0xff) - 128

                val c = yy.coerceAtLeast(0)
                val r = ((298 * c + 409 * vv + 128) shr 8).coerceIn(0, 255)
                val g = ((298 * c - 100 * uu - 208 * vv + 128) shr 8).coerceIn(0, 255)
                val b = ((298 * c + 516 * uu + 128) shr 8).coerceIn(0, 255)
                pixels[out++] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
