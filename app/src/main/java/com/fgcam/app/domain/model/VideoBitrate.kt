package com.fgcam.app.domain.model

enum class VideoBitrate(val mbps: Int, val label: String) {
    LOW(12, "Balanced 12 Mbps"),
    MEDIUM(16, "Cinematic 16 Mbps"),
    HIGH(20, "High Detail 20 Mbps");

    val bitsPerSecond: Int get() = mbps * 1_000_000
    val bytesPerSecond: Int get() = bitsPerSecond / 8
    val estimatedMbPerMinute: Int get() = (mbps * 60) / 8
}
