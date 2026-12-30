package com.fgcam.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid Glass gaya iOS 13 (mode gelap) untuk Android 8.1+.
 * Permukaan abu-abu gelap semi-transparan, garis tepi hairline, kilau tipis di atas, dan bayangan lembut.
 * Tanpa blur backdrop real-time agar FPS kamera dan RAM tetap aman di API 26-30.
 */
fun Modifier.liquidGlass(
    cornerRadius: Dp = 22.dp,
    blurRadiusPx: Float = 20f,
    activeGlow: Boolean = false
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    // Material iOS 13 dark: abu-abu dingin, semi-transparan, bukan hitam pekat.
    val surface = if (activeGlow) {
        listOf(Color(0xCC3A3A3C), Color(0xB4262628), Color(0xCC1C1C1E))
    } else {
        listOf(Color(0xB8262629), Color(0x9E1C1C1F), Color(0xB8141416))
    }
    // Garis tepi hairline tipis, lebih terang di atas.
    val rim = Brush.linearGradient(
        listOf(Color(0x59FFFFFF), Color(0x14FFFFFF), Color(0x26FFFFFF))
    )
    return this
        .shadow(if (activeGlow) 14.dp else 8.dp, shape, clip = false)
        .clip(shape)
        .background(Brush.verticalGradient(surface))
        .drawBehind {
            val radius = cornerRadius.toPx()
            // Moving-light illusion: broad soft reflection plus a crisp upper specular line.
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = if (activeGlow) .16f else .11f), Color.Transparent, Color.White.copy(alpha = .03f)),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height * .72f)
                ),
                cornerRadius = CornerRadius(radius, radius)
            )
            drawLine(
                color = Color.White.copy(alpha = .30f),
                start = Offset(radius * .8f, 1.dp.toPx()),
                end = Offset(size.width - radius * .8f, 1.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = .055f),
                start = Offset(radius, size.height - 1.dp.toPx()),
                end = Offset(size.width - radius, size.height - 1.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }
        .border(1.dp, rim, shape)
}

@Composable
fun Modifier.glassPressable(
    cornerRadius: Dp = 16.dp,
    active: Boolean = false,
    growOnActive: Boolean = true,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            active && growOnActive -> 1.025f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquidGlassPressScale"
    )
    return this
        .scale(scale)
        .liquidGlass(cornerRadius = cornerRadius, activeGlow = active)
        .clickable(
            interactionSource = interaction,
            indication = null,
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick
        )
}

@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    activeGlow: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier.liquidGlass(cornerRadius = cornerRadius, activeGlow = activeGlow),
        content = content
    )
}
