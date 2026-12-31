package net.adnan120hz.camera26

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Trims MP4 samples to a time window (microseconds), retaining the preceding video sync frame. */
object Mp4Trimmer {
    fun trim(source: File, destination: File, startUs: Long, endUs: Long, onStart: (Long) -> Unit = {}): Boolean {
        require(startUs >= 0 && endUs > startUs) { "Rentang trim tidak valid" }
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(source.absolutePath)
            val trackMap = mutableMapOf<Int, Int>()
            var videoTrack = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    val out = if (muxer == null) {
                        destination.parentFile?.mkdirs()
                        muxer = MediaMuxer(destination.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        muxer!!
                    } else muxer!!
                    val newTrack = out.addTrack(format)
                    trackMap[i] = newTrack
                    if (mime.startsWith("video/")) videoTrack = i
                }
            }
            val out = muxer ?: return false
            if (videoTrack >= 0) extractor.selectTrack(videoTrack)
            trackMap.keys.filter { it != videoTrack }.forEach(extractor::selectTrack)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            android.media.MediaMetadataRetriever().let { meta ->
                try {
                    meta.setDataSource(source.absolutePath)
                    meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                        ?.toIntOrNull()?.let(out::setOrientationHint)
                } finally {
                    meta.release()
                }
            }
            out.start()
            val info = android.media.MediaCodec.BufferInfo()
            val buffer = ByteBuffer.allocate(16 * 1024 * 1024)
            var firstSampleTimeUs = -1L
            while (true) {
                val track = extractor.sampleTrackIndex
                if (track < 0) break
                val time = extractor.sampleTime
                if (time < 0 || time > endUs) break
                if (firstSampleTimeUs < 0) {
                    firstSampleTimeUs = time
                    onStart(time)
                }
                val outputTrack = trackMap[track]
                if (outputTrack != null) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size > 0) {
                        info.set(0, size, (time - firstSampleTimeUs).coerceAtLeast(0L), extractor.sampleFlags)
                        out.writeSampleData(outputTrack, buffer, info)
                    }
                }
                if (!extractor.advance()) break
            }
            true
        } catch (_: Throwable) {
            destination.delete()
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            extractor.release()
        }
    }
}
