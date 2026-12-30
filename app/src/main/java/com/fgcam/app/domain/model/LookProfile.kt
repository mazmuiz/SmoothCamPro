package com.fgcam.app.domain.model

/**
 * Processing presets. These are FGCAM tuning values inspired by a neutral
 * iPhone-like rendering and the restrained contrast/texture of Leica-style looks.
 * They do not copy proprietary Apple or Xiaomi camera algorithms.
 */
object LookProfile {

    /** Default Hybrid profile tuned for entry-level devices such as CPH1901. */
    fun hybrid(base: CameraSettings): CameraSettings = base.copy(
        sharpeningAmount = 0.18f,
        cameraSharpness = 0.18f,
        noiseReduction = NoiseLevel.LOW,
        hdrUltraEnabled = false,
        // The video pipeline uses a light SDR grade for broad device compatibility.
        hdr10BitVideoEnabled = false,
        logProfileEnabled = false,
        videoResolution = VideoResolution.FHD_1080,
        videoFps = 30,
        videoBitrate = VideoBitrate.MEDIUM,
        clarityAmount = 0.12f,
        contrastAmount = 0.025f,
        naturalSkinToneEnabled = true,
        walkingStabilizationEnabled = false,
        antiShakeEnabled = false
    )

    /** Legacy neutral action now applies the project-wide Hybrid standard. */
    fun neutral(base: CameraSettings): CameraSettings = hybrid(base)

    /** Default according to device class; preserve the Hybrid look and reduce load on low RAM. */
    fun deviceDefault(base: CameraSettings, tier: DeviceTier): CameraSettings = when (tier) {
        DeviceTier.LOW_RAM -> hybrid(base).copy(
            sharpeningAmount = 0.15f,
            cameraSharpness = 0.15f,
            clarityAmount = 0.08f,
            videoFps = 30,
            videoBitrate = VideoBitrate.LOW
        )
        DeviceTier.STANDARD -> hybrid(base)
        DeviceTier.HIGH_END -> hybrid(base).copy(
            sharpeningAmount = 0.20f,
            cameraSharpness = 0.22f,
            noiseReduction = NoiseLevel.MEDIUM
        )
    }
}
