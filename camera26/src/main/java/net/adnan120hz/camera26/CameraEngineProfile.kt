package net.adnan120hz.camera26

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build

/** Runtime facts reported by the device camera HAL. A capability is never assumed. */
data class CameraEngineProfile(
    val camera2Available: Boolean = false,
    val hardwareLevel: String = "unknown",
    val autofocus: Boolean = false,
    val manualSensor: Boolean = false,
    val rawCapture: Boolean = false,
    val opticalStabilization: Boolean = false,
    val videoStabilization: Boolean = false,
    val flash: Boolean = false,
    val maxDigitalZoom: Float = 1f,
    val notes: List<String> = emptyList()
) {
    val proControlsAvailable: Boolean get() = camera2Available && manualSensor
}

/** Inspect the rear camera's actual HAL capabilities; safe on API 21+ and OEM failures. */
fun inspectCameraEngine(context: Context): CameraEngineProfile {
    return try {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val backId = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: return CameraEngineProfile(notes = listOf("No rear camera reported by HAL"))
        val c = manager.getCameraCharacteristics(backId)
        val capabilities = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: intArrayOf()
        val level = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            else -> "EXTERNAL/UNKNOWN"
        }
        val afModes = c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
        val oisModes = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf()
        val videoModes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: intArrayOf()
        val zoom = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        val notes = buildList {
            if (level == "LEGACY") add("HAL Legacy: manual controls and stream combinations may be restricted")
            if (capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)) add("RAW/DNG reported")
            if (Build.VERSION.SDK_INT < 28) add("Logical multi-camera metadata unavailable on this Android version")
        }
        CameraEngineProfile(
            camera2Available = true,
            hardwareLevel = level,
            autofocus = afModes.any { it != CameraCharacteristics.CONTROL_AF_MODE_OFF },
            manualSensor = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
            rawCapture = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW),
            opticalStabilization = oisModes.any { it == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON },
            videoStabilization = videoModes.any { it == CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON },
            flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            maxDigitalZoom = zoom.coerceAtLeast(1f),
            notes = notes
        )
    } catch (t: Throwable) {
        CameraEngineProfile(notes = listOf("Camera HAL inspection failed: ${t.javaClass.simpleName}"))
    }
}
