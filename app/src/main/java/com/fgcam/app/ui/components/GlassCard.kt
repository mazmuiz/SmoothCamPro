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
    // Clear smoke-glass: dark translucent layers let the live camera preview remain visible.
    // Keep alpha deliberately low; no backdrop blur is used so older devices retain FPS.
    val tint = if (activeGlow) Color(0x66FFFFFF) else Color(0x66141418)
    val shine = Brush.verticalGradient(
        0f to Color(0x40FFFFFF), 0.45f to Color(0x0AFFFFFF), 1f to Color(0x1FFFFFFF)
    )
    val rim = Brush.linearGradient(listOf(Color(0xA6FFFFFF), Color(0x1AFFFFFF), Color(0x59FFFFFF)))
    return this
        .clip(shape)
        .background(tint)
        .background(shine)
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
            active && growOnActive -> 1f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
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
