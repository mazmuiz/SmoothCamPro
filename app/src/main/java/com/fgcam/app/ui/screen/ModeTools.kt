package com.fgcam.app.ui.screen

import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.FlashMode
import com.fgcam.app.domain.model.lutActive
import com.fgcam.app.domain.model.NoiseLevel
import com.fgcam.app.domain.model.VideoBitrate
import com.fgcam.app.domain.model.StabilizationMode
import com.fgcam.app.ui.components.Tool
import com.fgcam.app.ui.components.ToolSlider
import com.fgcam.app.ui.viewmodel.SettingsViewModel

/** Daftar fitur panel cepat untuk tiap mode. Ubah urutan atau isinya di sini. */
fun modeTools(
    settings: CameraSettings,
    vm: SettingsViewModel,
    torchOn: Boolean,
    onTorch: () -> Unit,
    selected: String?,
    onSlider: (String) -> Unit,
    onMoreSettings: () -> Unit,
    onImportLut: () -> Unit
): List<Tool> {
    val flash = Tool(
        "FLASH",
        when (settings.flashMode) {
            FlashMode.ON -> Icons.Outlined.FlashOn
            FlashMode.AUTO -> Icons.Outlined.FlashAuto
            FlashMode.OFF -> Icons.Outlined.FlashOff
        },
        active = settings.flashMode != FlashMode.OFF
    ) { vm.cycleFlash() }
    val timer = Tool(
        "TIMER", Icons.Outlined.Timer,
        if (settings.timerSeconds.seconds > 0) settings.timerSeconds.label else "",
        active = settings.timerSeconds.seconds > 0
    ) { vm.cycleTimer() }
    fun slide(key: String, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Tune) =
        Tool(key, icon, active = selected == key) { onSlider(key) }
    fun toggle(label: String, on: Boolean, set: (Boolean) -> Unit) =
        Tool(label, null, if (on) "ON" else "OFF", active = on) { set(!on) }
    val exposure = slide("EXPOSURE", Icons.Outlined.Exposure)
    val aspect = Tool("ASPECT", Icons.Outlined.CropFree, settings.aspectRatio.label) { vm.cycleAspectRatio() }
    val grid = Tool("GRID", null, settings.gridStyle.label) { vm.cycleGrid() }

    val torch = Tool("SENTER", if (torchOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
        active = torchOn, onClick = onTorch)
    val resolution = Tool("RESOLUSI", null, settings.videoResolution.label) { vm.cycleVideoResolution() }
    val stabilizer = StabilizationMode.detect(settings).let { current ->
        Tool("STABIL", Icons.Outlined.Vibration, active = current != StabilizationMode.OFF) {
            val all = StabilizationMode.entries
            vm.setStabilization(all[(current.ordinal + 1) % all.size])
        }
    }
    val mic = Tool("MIC", if (settings.audioRecordingEnabled) Icons.Outlined.Mic else Icons.Outlined.MicOff,
        active = settings.audioRecordingEnabled) { vm.setAudioRecording(!settings.audioRecordingEnabled) }

    // Berlaku untuk semua mode.
    val common = listOf(grid, toggle("GETAR", settings.hapticEnabled) { vm.setHaptic(it) },
        Tool("LAINNYA", Icons.Outlined.MoreHoriz, onClick = onMoreSettings))

    val stabilizers = buildList {
        add(stabilizer)
        add(toggle("EIS", settings.eisEnabled) { vm.setEis(it) })
        add(toggle("OIS", settings.oisEnabled) { vm.setOis(it) })
        add(toggle("WALKING", settings.walkingStabilizationEnabled) { vm.setWalkingStabilization(it) })
        if (settings.walkingStabilizationEnabled) add(slide("KUAT WALKING"))
        add(toggle("ANTI SHAKE", settings.antiShakeEnabled) { vm.setAntiShake(it) })
        if (settings.antiShakeEnabled) add(slide("KUAT SHAKE"))
    }

    // Pengolahan hasil foto, dipakai semua mode foto.
    val photo = buildList {
        add(Tool("UKURAN FOTO", Icons.Outlined.PhotoSizeSelectLarge,
            active = settings.photoSize.isNotBlank()) { vm.cyclePhotoSize() })
        add(toggle("SCAN OBJEK", settings.autoTrackEnabled) { vm.setAutoTrack(it) })
        add(Tool("BOKEH", Icons.Outlined.AutoAwesome, active = settings.aiBokehEnabled) { vm.setAiBokeh(!settings.aiBokehEnabled) })
        add(Tool("AI RES", Icons.Outlined.HighQuality,
            active = settings.superResolutionEnabled) { vm.setSuperResolution(!settings.superResolutionEnabled) })
        add(Tool("ULTRA HDR", Icons.Outlined.HdrOn,
            active = settings.hdrUltraEnabled) { vm.setHdrUltra(!settings.hdrUltraEnabled) })
        add(Tool("DEBLUR MOTION", Icons.Outlined.DirectionsRun,
            active = settings.motionDeblurEnabled) { vm.setMotionDeblur(!settings.motionDeblurEnabled) })
        add(Tool("SMOOTH", Icons.Outlined.Waves,
            active = settings.smoothEnabled) { vm.setSmooth(!settings.smoothEnabled) })
        if (settings.smoothEnabled) add(slide("KUAT SMOOTH"))
        if (settings.lutEnabled) add(slide("KUAT LUT"))
    }

    val videoTools = buildList {
        add(torch)
        add(resolution)
        if (settings.mode == CameraMode.CINEMATIC) {
            add(Tool("FPS", null, "24", enabled = false) {})
        } else {
            add(Tool("FPS", null, settings.videoFps.toString()) {
                vm.setVideoFps(when (settings.videoFps) { 24 -> 30; 30 -> 60; else -> 24 })
            })
        }
        add(Tool("BITRATE", null, "${settings.videoBitrate.mbps}M") {
            val all = VideoBitrate.entries
            vm.setVideoBitrate(all[(settings.videoBitrate.ordinal + 1) % all.size])
        })
        add(mic)
        add(toggle("SCAN OBJEK", settings.autoTrackEnabled) { vm.setAutoTrack(it) })
        add(exposure)
        addAll(stabilizers)
        add(toggle("10-BIT HDR", settings.hdr10BitVideoEnabled) { vm.set10BitHdrVideo(it) })
        add(toggle("LOG", settings.logProfileEnabled) { vm.setLogProfile(it) })
        if (settings.lutEnabled) add(slide("KUAT LUT"))
    }

    val basics = listOf(flash, exposure)

    val all = when (settings.mode) {
        CameraMode.VIDEO, CameraMode.CINEMATIC -> videoTools + common
        CameraMode.PORTRAIT -> basics + photo
        CameraMode.NIGHT -> basics + photo
        CameraMode.PRO -> listOf(
            toggle("PEAKING", settings.peakingEnabled) { vm.setPeaking(it) },
            toggle("ZEBRA", settings.zebraEnabled) { vm.setZebraEnabled(it) },
            timer, aspect, flash
        ) + photo
        else -> basics + photo
    }
    // Panel cepat foto: enam kontrol utama, tanpa tombol LUT mengambang/import.
    val keep = setOf("EXPOSURE", "BOKEH", "AI RES", "ULTRA HDR", "DEBLUR MOTION", "SMOOTH", "KUAT SMOOTH")
    // Tombol import LUT: satu-satunya sumber LUT (tidak ada LUT bawaan).
    val lutTools = if (settings.lutActive) listOf(slide("KUAT LUT"), slide("TAJAM LUT")) else emptyList()
    val zoomTools = listOf(slide("ZOOM MS"),
        Tool("KURVA", null, settings.zoomCurve.label) { vm.cycleZoomCurve() })
    val blurTools = if (settings.mode != CameraMode.PORTRAIT) emptyList() else listOf(
        Tool("GAYA BLUR", null, settings.blurStyle.label) { vm.cycleBlurStyle() },
        slide("KUAT BOKEH"), slide("TEPI"))
    return zoomTools + blurTools + all.filter { it.label in keep && it.label != "KUAT LUT" } + lutTools + toggle("BINGKAI", settings.glassFrameEnabled) { vm.setGlassFrame(it) } + slide("SPLASH") +
        Tool("LAINNYA", Icons.Outlined.MoreHoriz, onClick = onMoreSettings) + Tool("IMPORT LUT", Icons.Outlined.FileOpen) { onImportLut() }
}

/** Slider untuk tombol yang dipilih; null jika tidak ada. */
fun modeSlider(key: String?, s: CameraSettings, vm: SettingsViewModel): ToolSlider? = when (key) {
    "EXPOSURE" -> ToolSlider(key, s.exposureEv, -2f..2f) { vm.setExposureEv(it) }
    "KUAT WALKING" -> ToolSlider(key, s.walkingStabilizationIntensity) { vm.setWalkingStabilizationIntensity(it) }
    "KUAT SHAKE" -> ToolSlider(key, s.antiShakeIntensity) { vm.setAntiShakeIntensity(it) }
    "KUAT SMOOTH" -> ToolSlider(key, s.smoothIntensity) { vm.setSmoothIntensity(it) }
    "SHARPEN" -> ToolSlider(key, s.sharpeningAmount) { vm.setSharpening(it) }
    "TAJAM KAMERA" -> ToolSlider(key, s.cameraSharpness) { vm.setCameraSharpness(it) }
    "JERNIH" -> ToolSlider(key, s.clarityAmount) { vm.setClarity(it) }
    "KONTRAS" -> ToolSlider(key, s.contrastAmount, -1f..1f) { vm.setContrast(it) }
    "ZOOM MS" -> ToolSlider(key, s.zoomDurationMs, 100f..2000f) { vm.setZoomDuration(it) }
    "TEPI" -> ToolSlider(key, s.edgeSmoothness) { vm.setEdgeSmoothness(it) }
    "SPLASH" -> ToolSlider(key, s.splashSpeed, 0.5f..3f) { vm.setSplashSpeed(it) }
    "TAJAM LUT" -> ToolSlider(key, s.lutSharpness) { vm.setLutSharpness(it) }
    "KUAT LUT" -> ToolSlider(key, s.lutIntensity) { vm.setLutIntensity(it) }
    "KUAT BOKEH" -> ToolSlider(key, s.bokehStrength) { vm.setBokehStrength(it) }
    else -> null
}
