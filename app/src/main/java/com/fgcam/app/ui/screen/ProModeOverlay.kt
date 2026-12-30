package com.fgcam.app.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.fgcam.app.camera.ZebraClippingStats
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.ui.components.GlassSlider
import com.fgcam.app.ui.components.GlassToggle
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography
import kotlin.math.roundToInt

/**
 * Panel PRO: kontrol tersusun horizontal dalam satu baris yang bisa digeser
 * kiri-kanan, tingginya tetap sehingga tidak menutupi preview.
 */
@Composable
fun ProModeOverlay(
    settings: CameraSettings,
    zebraStats: ZebraClippingStats,
    maxShutterMs: Float = 30_000f,
    onIsoChange: (Int) -> Unit,
    onShutterChange: (Long) -> Unit,
    onWhiteBalanceChange: (Int) -> Unit,
    onFocusDistanceChange: (Float) -> Unit,
    onZebraToggle: (Boolean) -> Unit,
    onExposureChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(cornerRadius = 16.dp)
            .horizontalScroll(rememberScrollState())
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProCard {
            Text(
                text = "PRO CONTROLS",
                style = FgCamTypography.labelSmall,
                color = FgCamAccent
            )
            Text(
                text = "OVER %.1f%%".format(zebraStats.overExposurePercent),
                style = FgCamTypography.labelSmall,
                color = FgCamTextSecondary
            )
            Text(
                text = "UNDER %.1f%%".format(zebraStats.underExposurePercent),
                style = FgCamTypography.labelSmall,
                color = FgCamTextSecondary
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            ) {
                val bins = zebraStats.histogramBins
                if (bins.isNotEmpty()) {
                    val barWidth = size.width / bins.size.toFloat()
                    for (i in bins.indices) {
                        val h = (bins[i] * size.height).coerceAtLeast(2f)
                        drawRect(
                            color = FgCamAccent.copy(alpha = 0.75f),
                            topLeft = Offset(i * barWidth, size.height - h),
                            size = Size(barWidth * 0.82f, h)
                        )
                    }
                }
            }
        }

        ProCard {
            GlassSlider(
                label = "CAHAYA / EV",
                hint = "Turunkan EV untuk mengurangi area terlalu terang.",
                valueText = "%+.1f EV".format(settings.exposureEv),
                value = settings.exposureEv,
                valueRange = -2f..2f,
                onValueChange = onExposureChange
            )
        }

        ProCard {
            GlassSlider(
                label = "ISO",
                hint = "Kepekaan sensor. Makin tinggi makin terang, tapi makin berisik.",
                valueText = "ISO ${settings.proIso}",
                value = settings.proIso.toFloat(),
                valueRange = 100f..3200f,
                onValueChange = { onIsoChange(it.roundToInt()) }
            )
        }

        ProCard {
            GlassSlider(
                label = "SHUTTER",
                hint = "Eksposur panjang tersedia sesuai kemampuan sensor perangkat. Gunakan tripod agar foto tidak goyang.",
                valueText = shutterLabel(settings.proShutterNs),
                value = (settings.proShutterNs / 1_000_000f).coerceIn(1f, maxShutterMs.coerceAtLeast(1f)),
                valueRange = 1f..maxShutterMs.coerceAtLeast(1f),
                onValueChange = { ms -> onShutterChange((ms * 1_000_000L).toLong()) }
            )
        }

        ProCard {
            GlassSlider(
                label = "WB",
                hint = "Suhu warna cahaya. Geser untuk mengatur kehangatan gambar.",
                valueText = "${settings.proWhiteBalanceK}K",
                value = settings.proWhiteBalanceK.toFloat(),
                valueRange = 2800f..7500f,
                onValueChange = { onWhiteBalanceChange(it.roundToInt()) }
            )
        }

        ProCard {
            GlassSlider(
                label = "FOCUS",
                hint = "Geser ke kiri untuk objek dekat, ke kanan untuk jauh.",
                valueText = "%.2f".format(settings.proFocusDistance),
                value = settings.proFocusDistance,
                valueRange = 0f..1f,
                onValueChange = onFocusDistanceChange
            )
        }

        ProCard {
            GlassToggle(
                title = "Zebra Clipping",
                statusBadge = if (settings.zebraEnabled) "ON" else "OFF",
                checked = settings.zebraEnabled,
                onCheckedChange = onZebraToggle
            )
        }
    }
}

/** Satu kartu kontrol dengan lebar tetap agar baris bisa digeser horizontal. */
@Composable
private fun ProCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.width(180.dp)
            .liquidGlass(cornerRadius = 18.dp)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

/** Label shutter yang tetap terbaca untuk exposure cepat maupun long exposure. */
private fun shutterLabel(exposureNs: Long): String {
    val seconds = exposureNs.coerceAtLeast(1L) / 1_000_000_000.0
    return if (seconds >= 1.0) "%.1fs".format(seconds)
    else "1/${(1.0 / seconds).toInt().coerceAtLeast(1)}s"
}
