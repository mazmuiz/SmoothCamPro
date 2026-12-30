package com.fgcam.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fgcam.app.data.repository.LutRepository
import com.fgcam.app.data.settings.CameraSettingsDataStore
import com.fgcam.app.domain.model.LookProfile
import com.fgcam.app.domain.usecase.DetectDeviceTierUseCase
import com.fgcam.app.domain.model.AspectRatioMode
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.FlashMode
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.domain.model.NoiseLevel
import com.fgcam.app.domain.model.TimerSeconds
import com.fgcam.app.domain.model.VideoBitrate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: CameraSettingsDataStore,
    private val lutRepository: LutRepository,
    private val detectDeviceTierUseCase: DetectDeviceTierUseCase,
    private val capabilityChecker: com.fgcam.app.camera.CapabilityChecker
) : ViewModel() {

    val settings: StateFlow<CameraSettings> = settingsDataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CameraSettings()
    )

    val luts: StateFlow<List<Lut>> = lutRepository.observeLuts().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    init {
        viewModelScope.launch {
            lutRepository.ensureBuiltInLutsSeeded()
        }
    }

    fun setMode(mode: CameraMode, live: Boolean = false) = viewModelScope.launch {
        settingsDataStore.switchMode(mode, live)
        settingsDataStore.update { s ->
            val cinematicLut = if (mode == CameraMode.CINEMATIC) {
                luts.value.firstOrNull { it.name.equals("Cinematic", ignoreCase = true) }
            } else {
                null
            }
            s.copy(
                activeLutId = cinematicLut?.id ?: s.activeLutId,
                lutEnabled = s.lutEnabled
            )
        }
    }

    fun setHdrUltra(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(hdrUltraEnabled = enabled) }
    }

    fun setMotionDeblur(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(motionDeblurEnabled = enabled) }
    }

    fun setAutoTrack(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(autoTrackEnabled = enabled) }
    }

    fun setSuperResolution(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(superResolutionEnabled = enabled) }
    }

    fun setEis(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(eisEnabled = enabled) }
    }

    fun setOis(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(oisEnabled = enabled) }
    }

    fun cycleFlash() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val next = when (s.flashMode) {
                FlashMode.OFF -> FlashMode.AUTO
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.OFF
            }
            s.copy(flashMode = next)
        }
    }

    fun cycleTimer() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val next = when (s.timerSeconds) {
                TimerSeconds.OFF -> TimerSeconds.SEC_3
                TimerSeconds.SEC_3 -> TimerSeconds.SEC_5
                TimerSeconds.SEC_5 -> TimerSeconds.SEC_10
                TimerSeconds.SEC_10 -> TimerSeconds.OFF
            }
            s.copy(timerSeconds = next)
        }
    }

    fun cycleAspectRatio() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val next = when (s.aspectRatio) {
                AspectRatioMode.RATIO_4_3 -> AspectRatioMode.RATIO_16_9
                AspectRatioMode.RATIO_16_9 -> AspectRatioMode.RATIO_CINEMA
                AspectRatioMode.RATIO_CINEMA -> AspectRatioMode.RATIO_4_3
            }
            s.copy(aspectRatio = next)
        }
    }

    fun setZoom(zoom: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(zoomRatio = zoom.coerceIn(0.5f, 10f)) }
    }

    fun setSharpening(amount: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(sharpeningAmount = amount.coerceIn(0f, 1f)) }
    }

    fun setCameraSharpness(sharpness: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(cameraSharpness = sharpness.coerceIn(0f, 1f)) }
    }

    fun setNoiseReduction(level: NoiseLevel) = viewModelScope.launch {
        settingsDataStore.update { it.copy(noiseReduction = level) }
    }

    fun setWalkingStabilization(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(walkingStabilizationEnabled = enabled) }
    }

    fun setWalkingStabilizationIntensity(value: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(walkingStabilizationIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setAntiShake(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(antiShakeEnabled = enabled) }
    }

    fun setAntiShakeIntensity(value: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(antiShakeIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setVideoBitrate(bitrate: VideoBitrate) = viewModelScope.launch {
        settingsDataStore.update { it.copy(videoBitrate = bitrate) }
    }

    fun set10BitHdrVideo(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(hdr10BitVideoEnabled = enabled) }
    }


    fun cycleLookProfile() = viewModelScope.launch {
        val ids = com.fgcam.app.processing.FgcamProfileCatalog.PROFILE_IDS
        settingsDataStore.update { current ->
            val index = ids.indexOf(current.lookProfileId).coerceAtLeast(0)
            current.copy(lookProfileId = ids[(index + 1) % ids.size])
        }
    }

    fun applyNeutralLook() = viewModelScope.launch {
        settingsDataStore.update { LookProfile.neutral(it) }
    }

    fun applyDeviceProfile() = viewModelScope.launch {
        val tier = detectDeviceTierUseCase.execute()
        settingsDataStore.update { LookProfile.deviceDefault(it, tier) }
    }

    fun cycleVideoResolution() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val all = com.fgcam.app.domain.model.VideoResolution.entries
            s.copy(videoResolution = all[(all.indexOf(s.videoResolution) + 1) % all.size])
        }
    }

    /** Pilihan: "" (otomatis) lalu ukuran JPEG yang didukung dan cocok dengan rasio aktif. */
    fun cyclePhotoSize() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val target = when (s.aspectRatio) {
                com.fgcam.app.domain.model.AspectRatioMode.RATIO_4_3 -> 4.0 / 3.0
                else -> 16.0 / 9.0
            }
            val options = listOf("") + capabilityChecker.photoJpegSizes()
                .filter { Math.abs(it.width.toDouble() / it.height - target) < 0.02 }
                .take(5)
                .map { "${it.width}x${it.height}" }
            val idx = options.indexOf(s.photoSize)
            val next = options[(idx + 1) % options.size]
            s.copy(photoSize = next)
        }
    }

    fun cycleGrid() = viewModelScope.launch {
        settingsDataStore.update { s ->
            val all = com.fgcam.app.domain.model.GridStyle.entries
            s.copy(gridStyle = all[(all.indexOf(s.gridStyle) + 1) % all.size])
        }
    }


    fun setRawCaptureEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(rawCaptureEnabled = enabled) }
    }

    fun setAudioRecording(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(audioRecordingEnabled = enabled) }
    }

    fun setHaptic(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(hapticEnabled = enabled) }
    }

    fun setPeaking(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(peakingEnabled = enabled) }
    }

    fun setVideoFps(fps: Int) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(videoFps = fps) }
    }

    fun setStabilization(mode: com.fgcam.app.domain.model.StabilizationMode) = viewModelScope.launch {
        settingsDataStore.update { s -> com.fgcam.app.domain.model.StabilizationMode.apply(s, mode) }
    }

    fun setAiBokeh(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(aiBokehEnabled = enabled) }
    }

    fun setBokehStrength(value: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(bokehStrength = value.coerceIn(0f, 1f)) }
    }

    fun setLive(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(liveEnabled = enabled) }
    }

    fun setLiveSeconds(seconds: Int) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(liveSeconds = com.fgcam.app.domain.model.normalizeLiveSeconds(seconds)) }
    }

    fun setBrightness(v: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(brightness = v.coerceIn(-0.5f, 0.5f)) }
    }

    fun setSplashSpeed(speed: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(splashSpeed = speed.coerceIn(0.5f, 3f)) }
    }

    fun setLutSharpness(amount: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(lutSharpness = amount.coerceIn(0f, 1f)) }
    }

    fun setZoomDuration(ms: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(zoomDurationMs = ms.coerceIn(100f, 2000f)) }
    }

    fun cycleZoomCurve() = viewModelScope.launch {
        val all = com.fgcam.app.domain.model.ZoomCurve.entries
        settingsDataStore.update { s -> s.copy(zoomCurve = all[(s.zoomCurve.ordinal + 1) % all.size]) }
    }

    fun cycleBlurStyle() = viewModelScope.launch {
        val all = com.fgcam.app.domain.model.BlurStyle.entries
        settingsDataStore.update { s -> s.copy(blurStyle = all[(s.blurStyle.ordinal + 1) % all.size]) }
    }

    fun setEdgeSmoothness(value: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(edgeSmoothness = value.coerceIn(0f, 1f)) }
    }

    fun setContrast(amount: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(contrastAmount = amount.coerceIn(-1f, 1f)) }
    }

    /** Satu ketukan: detail tajam dengan penghalusan ringan agar tekstur tidak hilang. */
    fun applyClearDetail() = viewModelScope.launch {
        settingsDataStore.update {
            it.copy(
                photoSize = "",
                smoothEnabled = true,
                smoothIntensity = 0.15f,
                noiseReduction = com.fgcam.app.domain.model.NoiseLevel.LOW,
                sharpeningAmount = 0.40f,
                cameraSharpness = 0.35f,
                clarityAmount = 0.20f,
                contrastAmount = 0.05f
            )
        }
    }

    fun setNaturalSkinTone(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(naturalSkinToneEnabled = enabled) }
    }

    fun setSmooth(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(smoothEnabled = enabled) }
    }

    fun setSmoothIntensity(value: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(smoothIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setClarity(amount: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(clarityAmount = amount.coerceIn(0f, 1f)) }
    }

    fun resetSettings() = viewModelScope.launch {
        settingsDataStore.resetToDefaults()
    }

    fun setExposureEv(ev: Float) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(exposureEv = ev.coerceIn(-2f, 2f)) }
    }

    fun setGlassFrame(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s -> s.copy(glassFrameEnabled = enabled) }
    }

    fun setLogProfile(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { s ->
            val rec709 = if (enabled) {
                luts.value.firstOrNull { it.name.equals("Rec709", ignoreCase = true) }
            } else {
                null
            }
            s.copy(
                logProfileEnabled = enabled,
                activeLutId = rec709?.id ?: s.activeLutId,
                lutEnabled = if (enabled && rec709 != null) true else s.lutEnabled
            )
        }
    }

    fun toggleLut(lut: Lut) = viewModelScope.launch {
        val current = settings.value
        val turningOn = !(current.activeLutId == lut.id && current.lutEnabled)
        lutRepository.setLutState(lut.id, turningOn, current.lutIntensity)
        settingsDataStore.update {
            it.copy(
                activeLutId = if (turningOn) lut.id else null,
                lutEnabled = turningOn
            )
        }
    }

    fun setLutIntensity(intensity: Float) = viewModelScope.launch {
        val clamped = intensity.coerceIn(0f, 1f)
        settings.value.activeLutId?.let { id ->
            lutRepository.setLutState(id, settings.value.lutEnabled, clamped)
        }
        settingsDataStore.update { it.copy(lutIntensity = clamped) }
    }

    fun importLut(uri: Uri) = viewModelScope.launch {
        // Gagal impor tidak lagi diam-diam: LUT tidak diaktifkan dan penyebabnya dicatat.
        runCatching { lutRepository.importFromUri(uri) }
            .onFailure { timber.log.Timber.w(it, "Impor LUT gagal") }
            .onSuccess { res ->
                res.onFailure { timber.log.Timber.w(it, "LUT tidak valid, tidak diaktifkan") }
                res.getOrNull()?.let { imported ->
                    settingsDataStore.update {
                        it.copy(activeLutId = imported.id, lutEnabled = true)
                    }
                }
            }
    }

    fun setProIso(iso: Int) = viewModelScope.launch {
        settingsDataStore.update { it.copy(proIso = iso.coerceIn(100, 3200)) }
    }

    fun setProShutter(ns: Long) = viewModelScope.launch {
        settingsDataStore.update { it.copy(proShutterNs = ns.coerceIn(100_000L, 30_000_000_000L)) }
    }

    fun setProWhiteBalance(kelvin: Int) = viewModelScope.launch {
        settingsDataStore.update { it.copy(proWhiteBalanceK = kelvin.coerceIn(2500, 8500)) }
    }

    fun setProFocusDistance(distance: Float) = viewModelScope.launch {
        settingsDataStore.update { it.copy(proFocusDistance = distance.coerceIn(0f, 1f)) }
    }

    fun setZebraEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.update { it.copy(zebraEnabled = enabled) }
    }
}
