package com.fgcam.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.domain.model.NoiseLevel
import com.fgcam.app.domain.model.Preset
import com.fgcam.app.domain.model.VideoBitrate
import com.fgcam.app.ui.ios.*
import kotlin.math.roundToInt

@Composable
fun SettingsPanel(
    settings: CameraSettings,
    luts: List<Lut>,
    presets: List<Preset>,
    onClose: () -> Unit,
    onToggleHdrUltra: (Boolean) -> Unit,
    onToggleMotionDeblur: (Boolean) -> Unit,
    onToggleSuperResolution: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onCycleGrid: () -> Unit,
    onCycleVideoResolution: () -> Unit,
    onCycleTimer: () -> Unit,
    onCyclePhotoSize: () -> Unit,
    onToggleRawCapture: (Boolean) -> Unit,
    rawCaptureSupported: Boolean,
    onToggleAudio: (Boolean) -> Unit,
    onToggleEis: (Boolean) -> Unit,
    onToggleOis: (Boolean) -> Unit,
    onSharpeningChange: (Float) -> Unit,
    onCameraSharpnessChange: (Float) -> Unit,
    onNoiseReductionChange: (NoiseLevel) -> Unit,
    onToggleWalkStab: (Boolean) -> Unit,
    onWalkStabIntensityChange: (Float) -> Unit,
    onToggleAntiShake: (Boolean) -> Unit,
    onAntiShakeIntensityChange: (Float) -> Unit,
    onBitrateChange: (VideoBitrate) -> Unit,
    onToggle10BitHdr: (Boolean) -> Unit,
    onToggleLog: (Boolean) -> Unit,
    onToggleGlassFrame: (Boolean) -> Unit,
    onTogglePeaking: (Boolean) -> Unit,
    onSetVideoFps: (Int) -> Unit,
    onSetExposureEv: (Float) -> Unit,
    onApplyLook: () -> Unit,
    onCycleLookProfile: () -> Unit,
    onClarityChange: (Float) -> Unit,
    onToggleSmooth: (Boolean) -> Unit,
    onToggleNaturalSkinTone: (Boolean) -> Unit,
    onSmoothIntensityChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onToggleLive: (Boolean) -> Unit,
    onSetLiveSeconds: (Int) -> Unit,
    onResetSettings: () -> Unit,
    onToggleAiBokeh: (Boolean) -> Unit,
    onBokehStrength: (Float) -> Unit,
    onSetStabilization: (com.fgcam.app.domain.model.StabilizationMode) -> Unit,
    onApplyDeviceProfile: () -> Unit,
    onSelectLut: (Lut) -> Unit,
    onLutIntensityChange: (Float) -> Unit,
    onRequestImportLut: () -> Unit,
    onApplyPreset: (Preset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var page by remember { mutableStateOf(SettingsPage.ROOT) }
    var presetName by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    BackHandler(enabled = page != SettingsPage.ROOT) { page = SettingsPage.ROOT }

    if (confirmReset) {
        IosAlert(
            title = "Reset Pengaturan?",
            message = "Semua pengaturan kamera kembali ke awal.",
            confirm = "Reset",
            onConfirm = { confirmReset = false; onResetSettings() },
            onDismiss = { confirmReset = false }
        )
    }

    Column(
        modifier.fillMaxSize().background(IosColor.Black)
            // Menahan sentuhan agar tidak tembus ke layar kamera di bawahnya.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val dir = if (targetState == SettingsPage.ROOT) -1 else 1
                slideInHorizontally(tween(280)) { it * dir } togetherWith slideOutHorizontally(tween(280)) { -it * dir / 3 }
            },
            label = "settingsNav"
        ) { current ->
            Column(Modifier.fillMaxSize().background(IosColor.Black)) {
                val root = current == SettingsPage.ROOT
                IosNavBar(
                    title = if (root) "" else current.title,
                    backLabel = if (root) "Kamera" else "Pengaturan",
                    onBack = { if (root) onClose() else page = SettingsPage.ROOT }
                )
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    when (current) {
                        SettingsPage.ROOT -> {
                            IosLargeTitle("Pengaturan")
                            IosGroup {
                                val pages = SettingsPage.entries.drop(1)
                                pages.forEachIndexed { i, p ->
                                    IosRow(p.title, separator = i < pages.lastIndex, value = "›", onClick = { page = p })
                                }
                            }
                            IosGroup {
                                IosRow("Reset Pengaturan", separator = false, onClick = { confirmReset = true })
                            }
                        }

                        SettingsPage.CAPTURE -> {
                            IosGroup("Komposisi") {
                                CycleRow("Grid", settings.gridStyle.label, onCycleGrid)
                                IosSwitchRow("Bingkai Kaca", settings.glassFrameEnabled, onToggleGlassFrame, separator = false)
                            }
                            IosGroup("Saat memotret") {
                                CycleRow("Timer", settings.timerSeconds.label, onCycleTimer)
                                CycleRow("Resolusi Foto", settings.photoSize.ifBlank { "Otomatis" }.replace("x", " × "), onCyclePhotoSize)
                                IosSwitchRow(
                                    "RAW / DNG", settings.rawCaptureEnabled && rawCaptureSupported, { onToggleRawCapture(it) },
                                    subtitle = if (rawCaptureSupported) "Tanpa pemrosesan JPEG" else "Tidak didukung kamera ini",
                                    enabled = rawCaptureSupported
                                )
                                IosSwitchRow("Getaran Tombol", settings.hapticEnabled, onToggleHaptic)
                                IosSwitchRow("Foto Live", settings.liveEnabled, onToggleLive, separator = settings.liveEnabled)
                                if (settings.liveEnabled) {
                                    IosSegmented(
                                        com.fgcam.app.domain.model.LIVE_DURATION_OPTIONS.toList(), settings.liveSeconds,
                                        { "$it dtk" }, { onSetLiveSeconds(it) }, Modifier.padding(12.dp)
                                    )
                                }
                            }
                            IosGroup("Fokus dan cahaya") {
                                IosSwitchRow("Peaking Fokus", settings.peakingEnabled, onTogglePeaking)
                                IosSliderRow("Kompensasi EV", "%+.1f".format(settings.exposureEv), settings.exposureEv, onSetExposureEv, -2f..2f, separator = false)
                            }
                        }

                        SettingsPage.VIDEO -> {
                            IosGroup {
                                CycleRow("Resolusi Video", settings.videoResolution.label, onCycleVideoResolution)
                                IosSwitchRow("Rekam Audio", settings.audioRecordingEnabled, onToggleAudio)
                                IosSwitchRow("Video HDR 10-bit", settings.hdr10BitVideoEnabled, onToggle10BitHdr)
                                IosSwitchRow("Profil LOG", settings.logProfileEnabled, onToggleLog, separator = false)
                            }
                            IosGroup("Frame per detik") {
                                IosSegmented(listOf(24, 30, 60), settings.videoFps, { "$it fps" }, onSetVideoFps, Modifier.padding(12.dp))
                            }
                            IosGroup("Bitrate", "Makin tinggi makin tajam, tetapi file makin besar.") {
                                val all = VideoBitrate.entries
                                all.forEachIndexed { i, br ->
                                    CheckRow("${br.mbps} Mbps", "${br.estimatedMbPerMinute} MB/menit", settings.videoBitrate == br, i < all.lastIndex) { onBitrateChange(br) }
                                }
                            }
                        }

                        SettingsPage.STABILIZATION -> {
                            IosGroup("Mode") {
                                val modes = com.fgcam.app.domain.model.StabilizationMode.values()
                                val active = com.fgcam.app.domain.model.StabilizationMode.detect(settings)
                                modes.forEachIndexed { i, m ->
                                    CheckRow(m.label, null, active == m, i < modes.lastIndex) { onSetStabilization(m) }
                                }
                            }
                            IosGroup {
                                IosSwitchRow("EIS", settings.eisEnabled, onToggleEis, subtitle = "Stabilisasi digital")
                                IosSwitchRow("OIS", settings.oisEnabled, onToggleOis, subtitle = "Jika lensa mendukung")
                                IosSwitchRow("Walking Stabilization", settings.walkingStabilizationEnabled, onToggleWalkStab)
                                IosSliderRow("Kekuatan Walking", percent(settings.walkingStabilizationIntensity), settings.walkingStabilizationIntensity, onWalkStabIntensityChange)
                                IosSwitchRow("Anti-Shake", settings.antiShakeEnabled, onToggleAntiShake)
                                IosSliderRow("Kekuatan Anti-Shake", percent(settings.antiShakeIntensity), settings.antiShakeIntensity, onAntiShakeIntensityChange, separator = false)
                            }
                        }

                        SettingsPage.PROCESSING -> {
                            IosGroup("Profil") {
                                CycleRow("Profil Warna", lookName(settings.lookProfileId), onCycleLookProfile)
                                IosRow("Gaya iPhone (netral)", "Warna natural, detail lembut", onClick = onApplyLook)
                                IosRow("Profil Perangkat", "Sesuaikan default untuk HP ini", separator = false, onClick = onApplyDeviceProfile)
                            }
                            IosGroup("Komputasi") {
                                IosSwitchRow("HDR Ultra", settings.hdrUltraEnabled, onToggleHdrUltra)
                                IosSwitchRow("Motion Deblur AI", settings.motionDeblurEnabled, onToggleMotionDeblur)
                                IosSwitchRow("Super Resolution 2x", settings.superResolutionEnabled, onToggleSuperResolution, subtitle = "Maksimal 24 MP, lebih lama")
                                IosSwitchRow("Natural Skin Tone", settings.naturalSkinToneEnabled, onToggleNaturalSkinTone)
                                IosSwitchRow("Full Smooth", settings.smoothEnabled, onToggleSmooth, subtitle = "Diterapkan pada foto tersimpan")
                                IosSliderRow("Smooth", percent(settings.smoothIntensity), settings.smoothIntensity, onSmoothIntensityChange)
                                IosSwitchRow(
                                    "Bokeh AI", settings.aiBokehEnabled, onToggleAiBokeh,
                                    subtitle = if (com.fgcam.app.processing.DepthBokeh.isAvailable()) "Peta kedalaman AI" else "Memakai bokeh perangkat bila didukung"
                                )
                                IosSliderRow("Kekuatan Bokeh", percent(settings.bokehStrength), settings.bokehStrength, onBokehStrength, separator = false)
                            }
                            IosGroup("Detail") {
                                IosSliderRow("Adaptive Sharpening", percent(settings.sharpeningAmount), settings.sharpeningAmount, onSharpeningChange)
                                IosSliderRow("Ketajaman Kamera", percent(settings.cameraSharpness), settings.cameraSharpness, onCameraSharpnessChange)
                                IosSliderRow("Kejernihan", percent(settings.clarityAmount), settings.clarityAmount, onClarityChange)
                                IosSliderRow("Kontras", percent(settings.contrastAmount), settings.contrastAmount, onContrastChange, -1f..1f, separator = false)
                            }
                            IosGroup("Noise reduction", "Meredam bintik, tetapi detail ikut berkurang.") {
                                IosSegmented(NoiseLevel.entries.toList(), settings.noiseReduction, { it.label }, onNoiseReductionChange, Modifier.padding(12.dp))
                            }
                        }

                        SettingsPage.LUT -> {
                            IosGroup(footer = "Tambah file LUT .cube sendiri untuk gaya warna kustom.") {
                                IosRow("Impor LUT .cube", onClick = onRequestImportLut)
                                IosSliderRow("Intensitas LUT", percent(settings.lutIntensity), settings.lutIntensity, onLutIntensityChange, separator = false)
                            }
                            if (luts.isNotEmpty()) IosGroup("LUT") {
                                luts.forEachIndexed { i, lut ->
                                    CheckRow(
                                        "${lut.name} (${lut.cubeSize}³)", if (lut.isBuiltIn) "Bawaan" else "Kustom",
                                        settings.activeLutId == lut.id && settings.lutEnabled, i < luts.lastIndex
                                    ) { onSelectLut(lut) }
                                }
                            }
                        }

                        SettingsPage.PRESET -> {
                            IosGroup("Preset baru") {
                                Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
                                    IosTextField(presetName, { presetName = it }, "Nama preset", Modifier.weight(1f))
                                }
                                IosSeparator()
                                IosRow("Simpan Pengaturan Saat Ini", separator = false, onClick = {
                                    onSaveCustomPreset(presetName.ifBlank { "Custom" })
                                    presetName = ""
                                })
                            }
                            if (presets.isNotEmpty()) IosGroup("Preset") {
                                presets.forEachIndexed { i, preset ->
                                    IosRow(
                                        preset.name, value = if (preset.isBuiltIn) null else "Kustom",
                                        separator = i < presets.lastIndex, onClick = { onApplyPreset(preset) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class SettingsPage(val title: String) {
    ROOT("Pengaturan"),
    CAPTURE("Kamera & Foto"),
    VIDEO("Video"),
    STABILIZATION("Stabilisasi"),
    PROCESSING("Hasil Foto"),
    LUT("Warna (LUT)"),
    PRESET("Preset")
}

/** Baris yang berganti ke nilai berikutnya saat diketuk. */
@Composable
private fun CycleRow(title: String, value: String, onCycle: () -> Unit) {
    IosRow(title, value = "$value  ⇅", onClick = onCycle)
}

@Composable
private fun CheckRow(title: String, subtitle: String?, checked: Boolean, separator: Boolean, onClick: () -> Unit) {
    IosRow(title, subtitle, value = if (checked) "✓" else null, separator = separator, onClick = onClick)
}

private fun percent(value: Float) = "${(value * 100).roundToInt()}%"

private fun lookName(id: String) = when (id) {
    "leica_authentic" -> "Leica Authentic"
    "leica_vibrant" -> "Leica Vibrant"
    "pixel_natural" -> "Pixel Natural"
    "pixel_hdr" -> "Pixel HDR"
    "cinematic" -> "Cinematic"
    "night_pro" -> "Night Pro"
    "portrait_natural" -> "Portrait Natural"
    "professional_neutral" -> "Professional Neutral"
    else -> "Natural"
}
