package com.fgcam.app.camera

import java.io.File
import java.nio.charset.StandardCharsets

/** Writes a Google-style JPEG Motion Photo: JPEG/XMP followed by an MP4 payload. */
object MotionPhotoWriter {
    private const val XMP_HEADER = "http://ns.adobe.com/xap/1.0/\u0000"
    private const val XMP_TEMPLATE = """
        <x:xmpmeta xmlns:x="adobe:ns:meta/" xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns:GCamera="http://ns.google.com/photos/1.0/camera/">
          <rdf:RDF><rdf:Description GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1" GCamera:MicroVideo="1" GCamera:MicroVideoVersion="1" GCamera:MicroVideoOffset="%s"/></rdf:RDF>
        </x:xmpmeta>
    """.trimIndent()

    fun write(jpeg: ByteArray, mp4: ByteArray, destination: File): File {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Input bukan JPEG valid" }
        require(mp4.size >= 8 && String(mp4, 4, 4, StandardCharsets.US_ASCII) == "ftyp") { "Payload bukan MP4 valid" }
        val xmpBytes = (XMP_HEADER + XMP_TEMPLATE.format(mp4.size)).toByteArray(StandardCharsets.UTF_8)
        require(xmpBytes.size + 2 <= 0xFFFF) { "Metadata XMP terlalu besar" }
        val segment = ByteArray(4 + xmpBytes.size)
        segment[0] = 0xFF.toByte(); segment[1] = 0xE1.toByte()
        val length = xmpBytes.size + 2
        segment[2] = (length ushr 8).toByte(); segment[3] = length.toByte()
        xmpBytes.copyInto(segment, 4)
        destination.parentFile?.mkdirs()
        destination.outputStream().buffered().use { out ->
            out.write(jpeg, 0, 2)
            out.write(segment)
            out.write(jpeg, 2, jpeg.size - 2)
            out.write(mp4)
        }
        return destination
    }
}
