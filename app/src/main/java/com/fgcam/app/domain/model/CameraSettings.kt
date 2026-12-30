package com.fgcam.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class CameraSettings(
    val mode: CameraMode = CameraMode.FOTO,
    val lookProfileId: String = "natural",
    val hdrUltraEnabled: Boolean = false,
    val motionDeblurEnabled: Boolean = false,
    val superResolutionEnabled: Boolean = false,
    val autoTrackEnabled: Boolean = true,
    val eisEnabled: Boolean = true,
    val oisEnabled: Boolean = true,
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_4_3,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerSeconds: TimerSeconds = TimerSeconds.OFF,
    val zoomRatio: Float = 1.0f,
    val sharpeningAmount: Float = 0.18f,
    val cameraSharpness: Float = 0.18f,
    val noiseReduction: NoiseLevel = NoiseLevel.LOW,
    val activeLutId: Long? = null,
    val lutEnabled: Boolean = false,
    val lutIntensity: Float = 0.55f,
    val naturalSkinToneEnabled: Boolean = true,
    val smoothEnabled: Boolean = false,
    val smoothIntensity: Float = 0.25f,
    val walkingStabilizationEnabled: Boolean = false,
    val walkingStabilizationIntensity: Float = 0.5f,
    val antiShakeEnabled: Boolean = false,
    val antiShakeIntensity: Float = 0.5f,
    val horizonLevelEnabled: Boolean = true,
    val zebraEnabled: Boolean = false,
    val gridStyle: GridStyle = GridStyle.THIRDS,
    val videoResolution: VideoResolution = VideoResolution.FHD_1080,
    val photoSize: String = "",
    val rawCaptureEnabled: Boolean = false,
    val videoBitrate: VideoBitrate = VideoBitrate.MEDIUM,
    val hdr10BitVideoEnabled: Boolean = false,
    val logProfileEnabled: Boolean = false,
    val hapticEnabled: Boolean = true,
    val audioRecordingEnabled: Boolean = true,
    val glassFrameEnabled: Boolean = false,
    val peakingEnabled: Boolean = false,
    val splashSpeed: Float = 1f,
    val brightness: Float = 0f,
    val zoomDurationMs: Float = 600f,
    val zoomCurve: ZoomCurve = ZoomCurve.EASE_BOTH,
    val blurStyle: BlurStyle = BlurStyle.NORMAL,
    val edgeSmoothness: Float = 0.55f,
    val lutSharpness: Float = 0.3f,
    val videoFps: Int = 30,
    val exposureEv: Float = 0f,
    val clarityAmount: Float = 0.12f,
    val contrastAmount: Float = 0.025f,
    val liveEnabled: Boolean = false,
    val liveSeconds: Int = LIVE_DURATION_SECONDS,
    val aiBokehEnabled: Boolean = true,
    val bokehStrength: Float = 0.65f,
    val proIso: Int = 400,
    val proShutterNs: Long = 16_666_667L,
    val proWhiteBalanceK: Int = 5500,
    val proFocusDistance: Float = 0.5f,
    val thermalThrottled: Boolean = false
)

/** Syarat tunggal: dipakai preview dan hasil foto. */
val CameraSettings.lutActive: Boolean
    get() = lutEnabled || logProfileEnabled || mode == CameraMode.CINEMATIC

/** Pilihan durasi klip foto LIVE (detik). */
val LIVE_DURATION_OPTIONS = listOf(3, 6, 10)

/** Durasi default klip foto LIVE. */
const val LIVE_DURATION_SECONDS = 3

/** Mengunci nilai ke opsi terdekat yang valid. */
fun normalizeLiveSeconds(seconds: Int): Int =
    LIVE_DURATION_OPTIONS.minByOrNull { kotlin.math.abs(it - seconds) } ?: LIVE_DURATION_SECONDS
