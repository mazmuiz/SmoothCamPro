package com.fgcam.app.ui.components

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Tool(val label: String, val icon: ImageVector?, val text: String = "", val active: Boolean = false, val enabled: Boolean = true, val isSwitch: Boolean = false, val onClick: () -> Unit)
class ToolSlider(val label: String, val value: Float, val range: ClosedFloatingPointRange<Float> = 0f..1f, val onChange: (Float) -> Unit)

/** Compact, horizontally swipeable camera tools; never expands into a tall grid. */
@Composable
fun ToolPanel(tools: List<Tool>, slider: ToolSlider?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .liquidGlass(cornerRadius = 24.dp)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 236.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tools.chunked(4).forEach { line -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            line.forEach { tool ->
                val interaction = remember(tool.label) { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .91f else if (tool.active) 1.035f else 1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "toolScale")
                Column(
                    Modifier.weight(1f).height(68.dp).scale(scale).alpha(if (tool.enabled) 1f else .35f)
                        .liquidGlass(cornerRadius = 14.dp, activeGlow = tool.active)
                        .clickable(interactionSource = interaction, indication = null, enabled = tool.enabled, onClick = tool.onClick)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
                        if (tool.isSwitch) IosSwitch(tool.active)
                        else if (tool.icon != null) Icon(tool.icon, null, tint = if (tool.active) Color(0xFFF4F5F5) else Color(0xFFB9BEC1), modifier = Modifier.size(20.dp))
                        else Text(tool.text.ifBlank { "·" }, color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                    // Label ala iOS: caption, tidak dipotong, satu baris.
                    Text(tool.label, color = if (tool.active) Color(0xFFF0F2F3) else Color(0xFFB8BEC1), style = com.fgcam.app.ui.theme.FgCamTypography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
            repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
        if (slider != null) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(slider.label + "  " + when {
                    slider.label == "EXPOSURE" -> "%+.1f EV".format(slider.value)
                    slider.label == "ZOOM" || slider.label == "SPLASH" -> "%.1fx".format(slider.value)
                    slider.label == "ZOOM MS" -> "${slider.value.toInt()} ms"
                    else -> "${(slider.value * 100).toInt()}%"
                }, color = Color.White, style = com.fgcam.app.ui.theme.FgCamTypography.labelMedium)
                Slider(value = slider.value, onValueChange = slider.onChange, valueRange = slider.range, modifier = Modifier.height(28.dp), colors = SliderDefaults.colors(thumbColor = Color(0xFFF0F2F3), activeTrackColor = Color(0xFFCFD4D7), inactiveTrackColor = Color(0x44FFFFFF)))
            }
        }
    }
}
