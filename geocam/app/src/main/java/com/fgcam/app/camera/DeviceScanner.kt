package com.fgcam.app.camera

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import com.fgcam.app.domain.usecase.CheckFeatureSupportUseCase

/** Status satu tahap pemeriksaan. Diisi dari hasil pemeriksaan nyata. */
enum class ScanStatus { SCANNING, DETECTED, SUPPORTED, NOT_SUPPORTED, UNAVAILABLE, WARNING, COMPLETED }

data class ScanStep(val title: String, val status: ScanStatus, val detail: String)

data class DeviceReport(
    val backLenses: Int,
    val hasFrontCamera: Boolean,
    val maxPhotoResolution: String,
    val supports24Fps: Boolean,
    val autoFocus: Boolean,
    val manualFocus: Boolean,
    val minFocusDistanceMeters: Float?,
    val raw: Boolean,
    val hdrScene: Boolean,
    val eis: Boolean,
    val ois: Boolean,
    val apiLevel: String,
    val microphone: Boolean,
    val durationMs: Long
)

/**
 * Menjalankan pemeriksaan kamera yang sebenarnya lewat Camera2 dan CapabilityChecker.
 * Tidak ada data simulasi: jika API tidak tersedia, hasilnya UNAVAILABLE.
 */
class DeviceScanner(private val context: Context) {

    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val capability = CapabilityChecker(context, CheckFeatureSupportUseCase(context))

    val totalSteps = 9

    /** Menjalankan tahap ke-index dan mengembalikan hasilnya. */
    fun runStep(index: Int): ScanStep = when (index) {
        0 -> step("Camera hardware detection") {
            val n = manager?.cameraIdList?.size ?: 0
            if (n == 0) ScanStep(it, ScanStatus.UNAVAILABLE, "Tidak ada kamera terdeteksi")
            else ScanStep(it, ScanStatus.DETECTED, "$n kamera terdeteksi")
        }
        1 -> step("Rear lens detection") {
            val n = backIds().size
            if (n == 0) ScanStep(it, ScanStatus.UNAVAILABLE, "Kamera belakang tidak ditemukan")
            else ScanStep(it, ScanStatus.DETECTED, "$n lensa belakang")
        }
        2 -> step("Front camera scan") {
            val has = frontIds().isNotEmpty()
            ScanStep(it, if (has) ScanStatus.SUPPORTED else ScanStatus.NOT_SUPPORTED,
                if (has) "Kamera depan tersedia" else "Tidak ada kamera depan")
        }
        3 -> step("Photo resolution analysis") {
            val s = capability.photoJpegSizes().firstOrNull()
            if (s == null) ScanStep(it, ScanStatus.UNAVAILABLE, "Ukuran foto tidak terbaca")
            else ScanStep(it, ScanStatus.SUPPORTED, "${s.width}×${s.height} (${"%.1f".format(s.width.toLong() * s.height / 1_000_000.0)} MP)")
        }
        4 -> step("FPS capability check") {
            val ok = capability.supports24Fps()
            ScanStep(it, if (ok) ScanStatus.SUPPORTED else ScanStatus.NOT_SUPPORTED,
                if (ok) "24 fps didukung" else "24 fps tidak tersedia")
        }
        5 -> step("Focus capability check") {
            val f = capability.focusCapabilities()
            val dist = f.minimumFocusDistanceMeters?.let { "jarak terdekat %.2f m".format(it) } ?: "jarak terdekat tidak diketahui"
            val manual = if (f.supportsManualFocus) "fokus manual didukung" else "fokus manual tidak didukung"
            ScanStep(it, if (f.hasAutoFocus) ScanStatus.SUPPORTED else ScanStatus.NOT_SUPPORTED, "$manual, $dist")
        }
        6 -> step("Video stabilization detection") {
            val eis = eisSupported()
            val ois = oisSupported()
            val txt = listOfNotNull(if (eis) "EIS" else null, if (ois) "OIS" else null).joinToString(" + ")
            ScanStep(it, if (eis || ois) ScanStatus.SUPPORTED else ScanStatus.NOT_SUPPORTED,
                if (txt.isEmpty()) "Stabilisasi tidak tersedia" else "Stabilisasi: $txt")
        }
        7 -> step("RAW, HDR and Camera2 analysis") {
            val raw = rawSupported()
            val hdr = hdrSceneSupported()
            ScanStep(it, ScanStatus.SUPPORTED,
                "RAW ${if (raw) "ya" else "tidak"}, HDR ${if (hdr) "ya" else "tidak"}, API ${apiLevelName()}")
        }
        8 -> step("Microphone check") {
            val mic = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
            ScanStep(it, if (mic) ScanStatus.DETECTED else ScanStatus.UNAVAILABLE,
                if (mic) "Mikrofon tersedia" else "Mikrofon tidak ditemukan")
        }
        else -> ScanStep("", ScanStatus.COMPLETED, "")
    }

    /** Ringkasan lengkap untuk layar hasil. Dipanggil setelah semua tahap selesai. */
    fun buildReport(durationMs: Long): DeviceReport {
        val f = capability.focusCapabilities()
        return DeviceReport(
            backLenses = backIds().size,
            hasFrontCamera = frontIds().isNotEmpty(),
            maxPhotoResolution = capability.photoJpegSizes().firstOrNull()
                ?.let { "${it.width}×${it.height} (${"%.1f".format(it.width.toLong() * it.height / 1_000_000.0)} MP)" }
                ?: "Tidak diketahui",
            supports24Fps = capability.supports24Fps(),
            autoFocus = f.hasAutoFocus,
            manualFocus = f.supportsManualFocus,
            minFocusDistanceMeters = f.minimumFocusDistanceMeters,
            raw = rawSupported(),
            hdrScene = hdrSceneSupported(),
            eis = eisSupported(),
            ois = oisSupported(),
            apiLevel = apiLevelName(),
            microphone = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            durationMs = durationMs
        )
    }

    private fun step(title: String, block: (String) -> ScanStep): ScanStep = try {
        block(title)
    } catch (e: Exception) {
        ScanStep(title, ScanStatus.WARNING, "Pemeriksaan gagal: ${e.javaClass.simpleName}")
    }

    private fun ids(facing: Int): List<String> {
        val m = manager ?: return emptyList()
        return m.cameraIdList.filter {
            m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing
        }
    }

    private fun backIds() = ids(CameraCharacteristics.LENS_FACING_BACK)
    private fun frontIds() = ids(CameraCharacteristics.LENS_FACING_FRONT)

    private fun backChars(): CameraCharacteristics? =
        backIds().firstOrNull()?.let { manager?.getCameraCharacteristics(it) }

    private fun rawSupported(): Boolean {
        val caps = backChars()?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return false
        return caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)
    }

    private fun hdrSceneSupported(): Boolean {
        val modes = backChars()?.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES) ?: return false
        return modes.contains(CameraMetadata.CONTROL_SCENE_MODE_HDR)
    }

    private fun eisSupported(): Boolean {
        val modes = backChars()?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: return false
        return modes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
    }

    private fun oisSupported(): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        val modes = backChars()?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: return false
        return modes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
    }

    private fun apiLevelName(): String = when (backChars()?.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "Legacy"
        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "Limited"
        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "Full"
        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "Level 3"
        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "External"
        else -> "Tidak diketahui"
    }
}
