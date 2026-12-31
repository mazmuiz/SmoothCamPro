package com.fgcam.app.camera

/** Zoom kamera aktif, dalam rasio yang dilihat pengguna. */
data class ZoomInfo(
    val ratio: Float = 1f,
    val min: Float = 1f,
    val max: Float = 1f
)
