package com.fgcam.app.camera

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

/**
 * AI object tracking for autofocus.
 * Uses ML Kit's on-device streaming detector (with tracking IDs), rather than
 * selecting the sharpest/highest-gradient cell. Coordinates emitted are normalized
 * to the camera preview's 0..1 space.
 *
 * ImageProxy remains open until ML Kit finishes processing it.
 */
class SubjectTracker(
    private val onTarget: (Float, Float) -> Unit,
    private val onObjectLabel: (String?) -> Unit = {}
) : ImageAnalysis.Analyzer, AutoCloseable {

    private val options = ObjectDetectorOptions.Builder()
        .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
        .enableMultipleObjects()
        .enableClassification()
        .build()
    private val detector = ObjectDetection.getClient(options)
    private val processing = AtomicBoolean(false)

    @Volatile private var closed = false
    private var lastEmitMs = 0L
    private var lastTargetX = -1f
    private var lastTargetY = -1f
    private var trackedObjectId: Int? = null
    private var lastSeenMs = 0L

    override fun analyze(proxy: ImageProxy) {
        if (closed || !processing.compareAndSet(false, true)) {
            proxy.close()
            return
        }

        val mediaImage = proxy.image
        if (mediaImage == null) {
            processing.set(false)
            proxy.close()
            return
        }

        try {
            val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
            detector.process(input)
                .addOnSuccessListener { objects -> handleDetections(objects, proxy) }
                .addOnFailureListener { error -> Timber.w(error, "AI Subject Tracking gagal memproses frame") }
                .addOnCompleteListener {
                    proxy.close()
                    processing.set(false)
                }
        } catch (error: Throwable) {
            Timber.w(error, "AI Subject Tracking dilewati")
            proxy.close()
            processing.set(false)
        }
    }

    private fun handleDetections(objects: List<DetectedObject>, proxy: ImageProxy) {
        if (closed || objects.isEmpty()) {
            onObjectLabel(null)
            return
        }
        val now = SystemClock.elapsedRealtime()

        // Prefer the same ML Kit tracking ID while it remains visible.
        if (trackedObjectId != null && now - lastSeenMs > LOST_TIMEOUT_MS) {
            trackedObjectId = null
            lastTargetX = -1f
            lastTargetY = -1f
        }
        val tracked = trackedObjectId?.let { id -> objects.firstOrNull { it.trackingId == id } }
        val selected = tracked ?: objects.maxByOrNull { candidate -> candidateScore(candidate, proxy.width, proxy.height) }
            ?: return

        selected.trackingId?.let { trackedObjectId = it }
        lastSeenMs = now
        onObjectLabel(selected.labels.firstOrNull()?.text?.takeIf { it.isNotBlank() } ?: "Objek terdeteksi")

        val box = selected.boundingBox
        var nx = (box.centerX().toFloat() / proxy.width).coerceIn(0f, 1f)
        var ny = (box.centerY().toFloat() / proxy.height).coerceIn(0f, 1f)

        // Convert coordinates from the rotated analysis image to upright preview space.
        when (proxy.imageInfo.rotationDegrees) {
            90 -> { val oldX = nx; nx = 1f - ny; ny = oldX }
            180 -> { nx = 1f - nx; ny = 1f - ny }
            270 -> { val oldX = nx; nx = ny; ny = 1f - oldX }
        }

        // Smooth small detector jitter and avoid repeatedly restarting focus metering.
        if (lastTargetX >= 0f) {
            nx = lastTargetX * (1f - SMOOTHING) + nx * SMOOTHING
            ny = lastTargetY * (1f - SMOOTHING) + ny * SMOOTHING
        }
        val moved = lastTargetX < 0f || abs(nx - lastTargetX) + abs(ny - lastTargetY) >= MOVE_THRESHOLD
        if (moved && now - lastEmitMs >= EMIT_INTERVAL_MS) {
            lastTargetX = nx
            lastTargetY = ny
            lastEmitMs = now
            onTarget(nx, ny)
        }
    }

    private fun candidateScore(candidate: DetectedObject, width: Int, height: Int): Float {
        val box = candidate.boundingBox
        val frameArea = max(1L, width.toLong() * height.toLong()).toFloat()
        val area = (box.width().toLong() * box.height().toLong()).coerceAtLeast(0L).toFloat() / frameArea
        val cx = box.exactCenterX() / width - 0.5f
        val cy = box.exactCenterY() / height - 0.5f
        val centerPenalty = (cx * cx + cy * cy) * CENTER_PENALTY
        val confidence = candidate.labels.maxOfOrNull { it.confidence } ?: 0.5f
        return area * AREA_WEIGHT + confidence * CONFIDENCE_WEIGHT - centerPenalty
    }

    /** Clears a lost track so the next visible object can be acquired. */
    fun resetTracking() {
        trackedObjectId = null
        onObjectLabel(null)
        lastTargetX = -1f
        lastTargetY = -1f
        lastSeenMs = 0L
    }

    override fun close() {
        closed = true
        detector.close()
    }

    companion object {
        private const val EMIT_INTERVAL_MS = 220L
        private const val LOST_TIMEOUT_MS = 1_000L
        private const val MOVE_THRESHOLD = 0.035f
        private const val SMOOTHING = 0.38f
        private const val AREA_WEIGHT = 1.0f
        private const val CONFIDENCE_WEIGHT = 0.18f
        private const val CENTER_PENALTY = 0.22f
    }
}
