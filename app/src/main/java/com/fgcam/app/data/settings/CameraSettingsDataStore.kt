package com.fgcam.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fgcam.app.domain.model.AspectRatioMode
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.FlashMode
import com.fgcam.app.domain.model.NoiseLevel
import com.fgcam.app.domain.model.GridStyle
import com.fgcam.app.domain.model.VideoResolution
import com.fgcam.app.domain.model.TimerSeconds
import com.fgcam.app.domain.model.VideoBitrate
import com.fgcam.app.domain.model.LookProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

private val Context.fgCamDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fgcam_prefs"
)

class CameraSettingsDataStore(private val context: Context) {

    private val mutex = Mutex()

    private object Keys {
        val MODE = stringPreferencesKey("mode")
        val LOOK_PROFILE_ID = stringPreferencesKey("look_profile_id")
        val HDR_ULTRA = booleanPreferencesKey("hdr_ultra")
        val MOTION_DEBLUR = booleanPreferencesKey("motion_deblur")
        val SUPER_RES = booleanPreferencesKey("super_res")
        val AUTO_TRACK = booleanPreferencesKey("auto_track")
        val EIS = booleanPreferencesKey("eis")
        val OIS = booleanPreferencesKey("ois")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val FLASH = stringPreferencesKey("flash")
        val TIMER = intPreferencesKey("timer")
        val ZOOM = floatPreferencesKey("zoom")
        val SHARPENING = floatPreferencesKey("sharpening")
        val CAMERA_SHARPNESS = floatPreferencesKey("camera_sharpness")
        val NOISE_REDUCTION = stringPreferencesKey("noise_reduction_v6")
        val ACTIVE_LUT_ID = longPreferencesKey("active_lut_id")
        val LUT_ENABLED = booleanPreferencesKey("lut_enabled")
        val LUT_INTENSITY = floatPreferencesKey("lut_intensity")
        val NATURAL_SKIN_TONE = booleanPreferencesKey("natural_skin_tone")
        val SMOOTH_ENABLED = booleanPreferencesKey("smooth_enabled_v6")
        val SMOOTH_INTENSITY = floatPreferencesKey("smooth_intensity")
        val WALK_STAB = booleanPreferencesKey("walk_stab")
        val WALK_STAB_INTENSITY = floatPreferencesKey("walk_stab_intensity")
        val ANTI_SHAKE = booleanPreferencesKey("anti_shake")
        val ANTI_SHAKE_INTENSITY = floatPreferencesKey("anti_shake_intensity")
        val HORIZON_LEVEL = booleanPreferencesKey("horizon_level")
        val ZEBRA = booleanPreferencesKey("zebra")
        val GRID_STYLE = stringPreferencesKey("grid_style")
        val VIDEO_RES = stringPreferencesKey("video_res")
        val PHOTO_SIZE = stringPreferencesKey("photo_size")
        val RAW_CAPTURE = booleanPreferencesKey("raw_capture")
        val VIDEO_BITRATE = stringPreferencesKey("video_bitrate_v6")
        val HDR_10BIT = booleanPreferencesKey("hdr_10bit")
        val LOG_PROFILE = booleanPreferencesKey("log_profile")
        val HAPTIC = booleanPreferencesKey("haptic")
        val AUDIO_REC = booleanPreferencesKey("audio_rec")
        val GLASS_FRAME = booleanPreferencesKey("glass_frame")
        val PEAKING = booleanPreferencesKey("peaking")
        val VIDEO_FPS = intPreferencesKey("video_fps")
        val EXPOSURE_EV = floatPreferencesKey("exposure_ev")
        val CLARITY = floatPreferencesKey("clarity")
        val CONTRAST = floatPreferencesKey("contrast")
        val BRIGHTNESS = floatPreferencesKey("brightness")
        val SPLASH_SPEED = floatPreferencesKey("splash_speed")
        val ZOOM_MS = floatPreferencesKey("zoom_ms")
        val ZOOM_CURVE = floatPreferencesKey("zoom_curve")
        val BLUR_STYLE = floatPreferencesKey("blur_style")
        val EDGE_SMOOTH = floatPreferencesKey("edge_smooth")
        val LUT_SHARPNESS = floatPreferencesKey("lut_sharpness")
        val LIVE = booleanPreferencesKey("live")
        val LIVE_SECONDS = intPreferencesKey("live_seconds")
        val AI_BOKEH = booleanPreferencesKey("ai_bokeh")
        val BOKEH_STRENGTH = floatPreferencesKey("bokeh_strength")
        val PRO_ISO = intPreferencesKey("pro_iso")
        val PRO_SHUTTER_NS = longPreferencesKey("pro_shutter_ns")
        val PRO_WB_K = intPreferencesKey("pro_wb_k")
        val PRO_FOCUS = floatPreferencesKey("pro_focus")
        val THERMAL_THROTTLED = booleanPreferencesKey("thermal_throttled")
        val HYBRID_PROFILE_VERSION = intPreferencesKey("hybrid_profile_version")
    }

