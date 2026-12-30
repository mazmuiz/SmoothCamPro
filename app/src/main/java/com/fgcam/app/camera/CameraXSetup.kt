package com.fgcam.app.camera

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Quality
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.core.content.ContextCompat
import com.fgcam.app.domain.model.AspectRatioMode
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.processing.DepthBokeh
import kotlinx.coroutines.guava.await
import timber.log.Timber
import java.util.concurrent.Executor

class CameraXSetup(private val context: Context) {

    suspend fun getCameraProvider(): ProcessCameraProvider {
        return ProcessCameraProvider.getInstance(context).await()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildPreview(
        settings: CameraSettings,
        deviceTier: DeviceTier,
        lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK
    ): Preview {
        val builder = Preview.Builder()
        val ext = Camera2Interop.Extender(builder)
        ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)

        val targetResolution = when {
            deviceTier == DeviceTier.LOW_RAM || settings.thermalThrottled -> Size(1280, 720)
            settings.aspectRatio == AspectRatioMode.RATIO_4_3 -> Size(1440, 1080)
            else -> Size(1920, 1080)
        }
        builder.setTargetResolution(targetResolution)

        // Hybrid profile favors stable 30 fps on low-memory devices. Higher frame rates
        // are requested only on non-low-RAM devices and only within Camera2 supported ranges.
        val targetFps = when (settings.mode) {
            CameraMode.CINEMATIC -> 30
            CameraMode.VIDEO -> if (deviceTier == DeviceTier.LOW_RAM) 30 else settings.videoFps.coerceAtMost(60)
            else -> if (settings.liveEnabled) 30 else null
        }
        targetFps?.let { fps ->
            supportedFpsRange(lensFacing, fps)?.let {
                ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
            }
        }

        val videoMode = settings.mode == CameraMode.VIDEO || settings.mode == CameraMode.CINEMATIC
        val useEis = videoMode && settings.eisEnabled && supportsEis(lensFacing)
        val useOis = settings.oisEnabled && supportsOis(lensFacing) && !useEis
        if (useEis) {
            ext.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            )
        } else if (videoMode) {
            ext.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }
        if (useOis) {
            ext.setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }

