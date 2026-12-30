package com.fgcam.app.processing

import com.fgcam.app.domain.model.lutActive
import android.graphics.Bitmap
import android.os.Trace
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.domain.model.NoiseLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

class ImageProcessor(
    private val adaptiveSharpening: AdaptiveSharpening,
    private val noiseReducer: NoiseReducer,
    private val lutApplier: LutApplier,
    private val hdrMerger: HdrMerger,
    private val bitmapPool: BitmapPool,
    private val motionDeblur: MotionDeblur? = null,
    private val superResolution: SuperResolution? = null,
    private val profileCatalog: FgcamProfileCatalog? = null
) {

    suspend fun processPhoto(
        inputBitmap: Bitmap,
        settings: CameraSettings,
        activeLut: Lut?,
        deviceTier: DeviceTier,
        bracketFrames: List<Bitmap>? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        Trace.beginSection("ImageProcessor.processPhoto")
        val activeSettings = profileCatalog?.apply(settings) ?: settings
        val startNs = System.nanoTime()
        val profile = com.fgcam.app.domain.model.ProcessingProfile.forTier(deviceTier)
        val deadlineNs = startNs + profile.budgetNs
        Timber.d("Profil pemrosesan: %s", profile)
        var current: Bitmap = inputBitmap
        try {
            if (!bracketFrames.isNullOrEmpty() && bracketFrames.size > 1) {
                val merged = hdrMerger.mergeBracketFrames(bracketFrames)
                if (merged !== current) {
                    bitmapPool.release(current)
                    current = merged
                }
            } else if (!overBudget(deadlineNs) && (activeSettings.hdrUltraEnabled)) {
                val tonemapped = hdrMerger.toneMapSingleFrame(current)
                if (tonemapped !== current) {
                    bitmapPool.release(current)
                    current = tonemapped
                }
            }

            if (!overBudget(deadlineNs) && (activeSettings.smoothEnabled && activeSettings.smoothIntensity > 0.01f)) {
                val smooth = OpenCvEnhancer.smooth(current, activeSettings.smoothIntensity)
                if (smooth != null && smooth !== current) {
                    bitmapPool.release(current)
                    current = smooth
                }
            }

            if (!overBudget(deadlineNs) && (activeSettings.noiseReduction != NoiseLevel.OFF)) {
                val nr = noiseReducer.apply(current, activeSettings.noiseReduction)
                if (nr !== current) {
                    bitmapPool.release(current)
                    current = nr
                }
            }

            // Recover restrained local contrast only after denoising, so noise is not amplified.
            if (!overBudget(deadlineNs)) {
                val assisted = PhotoAssistEnhancer.improveLightAndLocalDetail(current, 0.10f)
                if (assisted != null && assisted !== current) {
                    bitmapPool.release(current)
                    current = assisted
                }
            }

            // Mild chroma compression prevents overly vivid foliage while preserving hue.
            if (!overBudget(deadlineNs)) {
                val natural = NaturalColorEngine.apply(
                    current,
                    profileCatalog?.colorStrength(activeSettings.lookProfileId) ?: 0.22f,
                    profileCatalog?.saturation(activeSettings.lookProfileId) ?: 1.0f
                )
                if (natural !== current) {
                    bitmapPool.release(current)
                    current = natural
                }
            }

            if (!overBudget(deadlineNs) && (activeSettings.naturalSkinToneEnabled)) {
                val balanced = NaturalSkinTone.apply(current)
                if (balanced != null && balanced !== current) {
                    bitmapPool.release(current)
                    current = balanced
                }
            }

            val totalSharpness = (activeSettings.sharpeningAmount * 0.7f + activeSettings.cameraSharpness * 0.3f)
                .coerceIn(0f, 1f)
            if (!overBudget(deadlineNs) && totalSharpness > 0.02f) {
                // Cap output sharpening to avoid halos and crunchy foliage texture.
                val safeSharpness = totalSharpness.coerceAtMost(0.68f)
                val sharp = adaptiveSharpening.apply(current, safeSharpness, deviceTier, isPreview = false)
                if (sharp !== current) {
                    bitmapPool.release(current)
                    current = sharp
                }
            }

            if (!overBudget(deadlineNs) && (activeSettings.clarityAmount > 0.01f)) {
                val clear = NativeProcessor.clarity(current, activeSettings.clarityAmount)
                if (clear != null && clear !== current) {
                    bitmapPool.release(current)
                    current = clear
                }
            }

            if (!overBudget(deadlineNs) && (kotlin.math.abs(activeSettings.contrastAmount) > 0.01f)) {
                val contrasted = NativeProcessor.contrast(current, activeSettings.contrastAmount)
                if (contrasted != null && contrasted !== current) {
                    bitmapPool.release(current)
                    current = contrasted
                }
            }

            if (kotlin.math.abs(activeSettings.brightness) > 0.01f) {
                val lit = android.graphics.Bitmap.createBitmap(current.width, current.height, android.graphics.Bitmap.Config.ARGB_8888)
                val k = activeSettings.brightness * 110f
                val paint = android.graphics.Paint().apply {
                    colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(
                        1f,0f,0f,0f,k, 0f,1f,0f,0f,k, 0f,0f,1f,0f,k, 0f,0f,0f,1f,0f))
                }
                android.graphics.Canvas(lit).drawBitmap(current, 0f, 0f, paint)
                bitmapPool.release(current)
                current = lit
            }

            if (!overBudget(deadlineNs) && activeSettings.motionDeblurEnabled && motionDeblur != null) {
                val deblurred = motionDeblur.apply(current)
                if (deblurred != null && deblurred !== current) {
                    bitmapPool.release(current)
                    current = deblurred
                }
            }

            // Mode Potret tidak boleh melewati bokeh hanya karena anggaran waktu habis.
            if (activeSettings.aiBokehEnabled && DepthBokeh.isAvailable() &&
                (activeSettings.mode == com.fgcam.app.domain.model.CameraMode.PORTRAIT || !overBudget(deadlineNs))) {
                val bokeh = DepthBokeh.apply(current, activeSettings.bokehStrength,
                    activeSettings.blurStyle, activeSettings.edgeSmoothness)
                if (bokeh != null && bokeh !== current) {
                    bitmapPool.release(current)
                    current = bokeh
                }
            }

            val effectiveLut = activeLut?.takeIf {
                activeSettings.lutActive
            }
            if (effectiveLut != null) {
                val intensity = activeSettings.lutIntensity
                val graded = lutApplier.apply(current, effectiveLut, intensity, deviceTier)
                if (graded !== current) {
                    bitmapPool.release(current)
                    current = graded
                }
                val crisp = LutSharpen.apply(current, activeSettings.lutSharpness)
                if (crisp !== current) {
                    bitmapPool.release(current)
                    current = crisp
                }
            }

            if (!overBudget(deadlineNs) && activeSettings.superResolutionEnabled && superResolution != null) {
                val upscaled = superResolution.apply(current)
                if (upscaled != null && upscaled !== current) {
                    bitmapPool.release(current)
                    current = upscaled
                }
            }

            if (deviceTier == DeviceTier.LOW_RAM) {
                // Keep intermediate pooling tight on low-RAM devices (e.g., Snapdragon 450)
                Timber.v("Low-RAM tier active; pipeline completed cleanly")
            }
            Timber.d("ImageProcessor finished %dx%d", current.width, current.height)
            current
        } catch (t: Throwable) {
            Timber.e(t, "Error in ImageProcessor pipeline, returning current bitmap safely")
            current
        } finally {
            Trace.endSection()
        }
    }

    /** Batas waktu pemrosesan: setelah lewat, langkah opsional dilewati dan hasil yang sudah ada disimpan. */
    private fun overBudget(deadlineNs: Long): Boolean {
        val over = System.nanoTime() > deadlineNs
        if (over) Timber.w("Batas waktu pemrosesan tercapai, langkah opsional dilewati")
        return over
    }

    /** Menerapkan LUT saja (dipakai jalur fallback saat pipeline penuh gagal). */
    suspend fun applyLutOnly(input: Bitmap, settings: CameraSettings, activeLut: Lut?, deviceTier: DeviceTier): Bitmap {
        val lut = activeLut?.takeIf { settings.lutActive } ?: return input
        return lutApplier.apply(input, lut, settings.lutIntensity, deviceTier)
    }

    companion object {
        const val PHOTO_BUDGET_NS = 25_000_000_000L
    }
}
