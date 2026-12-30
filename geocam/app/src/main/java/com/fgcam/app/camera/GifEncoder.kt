package com.fgcam.app.camera

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/**
 * Encoder GIF89a animasi sederhana: palet tetap 6x6x6 (216 warna), kompresi LZW.
 * Tanpa dependensi tambahan. Dipakai untuk foto LIVE.
 */
object GifEncoder {

    fun encode(frames: List<Bitmap>, delayCs: Int = 10): ByteArray {
        require(frames.isNotEmpty()) { "Tidak ada frame" }
        val w = frames[0].width
        val h = frames[0].height
        val out = ByteArrayOutputStream()

        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(out, w)
        writeShort(out, h)
        out.write(0xF7)          // global color table, 256 entri
        out.write(0)             // warna latar
        out.write(0)             // rasio aspek

        // Palet: 216 warna kubus + 40 abu-abu, sisanya hitam
        for (i in 0 until 256) {
            if (i < 216) {
                val r = i / 36; val g = (i / 6) % 6; val b = i % 6
                out.write(r * 51); out.write(g * 51); out.write(b * 51)
            } else {
                val gray = ((i - 216) * 255 / 39).coerceIn(0, 255)
                out.write(gray); out.write(gray); out.write(gray)
            }
        }

        // Loop tak terbatas
        out.write(0x21); out.write(0xFF); out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3); out.write(1); writeShort(out, 0); out.write(0)

        val pixels = IntArray(w * h)
        for (frame in frames) {
            val src = if (frame.width == w && frame.height == h) frame
                      else Bitmap.createScaledBitmap(frame, w, h, true)
            src.getPixels(pixels, 0, w, 0, 0, w, h)
            val indices = ByteArray(w * h)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val ri = (r * 5 + 127) / 255
                val gi = (g * 5 + 127) / 255
                val bi = (b * 5 + 127) / 255
                indices[i] = (ri * 36 + gi * 6 + bi).toByte()
            }
            if (src !== frame) src.recycle()

            // Graphic Control Extension: delay, tanpa transparansi
            out.write(0x21); out.write(0xF9); out.write(4)
            out.write(0x00)
            writeShort(out, delayCs)
            out.write(0); out.write(0)

            // Image descriptor
            out.write(0x2C)
            writeShort(out, 0); writeShort(out, 0)
            writeShort(out, w); writeShort(out, h)
            out.write(0)

            out.write(8) // ukuran kode minimum LZW
            writeSubBlocks(out, lzw(indices, 8))
        }
        out.write(0x3B) // trailer
        return out.toByteArray()
    }

    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }

    private fun writeSubBlocks(out: ByteArrayOutputStream, data: ByteArray) {
        var pos = 0
        while (pos < data.size) {
            val len = minOf(255, data.size - pos)
            out.write(len)
            out.write(data, pos, len)
            pos += len
        }
        out.write(0)
    }

    /** LZW untuk GIF (bit LSB lebih dulu). */
    private fun lzw(input: ByteArray, minCodeSize: Int): ByteArray {
        val clear = 1 shl minCodeSize
        val eoi = clear + 1
        val out = ByteArrayOutputStream()
        var bitBuf = 0
        var bitCount = 0
        var codeSize = minCodeSize + 1
        var nextCode = eoi + 1
        val dict = HashMap<Int, Int>(8192)

        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                out.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        emit(clear)
        if (input.isEmpty()) {
            emit(eoi)
        } else {
            var prefix = input[0].toInt() and 0xFF
            for (i in 1 until input.size) {
                val k = input[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                val found = dict[key]
                if (found != null) {
                    prefix = found
                } else {
                    emit(prefix)
                    if (nextCode < 4096) {
                        dict[key] = nextCode++
                        if (nextCode >= (1 shl codeSize) && codeSize < 12) codeSize++
                    } else {
                        emit(clear)
                        dict.clear()
                        nextCode = eoi + 1
                        codeSize = minCodeSize + 1
                    }
                    prefix = k
                }
            }
            emit(prefix)
            emit(eoi)
        }
        if (bitCount > 0) out.write(bitBuf and 0xFF)
        return out.toByteArray()
    }
}
