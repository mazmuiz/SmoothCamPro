package net.adnan120hz.camera26

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File

/** Rekaman bergulir untuk foto Live: merekam terus, dipotong di sekitar waktu jepret. */
class LivePhotoCaptureManager(private val context: Context) {

    private class Segment(val file: File, val createdMs: Long) {
        var startMs = 0L
        var recording: Recording? = null
        val done = CompletableDeferred<Boolean>()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loop: Job? = null
    private var current: Segment? = null
    private var capturing = false

    fun start(videoCapture: VideoCapture<Recorder>, audio: () -> Boolean) {
        stop()
        loop = scope.launch {
            while (isActive) {
                val segment = current
                val old = segment != null &&
                    SystemClock.elapsedRealtime() - segment.createdMs > MAX_SEGMENT_MS
                if (!capturing && (segment == null || segment.done.isCompleted || old)) {
                    discard(segment)
                    current = record(videoCapture, audio())
                }
                delay(1000)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun record(videoCapture: VideoCapture<Recorder>, audio: Boolean): Segment? = runCatching {
        val file = File(context.cacheDir, "live_seg_${System.nanoTime()}.mp4")
        val segment = Segment(file, SystemClock.elapsedRealtime())
        var pending = videoCapture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (audio && permitted) pending = pending.withAudioEnabled()
        segment.recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Start) segment.startMs = SystemClock.elapsedRealtime()
            if (event is VideoRecordEvent.Finalize) segment.done.complete(!event.hasError())
        }
        segment
    }.getOrNull()

    /** Posisi waktu jepret di dalam video (ms), atau null bila belum merekam. */
    fun beginCapture(): Long? {
        val segment = current ?: return null
        if (segment.startMs == 0L || segment.done.isCompleted) return null
        capturing = true
        return SystemClock.elapsedRealtime() - segment.startMs
    }

    /** Menghentikan rekaman dan menunggu file selesai ditutup. Pemanggil menghapus filenya. */
    suspend fun finishCapture(): File? {
        val segment = current ?: return null
        current = null
        segment.recording?.stop()
        val ok = withTimeoutOrNull(5000) { segment.done.await() } == true
        capturing = false
        return if (ok && segment.file.length() > 0) segment.file else null.also { segment.file.delete() }
    }

    fun cancelCapture() {
        capturing = false
    }

    fun stop() {
        loop?.cancel()
        loop = null
        capturing = false
        discard(current)
        current = null
    }

    private fun discard(segment: Segment?) {
        segment ?: return
        segment.recording?.stop()
        segment.done.invokeOnCompletion { segment.file.delete() }
    }

    private companion object {
        const val MAX_SEGMENT_MS = 30_000L
    }
}
