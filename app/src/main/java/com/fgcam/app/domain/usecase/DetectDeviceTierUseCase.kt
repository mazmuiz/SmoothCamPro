package com.fgcam.app.domain.usecase

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.fgcam.app.domain.model.DeviceTier

class DetectDeviceTierUseCase(private val context: Context) {

    fun execute(): DeviceTier {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)

        return when {
            activityManager?.isLowRamDevice == true || totalGb in 0.1..4.5 -> DeviceTier.LOW_RAM
            totalGb >= 7.0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> DeviceTier.HIGH_END
            else -> DeviceTier.STANDARD
        }
    }
}
