package net.adnan120hz.camera26

import java.io.File

/** Gabungkan foto JPEG dengan klip di sekitar waktu jepret (±1,5 detik). */
fun buildLiveJpeg(jpeg: ByteArray, segment: File, clip: File, shutterMs: Long, halfMs: Long = 1500L): ByteArray {
    var clipStartUs = 0L
    val ok = Mp4Trimmer.trim(
        segment, clip,
        (shutterMs - halfMs).coerceAtLeast(0L) * 1000,
        (shutterMs + halfMs) * 1000
    ) { clipStartUs = it }
    check(ok) { "Video live gagal dipotong" }
    return MotionPhotoWriter.build(jpeg, clip.readBytes(), (shutterMs * 1000 - clipStartUs).coerceAtLeast(0L))
}
