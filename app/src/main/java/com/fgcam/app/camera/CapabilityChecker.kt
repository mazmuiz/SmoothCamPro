package com.fgcam.app.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.util.Range
import com.fgcam.app.domain.usecase.CheckFeatureSupportUseCase
import com.fgcam.app.domain.usecase.FeatureSupportReport

class CapabilityChecker(
    private val context: Context,
    private val checkFeatureSupportUseCase: CheckFeatureSupportUseCase
) {
    fun inspect(lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK): FeatureSupportReport =
        checkFeatureSupportUseCase.execute(lensFacing)

    /** Ukuran output JPEG yang benar-benar didukung kamera, urut dari terbesar. */
    fun photoJpegSizes(lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK): List<android.util.Size> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == lensFacing
        } ?: return emptyList()
        val map = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return emptyList()
        return map.getOutputSizes(android.graphics.ImageFormat.JPEG)
            ?.distinct()
            ?.sortedByDescending { it.width.toLong() * it.height }
            ?: emptyList()
    }

    fun supports24Fps(lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == lensFacing
        } ?: return false
        val ranges = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray<Range<Int>>()
        return ranges.any { it.lower <= 24 && it.upper >= 24 }
    }

    /**
     * Kemampuan fokus asli lensa (Camera2). Dipakai untuk fokus manual dan
     * untuk membatasi jarak fokus: tidak pernah mengklaim jarak lebih dekat
     * dari minimum optik yang dilaporkan sensor.
     */
    data class FocusCapabilities(
        val hasAutoFocus: Boolean,
        val supportsManualFocus: Boolean,
        /** Jarak fokus terdekat dalam diopter (1/meter). 0 berarti tak terbatas. */
        val minimumFocusDiopters: Float,
        /** Jarak terdekat yang bisa difokuskan dalam meter, null jika tidak diketahui. */
        val minimumFocusDistanceMeters: Float?
    )

    fun focusCapabilities(lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK): FocusCapabilities {
        val none = FocusCapabilities(false, false, 0f, null)
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return none
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == lensFacing
        } ?: return none
        val c = manager.getCameraCharacteristics(id)

        val afModes = c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
        val hasAf = afModes.any { it != CameraMetadata.CONTROL_AF_MODE_OFF }

        val minDiopters = c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        // Fokus manual didukung jika lensa punya jarak fokus yang bisa diatur (diopter > 0).
        val manual = minDiopters > 0f && afModes.contains(CameraMetadata.CONTROL_AF_MODE_OFF)
        val minMeters = if (minDiopters > 0f) 1f / minDiopters else null

        return FocusCapabilities(
            hasAutoFocus = hasAf,
            supportsManualFocus = manual,
            minimumFocusDiopters = minDiopters,
            minimumFocusDistanceMeters = minMeters
        )
    }
}
