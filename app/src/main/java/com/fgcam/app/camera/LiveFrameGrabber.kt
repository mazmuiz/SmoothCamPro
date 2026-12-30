package com.fgcam.app.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import timber.log.Timber
import java.util.ArrayDeque

/**
 * Low-resolution rolling frame buffer for Live capture.
 * Keeps a short pre-shutter window, then appends post-shutter frames.
 * Frames are always closed promptly; retained bitmaps are bounded.
 */
class LiveFrameGrabber {

    private val lock = Any()
    private val preRoll = ArrayDeque<Bitmap>()
    private val captureFrames = mutableListOf<Bitmap>()
    @Volatile private var capturing = false
    private var lastMs = 0L

    fun start() {
        synchronized(lock) {
            captureFrames.forEach { if (!it.isRecycled) it.recycle() }
            captureFrames.clear()
            preRoll.forEach { captureFrames.add(it.copy(Bitmap.Config.ARGB_8888, false)) }
            capturing = true
        }
    }

    fun stop(): List<Bitmap> {
        synchronized(lock) {
            capturing = false
            val copy = captureFrames.toList()
            captureFrames.clear()
            return copy
        }
    }

    /** Mengambil frame tanpa menutup proxy, agar bisa dipakai bersama pelacak objek. */
    fun grab(proxy: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastMs >= FRAME_INTERVAL_MS) {
                lastMs = now
                addFrame(proxy)
            }
        } catch (e: Throwable) {
            Timber.w(e, "Frame LIVE dilewati")
        }
    }

    val analyzer = ImageAnalysis.Analyzer { proxy: ImageProxy -> grab(proxy); proxy.close() }

    private fun addFrame(proxy: ImageProxy) {
        val raw = proxy.toBitmap()
        val matrix = Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        val targetH = (rotated.height * TARGET_WIDTH / rotated.width).coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, TARGET_WIDTH, targetH, true)
        if (scaled !== rotated) rotated.recycle()

        synchronized(lock) {
            preRoll.addLast(scaled.copy(Bitmap.Config.ARGB_8888, false))
            while (preRoll.size > PRE_ROLL_FRAMES) {
                preRoll.removeFirst().recycle()
            }
            if (capturing && captureFrames.size < MAX_FRAMES) {
                captureFrames.add(scaled)
            } else {
                scaled.recycle()
            }
        }
    }

    fun release() {
        synchronized(lock) {
            capturing = false
            preRoll.forEach { if (!it.isRecycled) it.recycle() }
            preRoll.clear()
            captureFrames.forEach { if (!it.isRecycled) it.recycle() }
            captureFrames.clear()
        }
    }

    companion object {
        const val FRAME_INTERVAL_MS = 100L
        const val PRE_ROLL_FRAMES = 10
        const val MAX_FRAMES = 50
        const val TARGET_WIDTH = 300
    }
}