        if (settings.mode == CameraMode.PRO) {
            val characteristics = characteristicsFor(lensFacing)
            val manualSensor = characteristics?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
            if (manualSensor) {
                val (minExposure, maxExposure) = exposureBounds(characteristics!!)
                // Preview sengaja singkat; shutter panjang hanya diterapkan ke still capture.
                val previewExposureNs = settings.proShutterNs
                    .coerceIn(minExposure, minOf(maxExposure, 33_333_333L).coerceAtLeast(minExposure))
                val frameMax = characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)
                    ?.takeIf { it > 0L } ?: Long.MAX_VALUE
                val frameDurationNs = (previewExposureNs + 2_000_000L)
                    .coerceAtMost(frameMax).coerceAtLeast(previewExposureNs)
                val isoRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val iso = isoRange?.let { settings.proIso.coerceIn(it.lower, it.upper) }
                    ?: settings.proIso.coerceIn(100, 3200)

                ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                ext.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                ext.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, previewExposureNs)
                ext.setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION, frameDurationNs)
            } else {
                // Jangan mematikan AE jika perangkat tidak mendukung kontrol sensor manual.
                ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
            applyManualFocus(ext, characteristics, settings.proFocusDistance)
        }

        return builder.build()
    }

    fun maxExposureTimeNs(lensFacing: Int): Long {
        val characteristics = characteristicsFor(lensFacing) ?: return 33_333_333L
        val manualSensor = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
        if (!manualSensor) return 33_333_333L
        return exposureBounds(characteristics).second
    }

    private fun characteristicsFor(lensFacing: Int): CameraCharacteristics? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return runCatching {
            val id = manager.cameraIdList.firstOrNull { cameraId ->
                manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.LENS_FACING) == lensFacing
            } ?: return null
            manager.getCameraCharacteristics(id)
        }.onFailure { Timber.w(it, "Tidak dapat membaca karakteristik kamera") }.getOrNull()
    }

    private fun supportedFpsRange(lensFacing: Int, targetFps: Int): Range<Int>? {
        val ranges = characteristicsFor(lensFacing)
            ?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?.toList()
            .orEmpty()
        val containing = ranges.filter { it.lower <= targetFps && it.upper >= targetFps }
        return containing.minByOrNull { it.upper - it.lower }
            ?: ranges.minByOrNull { kotlin.math.abs(it.upper - targetFps) * 2 + kotlin.math.abs(it.lower - targetFps) }
    }

    private fun supportsEis(lensFacing: Int): Boolean =
        characteristicsFor(lensFacing)
            ?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            ?.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true

    /** Pemetaan kasar Kelvin ke mode AWB Camera2 (mode bawaan, bukan suhu warna presisi). */
    private fun whiteBalanceModeFor(kelvin: Int): Int = when {
        kelvin <= 3800 -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
        kelvin <= 5200 -> CaptureRequest.CONTROL_AWB_MODE_AUTO
        kelvin <= 6800 -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        else -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
    }

    private fun supportsOis(lensFacing: Int): Boolean =
        characteristicsFor(lensFacing)
            ?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            ?.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON) == true

    private fun exposureBounds(c: CameraCharacteristics): Pair<Long, Long> {
        val range = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val frameMax = c.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)?.takeIf { it > 0L }
        val lower = (range?.lower ?: 100_000L).coerceAtLeast(1L)
        val sensorUpper = (range?.upper ?: 500_000_000L).coerceAtLeast(lower)
        val frameUpper = frameMax?.let { (it - 2_000_000L).coerceAtLeast(lower) } ?: sensorUpper
        return lower to minOf(sensorUpper, frameUpper).coerceAtLeast(lower)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    @JvmName("applyPreviewFocus") private fun applyManualFocus(
        extender: Camera2Interop.Extender<Preview>,
        characteristics: CameraCharacteristics?,
        normalizedDistance: Float
    ) {
        val diopters = manualFocusDiopters(characteristics, normalizedDistance) ?: return
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        extender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyManualFocus(
        extender: Camera2Interop.Extender<ImageCapture>,
        characteristics: CameraCharacteristics?,
        normalizedDistance: Float
    ) {
        val diopters = manualFocusDiopters(characteristics, normalizedDistance) ?: return
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        extender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
    }

    private fun manualFocusDiopters(
        characteristics: CameraCharacteristics?,
        normalizedDistance: Float
    ): Float? {
        if (characteristics == null) return null
        val afModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
        val maxDiopters = characteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        if (maxDiopters <= 0f || !afModes.contains(CaptureRequest.CONTROL_AF_MODE_OFF)) return null
        // Nilai UI 0..1 adalah posisi relatif; Camera2 membutuhkan diopter sensor.
        return (normalizedDistance.coerceIn(0f, 1f) * maxDiopters).coerceIn(0f, maxDiopters)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildImageCapture(
        settings: CameraSettings,
        lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK
    ): ImageCapture {
        val ratio = when (settings.aspectRatio) {
            AspectRatioMode.RATIO_16_9, AspectRatioMode.RATIO_CINEMA -> AspectRatio.RATIO_16_9
            AspectRatioMode.RATIO_4_3 -> AspectRatio.RATIO_4_3
        }
        val chosen = settings.photoSize.split("x").takeIf { it.size == 2 }
            ?.let { parts -> parts[0].toIntOrNull()?.let { w -> parts[1].toIntOrNull()?.let { h -> Size(w, h) } } }
        // Prioritaskan detail foto diam; durasi capture bisa sedikit lebih lama.
        val builder = ImageCapture.Builder()
            // Prioritaskan detail untuk foto diam. Pemrosesan tetap berjalan di pipeline
            // ImageProcessor setelah file asli berhasil ditangkap.
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(98)
        val stillInterop = Camera2Interop.Extender(builder)
        applyHardwareLensCorrection(stillInterop, lensFacing)
        if (settings.oisEnabled && supportsOis(lensFacing)) {
            stillInterop.setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }
        stillInterop.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
        if (settings.mode == CameraMode.PRO) {
            val characteristics = characteristicsFor(lensFacing)
            // White balance: Kelvin dipetakan ke mode AWB yang didukung perangkat.
            characteristics?.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.let { modes ->
                val awb = whiteBalanceModeFor(settings.proWhiteBalanceK)
                if (awb in modes) {
                    stillInterop.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awb)
                }
            }
            val manualSensor = characteristics?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
            if (manualSensor && characteristics != null) {
                val (minExposure, maxExposure) = exposureBounds(characteristics)
                val exposureNs = settings.proShutterNs.coerceIn(minExposure, maxExposure)
                val frameMax = characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)
                    ?.takeIf { it > 0L } ?: Long.MAX_VALUE
                val frameDurationNs = (exposureNs + 2_000_000L)
                    .coerceAtMost(frameMax).coerceAtLeast(exposureNs)
                val isoRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val iso = isoRange?.let { settings.proIso.coerceIn(it.lower, it.upper) }
                    ?: settings.proIso.coerceIn(100, 3200)

                stillInterop.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                stillInterop.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                stillInterop.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs)
                stillInterop.setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION, frameDurationNs)
                stillInterop.setCaptureRequestOption(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            } else {
                // AE tetap aktif sebagai fallback; jangan kirim request manual parsial.
                stillInterop.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
            applyManualFocus(stillInterop, characteristics, settings.proFocusDistance)
        }

        // Permintaan kualitas tinggi bersifat best-effort: Camera HAL dapat mengabaikannya
        // jika mode tidak didukung oleh sensor/perangkat.
        stillInterop.setCaptureRequestOption(
            CaptureRequest.NOISE_REDUCTION_MODE,
            CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
        )
        stillInterop.setCaptureRequestOption(
            CaptureRequest.EDGE_MODE,
            CaptureRequest.EDGE_MODE_HIGH_QUALITY
        )
        // CameraX tidak mengizinkan target rasio dan target resolusi bersamaan.
        if (chosen != null) builder.setTargetResolution(chosen) else builder.setTargetAspectRatio(ratio)
        return builder.build()
    }


    /**
     * Requests sensor/vendor calibrated corrections only when Camera2 reports support.
     * This avoids applying guessed optical coefficients that could make an image worse.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyHardwareLensCorrection(
        extender: Camera2Interop.Extender<ImageCapture>,
        lensFacing: Int
    ) {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val characteristics = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == lensFacing
            }?.let(manager::getCameraCharacteristics)
        }.getOrNull() ?: return

        // Shading correction is supported on API 23+ and is independent of geometric correction.
        val shadingModes = characteristics.get(CameraCharacteristics.SHADING_AVAILABLE_MODES)
            ?: intArrayOf()
        if (shadingModes.contains(CaptureRequest.SHADING_MODE_HIGH_QUALITY)) {
            extender.setCaptureRequestOption(
                CaptureRequest.SHADING_MODE,
                CaptureRequest.SHADING_MODE_HIGH_QUALITY
            )
        }

        val aberrationModes = characteristics.get(
            CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES
        ) ?: intArrayOf()
        if (aberrationModes.contains(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY)) {
            extender.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
            )
        }

        // Android 9+ exposes calibrated lens-distortion correction modes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val distortionModes = characteristics.get(
                CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES
            ) ?: intArrayOf()
            if (distortionModes.contains(CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY)) {
                extender.setCaptureRequestOption(
                    CaptureRequest.DISTORTION_CORRECTION_MODE,
                    CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
                )
            }
        }
    }

    fun buildImageAnalysis(analyzer: ImageAnalysis.Analyzer, executor: Executor): ImageAnalysis {
        return ImageAnalysis.Builder()
            .setTargetResolution(Size(640, 480))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(executor, analyzer) }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildVideoCapture(
        settings: CameraSettings,
        lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK,
        deviceTier: DeviceTier = DeviceTier.STANDARD
    ): VideoCapture<Recorder> {
        // CameraX expects bits/second. The former code passed bytes/second (8x too low).
        val requestedBitrate = settings.videoBitrate.bitsPerSecond
        val effectiveBitrate = if (settings.thermalThrottled) {
            minOf(requestedBitrate, 12_000_000)
        } else {
            requestedBitrate
        }
        val quality = when (settings.videoResolution) {
            com.fgcam.app.domain.model.VideoResolution.HD_720 -> Quality.HD
            com.fgcam.app.domain.model.VideoResolution.FHD_1080 -> Quality.FHD
            com.fgcam.app.domain.model.VideoResolution.UHD_4K -> Quality.UHD
        }
        // FHD falls down to HD, never up to 4K on a device whose FHD profile is unavailable.
        val fallback = when (quality) {
            Quality.UHD -> FallbackStrategy.lowerQualityThan(Quality.UHD)
            Quality.FHD -> FallbackStrategy.lowerQualityThan(Quality.FHD)
            else -> FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
        }
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(quality, fallback))
            .setTargetVideoEncodingBitRate(effectiveBitrate)
            .build()

        val videoBuilder = VideoCapture.Builder<Recorder>(recorder)
        val videoInterop = Camera2Interop.Extender(videoBuilder)
        videoInterop.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)

        val useEis = settings.eisEnabled && supportsEis(lensFacing)
        val useOis = settings.oisEnabled && supportsOis(lensFacing) && !useEis
        videoInterop.setCaptureRequestOption(
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
            if (useEis) CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        )
        if (useOis) {
            videoInterop.setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }

        val targetFps = when {
            settings.thermalThrottled || deviceTier == DeviceTier.LOW_RAM -> 30
            settings.videoFps >= 50 -> 60
            else -> 30
        }
        supportedFpsRange(lensFacing, targetFps)?.let { range ->
            videoInterop.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, range)
        }
        Timber.d(
            "Hybrid video config: quality=%s fpsTarget=%d bitrate=%d eis=%s ois=%s",
            quality, targetFps, effectiveBitrate, useEis, useOis
        )
        return videoBuilder.build()
    }

    suspend fun resolveCameraSelector(
        provider: ProcessCameraProvider,
        lensFacing: Int,
        settings: CameraSettings
    ): CameraSelector {
        val baseSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val extensionsManager = runCatching {
            ExtensionsManager.getInstanceAsync(context, provider).await()
        }.getOrNull() ?: return baseSelector

        // Pilih satu mesin Bokeh saja untuk mencegah efek blur ganda pada foto.
        // Jika model MiDaS aktif, Bokeh AI diproses di ImageProcessor setelah capture;
        // CameraX Extension hanya menjadi fallback saat model AI tidak dipakai/tersedia.
        val useAiDepthBokeh = settings.aiBokehEnabled && DepthBokeh.isAvailable()
        val wantsBokeh = (settings.aiBokehEnabled || settings.mode == CameraMode.PORTRAIT) &&
            !useAiDepthBokeh

        val desiredMode = when {
            wantsBokeh && extensionsManager.isExtensionAvailable(baseSelector, ExtensionMode.BOKEH) ->
                ExtensionMode.BOKEH
            settings.hdrUltraEnabled &&
                extensionsManager.isExtensionAvailable(baseSelector, ExtensionMode.HDR) ->
                ExtensionMode.HDR
            settings.mode == CameraMode.NIGHT &&
                extensionsManager.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) ->
                ExtensionMode.NIGHT
            else -> null
        }

        return if (desiredMode != null) {
            Timber.d("Using CameraX extension mode=%d", desiredMode)
            extensionsManager.getExtensionEnabledCameraSelector(baseSelector, desiredMode)
        } else {
            baseSelector
        }
    }

    fun mainExecutor(): Executor = ContextCompat.getMainExecutor(context)
}
