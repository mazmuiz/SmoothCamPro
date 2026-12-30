package com.fgcam.app.ui.screen

import androidx.compose.material.icons.outlined.Refresh
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.automirrored.filled.ArrowBack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.navigationBarsPadding
import com.fgcam.app.R
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.domain.model.NoiseLevel
import com.fgcam.app.domain.model.Preset
import com.fgcam.app.domain.model.VideoBitrate
import com.fgcam.app.ui.components.FeatureSliderTile
import com.fgcam.app.ui.components.FeatureTile
import com.fgcam.app.ui.components.GlassButton
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.components.SectionHeader
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamBackground
import com.fgcam.app.ui.theme.FgCamGlassBorder
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography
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
    // Device-motion parallax: subtle 3D tilt and a moving amber reflection.
    // Uses the rotation-vector sensor when available and unregisters when the panel leaves composition.
    val context = LocalContext.current
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val rotationSensor = remember(sensorManager) {
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }
    var sensorTiltX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var sensorTiltY by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    DisposableEffect(rotationSensor, sensorManager) {
        if (rotationSensor == null) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val orientation = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    sensorTiltX = (Math.toDegrees(orientation[2].toDouble()).toFloat() * 0.32f)
                        .coerceIn(-4.5f, 4.5f)
                    sensorTiltY = (Math.toDegrees(orientation[1].toDouble()).toFloat() * 0.32f)
                        .coerceIn(-4.5f, 4.5f)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(
                listener,
                rotationSensor,
                SensorManager.SENSOR_DELAY_GAME
            )
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    val animatedTiltX by animateFloatAsState(
        targetValue = sensorTiltX,
        animationSpec = tween(durationMillis = 120),
        label = "settingsParallaxX"
    )
    val animatedTiltY by animateFloatAsState(
        targetValue = sensorTiltY,
        animationSpec = tween(durationMillis = 120),
        label = "settingsParallaxY"
    )

    var customPresetName by remember { mutableStateOf("") }
    val fullWidth: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.76f)
            .graphicsLayer {
                // Restrained device-motion parallax; controls and camera logic are untouched.
                rotationX = animatedTiltY
                rotationY = -animatedTiltX
                cameraDistance = 28f * density
            }
            .liquidGlass(cornerRadius = 28.dp, activeGlow = true)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.liquidGlass(cornerRadius = 50.dp)) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigasi kembali",
                    tint = FgCamAccent
                )
            }
            Text(
                text = "PENGATURAN KAMERA",
                style = FgCamTypography.titleSmall,
                color = FgCamTextPrimary
            )
            IconButton(onClick = onResetSettings, modifier = Modifier.liquidGlass(cornerRadius = 50.dp)) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.Refresh,
                    contentDescription = "Reset pengaturan",
                    tint = FgCamAccent
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp)
        ) {
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Atur bingkai") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Grid",
                            description = "Garis bantu komposisi 3x3, 4x4, atau silang.",
                            status = settings.gridStyle.label,
                            active = settings.gridStyle != com.fgcam.app.domain.model.GridStyle.OFF,
                            onClick = onCycleGrid
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Bingkai kaca",
                            description = "Membungkus foto dengan bingkai kaca saat disimpan.",

                            status = if (settings.glassFrameEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.glassFrameEnabled,
                            onClick = { onToggleGlassFrame(!settings.glassFrameEnabled) }
                        )
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Saat memotret") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Timer",
                            description = "Tunda jepretan setelah tombol ditekan.",
                            status = settings.timerSeconds.label,
                            active = settings.timerSeconds != com.fgcam.app.domain.model.TimerSeconds.OFF,
                            onClick = onCycleTimer
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    FeatureTile(
                        title = "RAW / DNG",
                        description = if (rawCaptureSupported) "Simpan data sensor mentah DNG untuk editing. Pemrosesan JPEG tidak diterapkan." else "Kamera ini tidak menyediakan output RAW_SENSOR.",
                        status = when {
                            !rawCaptureSupported -> "TIDAK DIDUKUNG"
                            settings.rawCaptureEnabled -> "RAW AKTIF"
                            else -> "JPEG NORMAL"
                        },
                        active = settings.rawCaptureEnabled && rawCaptureSupported,
                        onClick = { if (rawCaptureSupported || settings.rawCaptureEnabled) onToggleRawCapture(!settings.rawCaptureEnabled) }
                    )
                }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Foto Live",
                            description = "Simpan video singkat pendamping foto.",
                            status = if (settings.liveEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.liveEnabled,
                            onClick = { onToggleLive(!settings.liveEnabled) }
                        )
                    }
            }
            if (settings.liveEnabled) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.fgcam.app.domain.model.LIVE_DURATION_OPTIONS.forEach { sec ->
                            val selected = settings.liveSeconds == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Color(0x40FFFFFF) else Color(0x14FFFFFF))
                                    .clickable { onSetLiveSeconds(sec) }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$sec d",
                                    color = if (selected) Color.White else Color(0xFFAAA8A1),
                                    fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Getaran tombol",
                            description = "Getaran halus saat shutter ditekan.",
                            status = if (settings.hapticEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.hapticEnabled,
                            onClick = { onToggleHaptic(!settings.hapticEnabled) }
                        )
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Stabilisasi") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().liquidGlass(cornerRadius = 20.dp, activeGlow = false).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pilih karakter stabilisasi sesuai gerakan dan kemampuan perangkat.",
                                style = FgCamTypography.labelSmall,
                                color = FgCamTextSecondary
                            )
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val current = com.fgcam.app.domain.model.StabilizationMode.detect(settings)
                                com.fgcam.app.domain.model.StabilizationMode.values().forEach { mode ->
                                    GlassButton(text = mode.label, active = current == mode, onClick = { onSetStabilization(mode) })
                                }
                            }
                        }
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Stabilizer EIS",
                            description = "Stabilisasi digital untuk mengurangi guncangan.",
                            status = if (settings.eisEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.eisEnabled,
                            onClick = { onToggleEis(!settings.eisEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Stabilizer OIS",
                            description = "Stabilisasi optik jika lensa mendukung.",
                            status = if (settings.oisEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.oisEnabled,
                            onClick = { onToggleOis(!settings.oisEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Walking Stabilization",
                            description = "Meredam guncangan saat berjalan.",
                            status = if (settings.walkingStabilizationEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.walkingStabilizationEnabled,
                            onClick = { onToggleWalkStab(!settings.walkingStabilizationEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Anti-Shake",
                            description = "Mengurangi getaran tangan saat memotret.",
                            status = if (settings.antiShakeEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.antiShakeEnabled,
                            onClick = { onToggleAntiShake(!settings.antiShakeEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Walking Stabilizer Intensity",
                            hint = "Kekuatan peredaman saat berjalan.",
                            valueText = "${(settings.walkingStabilizationIntensity * 100).roundToInt()}%",
                            value = settings.walkingStabilizationIntensity,
                            onValueChange = onWalkStabIntensityChange
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Anti-Shake Intensity",
                            hint = "Kekuatan pengurangan getaran tangan.",
                            valueText = "${(settings.antiShakeIntensity * 100).roundToInt()}%",
                            value = settings.antiShakeIntensity,
                            onValueChange = onAntiShakeIntensityChange
                        )
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Video") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Resolusi video",
                            description = "Kualitas video sesuai dukungan perangkat.",
                            status = settings.videoResolution.label,
                            active = true,
                            onClick = onCycleVideoResolution
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Rekam audio",
                            description = "Rekam suara bersama video.",
                            status = if (settings.audioRecordingEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.audioRecordingEnabled,
                            onClick = { onToggleAudio(!settings.audioRecordingEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "10-bit HDR Video",
                            description = "Video 10-bit HDR: warna lebih luas, file lebih besar.",

                            status = if (settings.hdr10BitVideoEnabled) "10-BIT HDR" else "8-BIT",
                            active = settings.hdr10BitVideoEnabled,
                            onClick = { onToggle10BitHdr(!settings.hdr10BitVideoEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "LOG Profile",
                            description = "Profil LOG untuk diedit: gambar datar, tone lebih fleksibel.",

                            status = if (settings.logProfileEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.logProfileEnabled,
                            onClick = { onToggleLog(!settings.logProfileEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().liquidGlass(cornerRadius = 20.dp, activeGlow = false).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Frame per detik", style = FgCamTypography.labelMedium, color = FgCamTextPrimary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(cornerRadius = 18.dp)
                                    .padding(5.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(24, 30, 60).forEach { fps ->
                                    GlassButton(
                                        text = "$fps FPS",
                                        active = settings.videoFps == fps,
                                        onClick = { onSetVideoFps(fps) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Bitrate video: makin tinggi makin tajam, tapi file makin besar.",
                            style = FgCamTypography.labelSmall,
                            color = FgCamTextSecondary
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoBitrate.entries.forEach { br ->
                                GlassButton(
                                    text = "${br.mbps}M (~${br.estimatedMbPerMinute}MB/m)",
                                    active = settings.videoBitrate == br,
                                    onClick = { onBitrateChange(br) }
                                )
                            }
                        }
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Fokus dan cahaya") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Peaking fokus",
                            description = "Menandai tepi tajam untuk fokus manual.",
                            status = if (settings.peakingEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.peakingEnabled,
                            onClick = { onTogglePeaking(!settings.peakingEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "HDR Ultra",
                            description = "Menggabungkan beberapa exposure untuk detail area terang dan gelap.",
                            status = if (settings.hdrUltraEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.hdrUltraEnabled,
                            onClick = { onToggleHdrUltra(!settings.hdrUltraEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Motion Deblur AI",
                            description = "Mengurangi blur gerak memakai model NTIRE 2020. Foto asli dipakai jika gagal.",
                            status = if (settings.motionDeblurEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.motionDeblurEnabled,
                            onClick = { onToggleMotionDeblur(!settings.motionDeblurEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Super Resolution 2x",
                            description = "Pembesaran 2x memakai model ABPN, maksimal 24 MP. Proses lebih lama.",
                            status = if (settings.superResolutionEnabled) "AKTIF" else "NONAKTIF",
                            active = settings.superResolutionEnabled,
                            onClick = { onToggleSuperResolution(!settings.superResolutionEnabled) }
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Kompensasi EV",
                            hint = "Membuat gambar lebih terang (+) atau lebih gelap (−).",
                            valueText = String.format("%+.1f EV", settings.exposureEv),
                            value = settings.exposureEv,
                            valueRange = -2f..2f,
                            onValueChange = onSetExposureEv
                        )
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Hasil foto") }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val lookName = when (settings.lookProfileId) {
                        "leica_authentic" -> "Leica Authentic · GoCam"
                        "leica_vibrant" -> "Leica Vibrant · GoCam"
                        "pixel_natural" -> "Pixel Natural · GoCam"
                        "pixel_hdr" -> "Pixel HDR · GoCam"
                        "cinematic" -> "Cinematic"
                        "night_pro" -> "Night Pro"
                        "portrait_natural" -> "Portrait Natural"
                        "professional_neutral" -> "Professional Neutral"
                        else -> "Natural"
                    }
                    FeatureTile(
                        title = "Profil warna & pemrosesan",
                        description = "Ketuk untuk mengganti profil. Parameter dipakai oleh pipeline foto dan tersimpan otomatis. Profil Leica/Pixel adalah simulasi GoCam, bukan file OEM.",
                        status = lookName,
                        active = settings.lookProfileId != "natural",
                        onClick = onCycleLookProfile
                    )
                }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Resolusi foto",
                            description = "Ukuran JPEG kamera belakang.",
                            status = if (settings.photoSize.isBlank()) "OTOMATIS" else settings.photoSize.replace("x", " × "),
                            active = settings.photoSize.isNotBlank(),
                            onClick = onCyclePhotoSize
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Natural Skin Tone",
                            description = "Koreksi warna kulit ringan dan selektif; tekstur asli tetap dipertahankan.",
                            active = settings.naturalSkinToneEnabled,
                            onClick = { onToggleNaturalSkinTone(!settings.naturalSkinToneEnabled) },
                            status = if (settings.naturalSkinToneEnabled) "AKTIF" else "NONAKTIF"
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Full Smooth",
                            description = "Menghaluskan noise/tekstur secara ringan pada foto tersimpan sambil menjaga tepi. Tidak mengubah preview langsung.",
                            active = settings.smoothEnabled,
                            onClick = { onToggleSmooth(!settings.smoothEnabled) },
                            status = if (settings.smoothEnabled) "AKTIF" else "NONAKTIF"
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        val modelReady = com.fgcam.app.processing.DepthBokeh.isAvailable()
                        FeatureTile(
                            title = "Bokeh AI (latar buram)",
                            description = if (modelReady) {
                                "Peta kedalaman AI dipakai saat foto disimpan. Kamera juga dapat memakai Bokeh bawaan perangkat jika didukung."
                            } else {
                                "Model depth AI belum disertakan; saat perangkat mendukung, gunakan efek Bokeh bawaan CameraX sebagai fallback."
                            },
                            active = settings.aiBokehEnabled,
                            onClick = { onToggleAiBokeh(!settings.aiBokehEnabled) },
                            status = if (settings.aiBokehEnabled) {
                                if (modelReady) "AI AKTIF" else "AKTIF · FALLBACK PERANGKAT"
                            } else "NONAKTIF"
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Smooth Intensity",
                            hint = "Atur kelembutan seluruh foto. Nilai tinggi memberi efek lebih kuat.",
                            valueText = "${(settings.smoothIntensity * 100).roundToInt()}%",
                            value = settings.smoothIntensity,
                            onValueChange = onSmoothIntensityChange
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Kekuatan Bokeh",
                            valueText = "${(settings.bokehStrength * 100).roundToInt()}%",
                            value = settings.bokehStrength,
                            onValueChange = onBokehStrength,
                            hint = "Seberapa buram latar di luar objek fokus."
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Adaptive Sharpening",
                            hint = "Menajamkan tepi. Terlalu tinggi bisa muncul halo.",
                            valueText = "${(settings.sharpeningAmount * 100).roundToInt()}%",
                            value = settings.sharpeningAmount,
                            onValueChange = onSharpeningChange
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Ketajaman Camera",
                            hint = "Ketajaman tambahan yang digabung dengan sharpening untuk memperjelas tepi objek.",
                            valueText = "${(settings.cameraSharpness * 100).roundToInt()}%",
                            value = settings.cameraSharpness,
                            onValueChange = onCameraSharpnessChange
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Kejernihan",
                            valueText = "${(settings.clarityAmount * 100).roundToInt()}%",
                            value = settings.clarityAmount,
                            onValueChange = onClarityChange,
                            hint = "Kontras lokal: detail sedang tampak lebih jelas tanpa halo kuat."
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "Kontras",
                            valueText = "${(settings.contrastAmount * 100).roundToInt()}%",
                            value = settings.contrastAmount,
                            valueRange = -1f..1f,
                            onValueChange = onContrastChange,
                            hint = "Selisih terang dan gelap. Naikkan untuk lebih tegas, turunkan untuk lebih datar."
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Noise reduction: meredam bintik, tapi detail ikut berkurang.",
                            style = FgCamTypography.labelSmall,
                            color = FgCamTextSecondary
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NoiseLevel.entries.forEach { level ->
                                GlassButton(
                                    text = "NR ${level.label}",
                                    active = settings.noiseReduction == level,
                                    onClick = { onNoiseReductionChange(level) }
                                )
                            }
                        }
                    }
            }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Warna (LUT)") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Tambah file LUT .cube sendiri untuk gaya warna kustom.",
                            style = FgCamTypography.labelSmall,
                            color = FgCamTextSecondary
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        GlassButton(
                            text = "IMPORT .CUBE LUT",
                            active = false,
                            onClick = onRequestImportLut
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureSliderTile(
                            label = "LUT Intensity",
                            hint = "Seberapa kuat gaya warna LUT diterapkan.",
                            valueText = "${(settings.lutIntensity * 100).roundToInt()}%",
                            value = settings.lutIntensity,
                            onValueChange = onLutIntensityChange
                        )
                    }
            }
            gridItems(items = luts, key = { it.id }) { lut ->
                        FeatureTile(
                            title = "${lut.name} (${lut.cubeSize}³)",
                            description = "Gaya warna yang diterapkan ke gambar.",

                            status = if (lut.isBuiltIn) "BAWAAN" else "KUSTOM",
                            active = settings.activeLutId == lut.id && settings.lutEnabled,
                            onClick = { onSelectLut(lut) }
                        )
                    }
            item(span = fullWidth) {
                Box(modifier = Modifier.fillMaxWidth()) { SectionHeader(text = "Preset") }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Simpan pengaturan saat ini sebagai preset baru.",
                            style = FgCamTypography.labelSmall,
                            color = FgCamTextSecondary
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customPresetName,
                                onValueChange = { customPresetName = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Nama Preset", style = FgCamTypography.labelSmall) },
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedBorderColor = FgCamGlassBorder,
                                    unfocusedBorderColor = FgCamGlassBorder,
                                    focusedLabelColor = FgCamAccent,
                                    unfocusedLabelColor = FgCamTextSecondary,
                                    focusedTextColor = FgCamTextPrimary,
                                    unfocusedTextColor = FgCamTextPrimary
                                )
                            )
                            GlassButton(
                                text = "Simpan",
                                active = true,
                                onClick = {
                                    onSaveCustomPreset(customPresetName.ifBlank { "Custom" })
                                    customPresetName = ""
                                }
                            )
                        }
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Gaya iPhone (netral)",
                            description = "Warna lebih natural, detail lembut",
                            active = false,
                            onClick = onApplyLook
                        )
                    }
            }
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                        FeatureTile(
                            title = "Profil perangkat",
                            description = "Sesuaikan default untuk HP ini",
                            active = false,
                            onClick = onApplyDeviceProfile
                        )
                    }
            }
            presets.forEach { preset ->
                        item {
                Box(modifier = Modifier.fillMaxWidth()) {
                            FeatureTile(
                                title = "${preset.name}${if (preset.isBuiltIn) "" else " [CUSTOM]"}",
                                description = "Ganti pengaturan ke kombinasi preset ini.",
                                active = false,
                                onClick = { onApplyPreset(preset) }
                            )
                        }
            }
                    }
        }
    }
}
