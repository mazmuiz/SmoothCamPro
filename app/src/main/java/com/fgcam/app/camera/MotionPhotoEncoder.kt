package com.fgcam.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import timber.log.Timber
import java.io.File
import java.nio.ByteBuffer

/** Encodes the rolling preview frames as H.264 and embeds the MP4 tail in a JPEG Motion Photo. */
internal object MotionPhotoEncoder {
    private const val MIME = "video/avc"
    private const val FPS = 10
    private const val BIT_RATE = 550_000
    private const val I_FRAME_INTERVAL = 1
    private const val TIMEOUT_US = 10_000L

    fun attach(context: Context, photoUri: Uri, frames: List<Bitmap>): Boolean {
        if (frames.size < 3) return false
        val width = (frames.first().width / 2) * 2
        val height = (frames.first().height / 2) * 2
        if (width < 2 || height < 2) return false
        val work = File(context.cacheDir, "motion_${System.nanoTime()}.mp4")
        return try {
            encode(frames, width, height, work)
            val mp4 = work.readBytes()
            if (mp4.isEmpty()) error("Encoder menghasilkan MP4 kosong")
            val jpeg = context.contentResolver.openInputStream(photoUri)?.use { it.readBytes() }
                ?: error("JPEG hasil capture tidak dapat dibaca")
            val merged = appendMotionPhotoXmp(jpeg, mp4)
            context.contentResolver.openOutputStream(photoUri, "wt")?.use { it.write(merged) }
                ?: error("JPEG Motion Photo tidak dapat ditulis")
            true
        } catch (t: Throwable) {
            Timber.e(t, "Motion Photo gagal dibuat")
            false
        } finally {
            work.delete()
        }
    }

    private fun encode(frames: List<Bitmap>, width: Int, height: Int, output: File) {
        val codecInfo = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(MIME, true) } &&
                info.getCapabilitiesForType(MIME).colorFormats.any {
                    it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar ||
                        it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                }
        } ?: error("Perangkat tidak menyediakan encoder H.264 YUV420")
        val caps = codecInfo.getCapabilitiesForType(MIME)
        val colorFormat = caps.colorFormats.first {
            it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar ||
                it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        }
        val format = MediaFormat.createVideoFormat(MIME, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }
        val codec = MediaCodec.createByCodecName(codecInfo.name)
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var track = -1
        val info = MediaCodec.BufferInfo()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            for ((index, bitmap) in frames.withIndex()) {
                val inputIndex = waitForInput(codec)
                val input = codec.getInputBuffer(inputIndex) ?: error("Input buffer encoder null")
                input.clear()
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val yuv = rgbToYuv420(pixels, bitmap.width, bitmap.height, width, height, colorFormat)
                if (yuv.size > input.capacity()) error("Frame melebihi kapasitas encoder")
                input.put(yuv)
                codec.queueInputBuffer(inputIndex, 0, yuv.size, index * 1_000_000L / FPS, 0)
                drain(codec, muxer, info, { track }, { track = it }, { muxerStarted = true }, { muxerStarted }, false)
            }
            val eosIndex = waitForInput(codec)
            codec.queueInputBuffer(eosIndex, 0, 0, frames.size * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var ended = false
            while (!ended) {
                ended = drain(codec, muxer, info, { track }, { track = it }, { muxerStarted = true }, { muxerStarted }, true)
            }
            if (!muxerStarted) error("Muxer tidak pernah menerima format output")
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun waitForInput(codec: MediaCodec): Int {
        repeat(100) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) return index
        }
        error("Timeout menunggu input encoder")
    }

    private fun drain(
        codec: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        getTrack: () -> Int,
        setTrack: (Int) -> Unit,
        markStarted: () -> Unit,
        isStarted: () -> Boolean,
        waitForEos: Boolean
    ): Boolean {
        var eos = false
        var idle = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (waitForEos) TIMEOUT_US else 0L)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!waitForEos || ++idle > 100) return eos
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (isStarted()) error("Format encoder berubah lebih dari sekali")
                    setTrack(muxer.addTrack(codec.outputFormat))
                    muxer.start()
                    markStarted()
                }
                index >= 0 -> {
                    val buffer: ByteBuffer = codec.getOutputBuffer(index) ?: error("Output buffer encoder null")
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        if (!isStarted() || getTrack() < 0) error("Muxer belum siap")
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(getTrack(), buffer, info)
                    }
                    eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                    if (eos) return true
                }
            }
        }
    }

    private fun rgbToYuv420(
        pixels: IntArray, sourceWidth: Int, sourceHeight: Int,
        width: Int, height: Int, colorFormat: Int
    ): ByteArray {
        val ySize = width * height
        val out = ByteArray(ySize + ySize / 2)
        var yIndex = 0
        var uvIndex = ySize
        val planar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        for (row in 0 until height) {
            val sy = row * sourceHeight / height
            for (col in 0 until width) {
                val sx = col * sourceWidth / width
                val c = pixels[sy * sourceWidth + sx]
                val r = (c shr 16) and 0xff
                val g = (c shr 8) and 0xff
                val b = c and 0xff
                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                out[yIndex++] = y.toByte()
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    if (planar) {
                        val p = (row / 2) * (width / 2) + col / 2
                        out[ySize + p] = u.toByte()
                        out[ySize + ySize / 4 + p] = v.toByte()
                    } else {
                        out[uvIndex++] = u.toByte()
                        out[uvIndex++] = v.toByte()
                    }
                }
            }
        }
        return out
    }

    private fun appendMotionPhotoXmp(jpeg: ByteArray, mp4: ByteArray): ByteArray {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "File bukan JPEG" }
        val timestampUs = (LiveFrameGrabber.PRE_ROLL_FRAMES * 1_000_000L / FPS)
        val xmp = """<?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
<rdf:Description rdf:about="" xmlns:GCamera="http://ns.google.com/photos/1.0/camera/" xmlns:Container="http://ns.google.com/photos/1.0/container/" xmlns:Item="http://ns.google.com/photos/1.0/container/item/" GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1" GCamera:MicroVideo="1" GCamera:MicroVideoVersion="1" GCamera:MicroVideoOffset="${mp4.size}" GCamera:MicroVideoPresentationTimestampUs="$timestampUs">
<Container:Directory><rdf:Seq>
<rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="Primary" Item:Mime="image/jpeg" Item:Padding="0"/></rdf:li>
<rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="MotionPhoto" Item:Mime="video/mp4" Item:Length="${mp4.size}" Item:Padding="0"/></rdf:li>
</rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end="w"?>""".trimIndent().toByteArray(Charsets.UTF_8)
        val identifier = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.UTF_8)
        val payload = identifier + xmp
        require(payload.size + 2 <= 65535) { "XMP melebihi batas APP1 JPEG" }
        val segment = ByteArray(payload.size + 4)
        segment[0] = 0xFF.toByte(); segment[1] = 0xE1.toByte()
        val length = payload.size + 2
        segment[2] = (length shr 8).toByte(); segment[3] = length.toByte()
        System.arraycopy(payload, 0, segment, 4, payload.size)
        return ByteArray(jpeg.size + segment.size + mp4.size).also { result ->
            System.arraycopy(jpeg, 0, result, 0, 2)
            System.arraycopy(segment, 0, result, 2, segment.size)
            System.arraycopy(jpeg, 2, result, 2 + segment.size, jpeg.size - 2)
            System.arraycopy(mp4, 0, result, jpeg.size + segment.size, mp4.size)
        }
    }
}