    val settingsFlow: Flow<CameraSettings> = flow {
        ensureHybridProfile()
        emitAll(context.fgCamDataStore.data.map { prefs -> readCurrent(prefs) })
    }

    private suspend fun ensureHybridProfile() {
        mutex.withLock {
            context.fgCamDataStore.edit { prefs ->
                if ((prefs[Keys.HYBRID_PROFILE_VERSION] ?: 0) < 1) {
                    val upgraded = LookProfile.hybrid(readCurrent(prefs))
                    writeSettings(prefs, upgraded)
                    prefs[Keys.HYBRID_PROFILE_VERSION] = 1
                }
            }
        }
    }

    /** Kembalikan semua pengaturan kamera ke nilai default. Preset (Room) tidak ikut terhapus. */
    suspend fun resetToDefaults() {
        mutex.withLock {
            context.fgCamDataStore.edit { prefs -> writeSettings(prefs, CameraSettings()) }
        }
    }

    suspend fun update(transform: (CameraSettings) -> CameraSettings) {
        ensureHybridProfile()
        mutex.withLock {
            context.fgCamDataStore.edit { prefs ->
                val current = readCurrent(prefs)
                val updated = transform(current)
                writeSettings(prefs, updated)
                Timber.v("Settings updated: mode=%s, zoom=%.2f", updated.mode, updated.zoomRatio)
            }
        }
    }

    suspend fun applyAtomicSettings(newSettings: CameraSettings) {
        ensureHybridProfile()
        mutex.withLock {
            context.fgCamDataStore.edit { prefs ->
                writeSettings(prefs, newSettings)
            }
        }
    }

