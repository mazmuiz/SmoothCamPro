package com.fgcam.app.camera

import java.io.File
import java.nio.charset.StandardCharsets

/** Validates and extracts the trailing MP4 payload from an embedded Motion Photo. */
object MotionPhotoReader {
    data class MotionPhoto(val jpeg: ByteArray, val mp4: ByteArray)

    fun read(file: File): MotionPhoto? = runCatching {
        val bytes = file.readBytes()
        require(bytes.size > 16 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte())
        val xmpText = String(bytes, 0, bytes.size, StandardCharsets.ISO_8859_1)
        val match = Regex("GCamera:MicroVideoOffset=\"(\\d+)\"").find(xmpText)
            ?: Regex("GCamera:MotionPhoto=\"1\"").find(xmpText)?.let { null }
            ?: return null
        val tailLength = match.groupValues[1].toLongOrNull()?.takeIf { it > 0 && it < bytes.size }?.toInt()
            ?: return null
        val mp4Start = bytes.size - tailLength
        if (mp4Start < 4 || String(bytes, mp4Start + 4, 4, StandardCharsets.US_ASCII) != "ftyp") return null
        val mp4 = bytes.copyOfRange(mp4Start, bytes.size)
        val jpeg = bytes.copyOfRange(0, mp4Start)
        MotionPhoto(jpeg, mp4)
    }.getOrNull()

    fun extractVideo(source: File, destination: File): Boolean {
        val motion = read(source) ?: return false
        destination.parentFile?.mkdirs()
        destination.writeBytes(motion.mp4)
        return true
    }
}
