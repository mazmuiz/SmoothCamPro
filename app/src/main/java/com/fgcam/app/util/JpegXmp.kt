package com.fgcam.app.util

import java.nio.charset.StandardCharsets

/**
 * Penulisan metadata XMP ke JPEG sebagai segmen APP1 ber-identifier "http://ns.adobe.com/xap/1.0/".
 * Namespace FGCAM dipakai untuk menyimpan nama LUT, intensitas, zoom, dan versi pipeline.
 */
object JpegXmp {
    const val NAMESPACE = "http://ns.fgcam.app/1.0/"
    private val IDENTIFIER = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(StandardCharsets.UTF_8)

    /** Membangun paket XMP dari pasangan kunci-nilai (kunci tanpa prefiks). */
    fun build(props: Map<String, String>): ByteArray {
        val attrs = props.entries.joinToString("\n  ") { (key, value) ->
            "fgcam:$key=\"${escape(value)}\""
        }
        val xmp = buildString {
            append("<?xpacket begin=\"\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n")
            append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n")
            append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n")
            append("<rdf:Description rdf:about=\"\" xmlns:fgcam=\"").append(NAMESPACE).append("\"\n  ")
            append(attrs).append("/>\n")
            append("</rdf:RDF>\n</x:xmpmeta>\n")
            append("<?xpacket end=\"w\"?>")
        }
        return xmp.toByteArray(StandardCharsets.UTF_8)
    }

    /**
     * Menyisipkan segmen APP1 XMP tepat setelah SOI. Mengembalikan array JPEG baru.
     * Melempar exception jika input bukan JPEG atau paket terlalu besar untuk satu segmen APP1.
     */
    fun inject(jpeg: ByteArray, xmpPacket: ByteArray): ByteArray {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Bukan JPEG" }
        val payload = IDENTIFIER + xmpPacket
        val length = payload.size + 2
        require(length <= 0xFFFF) { "XMP melebihi batas APP1 JPEG" }
        val segment = ByteArray(4 + payload.size)
        segment[0] = 0xFF.toByte()
        segment[1] = 0xE1.toByte()
        segment[2] = (length shr 8).toByte()
        segment[3] = length.toByte()
        System.arraycopy(payload, 0, segment, 4, payload.size)
        return ByteArray(jpeg.size + segment.size).also { out ->
            out[0] = jpeg[0]
            out[1] = jpeg[1]
            System.arraycopy(segment, 0, out, 2, segment.size)
            System.arraycopy(jpeg, 2, out, 2 + segment.size, jpeg.size - 2)
        }
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
