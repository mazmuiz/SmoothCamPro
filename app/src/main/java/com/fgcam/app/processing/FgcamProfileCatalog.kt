package com.fgcam.app.processing

import android.content.Context
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.NoiseLevel
import org.json.JSONObject
import timber.log.Timber

/**
 * Loads the FGCAM-owned JSON profile pack and maps it to the existing photo pipeline.
 * JSON is parsed once and cached; unknown/corrupt profiles safely fall back to Natural.
 */
class FgcamProfileCatalog(context: Context) {
    private val profiles: Map<String, JSONObject> = runCatching {
        val index = context.assets.open("camera_configs/camera_profiles.json")
            .bufferedReader().use { JSONObject(it.readText()) }
        val entries = index.getJSONArray("profiles")
        buildMap {
            for (i in 0 until entries.length()) {
                val item = entries.getJSONObject(i)
                val id = item.getString("id")
                val path = "camera_configs/" + item.getString("file")
                val profile = context.assets.open(path).bufferedReader()
                    .use { JSONObject(it.readText()) }
                put(id, profile.getJSONObject("parameters"))
            }
        }
    }.onFailure { Timber.e(it, "Unable to load GoCam camera profile pack") }
        .getOrDefault(emptyMap())

    fun colorStrength(id: String): Float =
        profiles[id]?.optDouble("colorStrength", 0.22)?.toFloat()?.coerceIn(0f, 0.35f) ?: 0.22f

    fun saturation(id: String): Float =
        profiles[id]?.optDouble("saturation", 1.0)?.toFloat()?.coerceIn(0.7f, 1.3f) ?: 1.0f

    fun apply(settings: CameraSettings): CameraSettings {
        val p = profiles[settings.lookProfileId] ?: profiles["natural"] ?: return settings
        val noise = runCatching {
            NoiseLevel.valueOf(p.optString("noiseReduction", "LOW"))
        }.getOrDefault(NoiseLevel.LOW)
        return settings.copy(
            sharpeningAmount = p.optDouble("sharpening", settings.sharpeningAmount.toDouble()).toFloat().coerceIn(0f, 1f),
            cameraSharpness = p.optDouble("cameraSharpness", settings.cameraSharpness.toDouble()).toFloat().coerceIn(0f, 1f),
            clarityAmount = p.optDouble("clarity", settings.clarityAmount.toDouble()).toFloat().coerceIn(0f, 1f),
            contrastAmount = p.optDouble("contrast", settings.contrastAmount.toDouble()).toFloat().coerceIn(-1f, 1f),
            naturalSkinToneEnabled = p.optBoolean("naturalSkinTone", settings.naturalSkinToneEnabled),
            hdrUltraEnabled = p.optBoolean("hdr", settings.hdrUltraEnabled),
            noiseReduction = if (settings.noiseReduction == NoiseLevel.OFF) NoiseLevel.OFF else noise
        )
    }

    companion object {
        val PROFILE_IDS = listOf(
            "natural", "leica_authentic", "leica_vibrant", "pixel_natural",
            "pixel_hdr", "cinematic", "night_pro", "portrait_natural",
            "professional_neutral"
        )
    }
}
