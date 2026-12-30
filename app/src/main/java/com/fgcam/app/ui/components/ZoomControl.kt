package com.fgcam.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography
import kotlin.math.abs

@Composable
fun ZoomControl(
    zoomRatio: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
    supportedZooms: List<Float> = listOf(1f, 2f, 3f, 4f, 5f)
) {
    val zooms = supportedZooms.distinct().sorted()
    Column(modifier.padding(horizontal = 16.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
    if (zooms.size > 1) {
        Row(Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            ModernSlider(zoomRatio, zooms.first()..zooms.last(), onSelectZoom, Modifier.weight(1f))
            Text("%.1f×".format(zoomRatio), style = FgCamTypography.labelSmall, color = FgCamTextPrimary)
        }
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        zooms.forEach { value ->
            val active = abs(zoomRatio - value) < 0.12f
            val scale by animateFloatAsState(if (active) 1.06f else 1f, tween(180), label = "zoomScale")
            Box(
                Modifier.size(48.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .glassPressable(cornerRadius = 24.dp, active = active, onClick = { onSelectZoom(value) }),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Box(
                    Modifier.size(if (active) 40.dp else 32.dp)
                        .liquidGlass(cornerRadius = 50.dp, activeGlow = active),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = if (active) "${if (value < 1f) "0.5" else value.toInt().toString()}×" else if (value < 1f) "0.5" else "${value.toInt()}",
                        style = FgCamTypography.labelSmall,
                        color = if (active) FgCamAccent else FgCamTextPrimary
                    )
                }
            }
        }
    }
}
}
