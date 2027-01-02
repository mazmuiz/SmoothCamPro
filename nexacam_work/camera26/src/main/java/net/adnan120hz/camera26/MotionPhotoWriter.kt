package net.adnan120hz.camera26

/** Menggabungkan JPEG + XMP + MP4 menjadi Motion Photo. */
object MotionPhotoWriter {
    private const val XMP_HEADER = "http://ns.adobe.com/xap/1.0/\u0000"

    fun build(jpeg: ByteArray, mp4: ByteArray, presentationUs: Long): ByteArray {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Bukan JPEG" }
        val xmp = """<?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
<rdf:Description rdf:about="" xmlns:GCamera="http://ns.google.com/photos/1.0/camera/" xmlns:Container="http://ns.google.com/photos/1.0/container/" xmlns:Item="http://ns.google.com/photos/1.0/container/item/" GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1" GCamera:MotionPhotoPresentationTimestampUs="$presentationUs" GCamera:MicroVideo="1" GCamera:MicroVideoVersion="1" GCamera:MicroVideoOffset="${mp4.size}">
<Container:Directory><rdf:Seq>
<rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="Primary" Item:Mime="image/jpeg" Item:Padding="0"/></rdf:li>
<rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="MotionPhoto" Item:Mime="video/mp4" Item:Length="${mp4.size}" Item:Padding="0"/></rdf:li>
</rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end="w"?>"""
        val payload = (XMP_HEADER + xmp).toByteArray(Charsets.UTF_8)
        val length = payload.size + 2
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload
        val at = insertionPoint(jpeg)
        return jpeg.copyOfRange(0, at) + segment + jpeg.copyOfRange(at, jpeg.size) + mp4
    }

    /** Posisi sesudah SOI, APP0, dan EXIF agar orientasi foto tetap terbaca. */
    private fun insertionPoint(jpeg: ByteArray): Int {
        var at = 2
        while (at + 10 < jpeg.size && jpeg[at] == 0xFF.toByte()) {
            val marker = jpeg[at + 1].toInt() and 0xFF
            val exif = marker == 0xE1 && String(jpeg, at + 4, 4, Charsets.US_ASCII) == "Exif"
            if (marker != 0xE0 && !exif) break
            val next = at + 2 + ((jpeg[at + 2].toInt() and 0xFF) shl 8 or (jpeg[at + 3].toInt() and 0xFF))
            if (next > jpeg.size) break
            at = next
        }
        return at
    }
}