    /** Simpan pengaturan slot lama, pulihkan slot baru, dalam satu transaksi. */
    suspend fun switchMode(mode: CameraMode, live: Boolean) {
        ensureHybridProfile()
        mutex.withLock {
            context.fgCamDataStore.edit { prefs ->
                val current = readCurrent(prefs)
                val from = if (current.liveEnabled) "LIVE" else current.mode.name
                val to = if (live) "LIVE" else mode.name
                if (from != to) {
                    listOf(
                        Keys.ASPECT_RATIO, Keys.FLASH, Keys.TIMER, Keys.EXPOSURE_EV, Keys.GRID_STYLE,
                        Keys.VIDEO_RES, Keys.VIDEO_FPS, Keys.AUDIO_REC, Keys.EIS, Keys.OIS,
                        Keys.HDR_ULTRA, Keys.ACTIVE_LUT_ID, Keys.LUT_ENABLED
                    ).forEach { swap(prefs, it, from, to) }
                }
                prefs[Keys.MODE] = mode.name
                prefs[Keys.LIVE] = live
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> swap(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: androidx.datastore.preferences.core.Preferences.Key<T>,
        from: String,
        to: String
    ) {
        fun slot(mode: String) = stringPreferencesKey("$mode:${key.name}")
            as androidx.datastore.preferences.core.Preferences.Key<T>
        val old = prefs[key]
        if (old != null) prefs[slot(from)] = old else prefs.remove(slot(from))
        val new = prefs[slot(to)]
        if (new != null) prefs[key] = new else prefs.remove(key)
    }

    private fun readCurrent(prefs: androidx.datastore.preferences.core.Preferences): CameraSettings {
        val mode = prefs[Keys.MODE]?.let { runCatching { CameraMode.valueOf(it) }.getOrNull() }
            ?: CameraMode.FOTO
        val aspectRatio = prefs[Keys.ASPECT_RATIO]?.let {
            runCatching { AspectRatioMode.valueOf(it) }.getOrNull()
        } ?: AspectRatioMode.RATIO_4_3
        val flash = prefs[Keys.FLASH]?.let {
            runCatching { FlashMode.valueOf(it) }.getOrNull()
        } ?: FlashMode.OFF
        val timer = TimerSeconds.entries.firstOrNull { it.seconds == (prefs[Keys.TIMER] ?: 0) }
            ?: TimerSeconds.OFF
        val noise = prefs[Keys.NOISE_REDUCTION]?.let {
            runCatching { NoiseLevel.valueOf(it) }.getOrNull()
        } ?: NoiseLevel.LOW
        val bitrate = prefs[Keys.VIDEO_BITRATE]?.let {
            runCatching { VideoBitrate.valueOf(it) }.getOrNull()
        } ?: VideoBitrate.MEDIUM

        return CameraSettings(
            mode = mode,
            lookProfileId = prefs[Keys.LOOK_PROFILE_ID] ?: "natural",
            hdrUltraEnabled = prefs[Keys.HDR_ULTRA] ?: false,
            motionDeblurEnabled = prefs[Keys.MOTION_DEBLUR] ?: false,
            superResolutionEnabled = prefs[Keys.SUPER_RES] ?: false,
            autoTrackEnabled = prefs[Keys.AUTO_TRACK] ?: true,
            eisEnabled = prefs[Keys.EIS] ?: true,
            oisEnabled = prefs[Keys.OIS] ?: true,
            aspectRatio = aspectRatio,
            flashMode = flash,
            timerSeconds = timer,
            zoomRatio = prefs[Keys.ZOOM] ?: 1.0f,
            sharpeningAmount = prefs[Keys.SHARPENING] ?: 0.18f,
            cameraSharpness = prefs[Keys.CAMERA_SHARPNESS] ?: 0.18f,
            noiseReduction = noise,
            activeLutId = prefs[Keys.ACTIVE_LUT_ID],
            lutEnabled = prefs[Keys.LUT_ENABLED] ?: false,
            lutIntensity = prefs[Keys.LUT_INTENSITY] ?: 0.8f,
            naturalSkinToneEnabled = prefs[Keys.NATURAL_SKIN_TONE] ?: true,
            smoothEnabled = prefs[Keys.SMOOTH_ENABLED] ?: false,
            smoothIntensity = prefs[Keys.SMOOTH_INTENSITY] ?: 0.25f,
            walkingStabilizationEnabled = prefs[Keys.WALK_STAB] ?: false,
            walkingStabilizationIntensity = prefs[Keys.WALK_STAB_INTENSITY] ?: 0.5f,
            antiShakeEnabled = prefs[Keys.ANTI_SHAKE] ?: false,
            antiShakeIntensity = prefs[Keys.ANTI_SHAKE_INTENSITY] ?: 0.5f,
            horizonLevelEnabled = prefs[Keys.HORIZON_LEVEL] ?: true,
            zebraEnabled = prefs[Keys.ZEBRA] ?: false,
            gridStyle = prefs[Keys.GRID_STYLE]?.let { runCatching { GridStyle.valueOf(it) }.getOrNull() }
                ?: GridStyle.THIRDS,
            videoResolution = prefs[Keys.VIDEO_RES]?.let { runCatching { VideoResolution.valueOf(it) }.getOrNull() }
                ?: VideoResolution.FHD_1080,
            photoSize = prefs[Keys.PHOTO_SIZE] ?: "",
            rawCaptureEnabled = prefs[Keys.RAW_CAPTURE] ?: false,
            videoBitrate = bitrate,
            hdr10BitVideoEnabled = prefs[Keys.HDR_10BIT] ?: false,
            logProfileEnabled = prefs[Keys.LOG_PROFILE] ?: false,
            hapticEnabled = prefs[Keys.HAPTIC] ?: true,
            audioRecordingEnabled = prefs[Keys.AUDIO_REC] ?: true,
            glassFrameEnabled = prefs[Keys.GLASS_FRAME] ?: false,
            peakingEnabled = prefs[Keys.PEAKING] ?: false,
            videoFps = prefs[Keys.VIDEO_FPS] ?: 30,
            exposureEv = prefs[Keys.EXPOSURE_EV] ?: 0f,
            clarityAmount = prefs[Keys.CLARITY] ?: 0.12f,
            contrastAmount = prefs[Keys.CONTRAST] ?: 0.025f,
            brightness = prefs[Keys.BRIGHTNESS] ?: 0f,
            splashSpeed = prefs[Keys.SPLASH_SPEED] ?: 1f,
            zoomDurationMs = prefs[Keys.ZOOM_MS] ?: 600f,
            zoomCurve = com.fgcam.app.domain.model.ZoomCurve.entries.getOrElse(
                prefs[Keys.ZOOM_CURVE]?.toInt() ?: 3) { com.fgcam.app.domain.model.ZoomCurve.EASE_BOTH },
            blurStyle = com.fgcam.app.domain.model.BlurStyle.entries.getOrElse(
                prefs[Keys.BLUR_STYLE]?.toInt() ?: 0) { com.fgcam.app.domain.model.BlurStyle.NORMAL },
            edgeSmoothness = prefs[Keys.EDGE_SMOOTH] ?: 0.55f,
            lutSharpness = prefs[Keys.LUT_SHARPNESS] ?: 0.3f,
            liveEnabled = prefs[Keys.LIVE] ?: false,
            liveSeconds = com.fgcam.app.domain.model.normalizeLiveSeconds(
                prefs[Keys.LIVE_SECONDS] ?: com.fgcam.app.domain.model.LIVE_DURATION_SECONDS
            ),
            aiBokehEnabled = prefs[Keys.AI_BOKEH] ?: true,
            bokehStrength = prefs[Keys.BOKEH_STRENGTH] ?: 0.65f,
            proIso = prefs[Keys.PRO_ISO] ?: 400,
            proShutterNs = prefs[Keys.PRO_SHUTTER_NS] ?: 16_666_667L,
            proWhiteBalanceK = prefs[Keys.PRO_WB_K] ?: 5500,
            proFocusDistance = prefs[Keys.PRO_FOCUS] ?: 0.5f,
            thermalThrottled = prefs[Keys.THERMAL_THROTTLED] ?: false
        )
    }

    private fun writeSettings(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        s: CameraSettings
    ) {
        prefs[Keys.MODE] = s.mode.name
        prefs[Keys.LOOK_PROFILE_ID] = s.lookProfileId
        prefs[Keys.HDR_ULTRA] = s.hdrUltraEnabled
        prefs[Keys.MOTION_DEBLUR] = s.motionDeblurEnabled
        prefs[Keys.SUPER_RES] = s.superResolutionEnabled
        prefs[Keys.AUTO_TRACK] = s.autoTrackEnabled
        prefs[Keys.EIS] = s.eisEnabled
        prefs[Keys.OIS] = s.oisEnabled
        prefs[Keys.ASPECT_RATIO] = s.aspectRatio.name
        prefs[Keys.FLASH] = s.flashMode.name
        prefs[Keys.TIMER] = s.timerSeconds.seconds
        prefs[Keys.ZOOM] = s.zoomRatio
        prefs[Keys.SHARPENING] = s.sharpeningAmount
        prefs[Keys.CAMERA_SHARPNESS] = s.cameraSharpness
        prefs[Keys.NOISE_REDUCTION] = s.noiseReduction.name
        if (s.activeLutId != null) {
            prefs[Keys.ACTIVE_LUT_ID] = s.activeLutId
        } else {
            prefs.remove(Keys.ACTIVE_LUT_ID)
        }
        prefs[Keys.LUT_ENABLED] = s.lutEnabled
        prefs[Keys.LUT_INTENSITY] = s.lutIntensity
        prefs[Keys.NATURAL_SKIN_TONE] = s.naturalSkinToneEnabled
        prefs[Keys.SMOOTH_ENABLED] = s.smoothEnabled
        prefs[Keys.SMOOTH_INTENSITY] = s.smoothIntensity
        prefs[Keys.WALK_STAB] = s.walkingStabilizationEnabled
        prefs[Keys.WALK_STAB_INTENSITY] = s.walkingStabilizationIntensity
        prefs[Keys.ANTI_SHAKE] = s.antiShakeEnabled
        prefs[Keys.ANTI_SHAKE_INTENSITY] = s.antiShakeIntensity
        prefs[Keys.HORIZON_LEVEL] = s.horizonLevelEnabled
        prefs[Keys.ZEBRA] = s.zebraEnabled
        prefs[Keys.GRID_STYLE] = s.gridStyle.name
        prefs[Keys.VIDEO_RES] = s.videoResolution.name
        prefs[Keys.PHOTO_SIZE] = s.photoSize
        prefs[Keys.RAW_CAPTURE] = s.rawCaptureEnabled
        prefs[Keys.VIDEO_BITRATE] = s.videoBitrate.name
        prefs[Keys.HDR_10BIT] = s.hdr10BitVideoEnabled
        prefs[Keys.LOG_PROFILE] = s.logProfileEnabled
        prefs[Keys.HAPTIC] = s.hapticEnabled
        prefs[Keys.AUDIO_REC] = s.audioRecordingEnabled
        prefs[Keys.GLASS_FRAME] = s.glassFrameEnabled
        prefs[Keys.PEAKING] = s.peakingEnabled
        prefs[Keys.VIDEO_FPS] = s.videoFps
        prefs[Keys.EXPOSURE_EV] = s.exposureEv
        prefs[Keys.CLARITY] = s.clarityAmount
        prefs[Keys.CONTRAST] = s.contrastAmount
        prefs[Keys.SPLASH_SPEED] = s.splashSpeed
        prefs[Keys.BRIGHTNESS] = s.brightness
        prefs[Keys.ZOOM_MS] = s.zoomDurationMs
        prefs[Keys.ZOOM_CURVE] = s.zoomCurve.ordinal.toFloat()
        prefs[Keys.BLUR_STYLE] = s.blurStyle.ordinal.toFloat()
        prefs[Keys.EDGE_SMOOTH] = s.edgeSmoothness
        prefs[Keys.LUT_SHARPNESS] = s.lutSharpness
        prefs[Keys.LIVE] = s.liveEnabled
        prefs[Keys.LIVE_SECONDS] = s.liveSeconds
        prefs[Keys.AI_BOKEH] = s.aiBokehEnabled
        prefs[Keys.BOKEH_STRENGTH] = s.bokehStrength
        prefs[Keys.PRO_ISO] = s.proIso
        prefs[Keys.PRO_SHUTTER_NS] = s.proShutterNs
        prefs[Keys.PRO_WB_K] = s.proWhiteBalanceK
        prefs[Keys.PRO_FOCUS] = s.proFocusDistance
        prefs[Keys.THERMAL_THROTTLED] = s.thermalThrottled
    }
}
