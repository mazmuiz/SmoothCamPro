package com.fgcam.app.ui.components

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

class Tool(val label: String, val icon: ImageVector?, val text: String = "", val active: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit)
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
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            tools.forEach { tool ->
                val interaction = remember(tool.label) { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .91f else if (tool.active) 1.035f else 1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "toolScale")
                Column(
                    Modifier.widthIn(min = 56.dp).width(64.dp).scale(scale).alpha(if (tool.enabled) 1f else .35f)
                        .liquidGlass(cornerRadius = 14.dp, activeGlow = tool.active)
                        .clickable(interactionSource = interaction, indication = null, enabled = tool.enabled, onClick = tool.onClick)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(Modifier.size(34.dp).liquidGlass(cornerRadius = 50.dp, activeGlow = tool.active), contentAlignment = Alignment.Center) {
                        if (tool.icon != null) Icon(tool.icon, null, tint = if (tool.active) Color(0xFFF4F5F5) else Color(0xFFB9BEC1), modifier = Modifier.size(20.dp))
                        else Text(tool.text.ifBlank { "·" }, color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                    // Label ala iOS: caption, tidak dipotong, satu baris.
                    Text(tool.label, color = if (tool.active) Color(0xFFF0F2F3) else Color(0xFFB8BEC1), style = com.fgcam.app.ui.theme.FgCamTypography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        if (slider != null) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(if (slider.range.endInclusive == 2f) "EV  %+.1f".format(slider.value) else "${slider.label}  ${(slider.value * 100).toInt()}%", color = Color.White, style = com.fgcam.app.ui.theme.FgCamTypography.labelMedium)
                Slider(value = slider.value, onValueChange = slider.onChange, valueRange = slider.range, modifier = Modifier.height(28.dp), colors = SliderDefaults.colors(thumbColor = Color(0xFFF0F2F3), activeTrackColor = Color(0xFFCFD4D7), inactiveTrackColor = Color(0x44FFFFFF)))
            }
        }
    }
}
