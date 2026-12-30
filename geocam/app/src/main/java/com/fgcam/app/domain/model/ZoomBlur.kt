package com.fgcam.app.domain.model

enum class ZoomCurve(val label: String, val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    LINEAR("Linear", 0f, 0f, 1f, 1f),
    EASE_IN("Awal Lambat", 0.42f, 0f, 1f, 1f),
    EASE_OUT("Akhir Lambat", 0f, 0f, 0.58f, 1f),
    EASE_BOTH("Halus Ganda", 0.42f, 0f, 0.2f, 1f),
    SOFT("Lembut", 0.25f, 0.1f, 0.25f, 1f)
}

enum class BlurStyle(val label: String) {
    NORMAL("Normal"), SWIRLY("Swirly"), ANAMORPHIC("Anamorphic"),
    POLYGON("Polygon"), CATS_EYE("Cat's Eye")
}
