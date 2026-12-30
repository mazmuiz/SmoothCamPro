package com.fgcam.app.camera

import android.content.Context
import androidx.camera.core.CameraEffect
import androidx.camera.media3.effect.Media3Effect
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.RgbAdjustment
import timber.log.Timber

/**
 * Lightweight Hybrid iPhone + Leica-inspired grade.
 * It targets both preview and CameraX VideoCapture, so the same grade is rendered
 * into the encoded recording rather than being preview-only.
 */
object HybridVideoEffect {

    @OptIn(UnstableApi::class)
    fun create(context: Context, thermalThrottled: Boolean, lowRam: Boolean): Media3Effect? {
        return runCatching {
            val effect = Media3Effect(
                context.applicationContext,
                CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE,
                ContextCompat.getMainExecutor(context)
            ) { error ->
                Timber.e(error, "Hybrid video effect reported a rendering error")
            }

            // Very small channel and contrast adjustments are intentional for the CPH1901 class.
            val contrast = when {
                thermalThrottled -> 0.012f
                lowRam -> 0.018f
                else -> 0.025f
            }
            val redScale = if (thermalThrottled || lowRam) 1.006f else 1.010f
            val blueScale = if (thermalThrottled || lowRam) 0.997f else 0.994f
            val colorBalance = RgbAdjustment.Builder()
                .setRedScale(redScale)
                .setGreenScale(1.0f)
                .setBlueScale(blueScale)
                .build()

            effect.setEffects(listOf(Contrast(contrast), colorBalance))
            effect
        }.onFailure {
            Timber.w(it, "Hybrid video effect unavailable; use ungraded CameraX recording fallback")
        }.getOrNull()
    }
}
