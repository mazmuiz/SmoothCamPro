package com.fgcam.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fgcam.app.camera.FocusUiState
import com.fgcam.app.ui.theme.FgCamAccent
import kotlin.math.roundToInt

@Composable
fun FocusRing(
    focusState: FocusUiState,
    viewWidthPx: Float,
    viewHeightPx: Float,
    modifier: Modifier = Modifier
) {
    val point = focusState.point ?: return
    val scale by animateFloatAsState(
        targetValue = if (focusState.isFocusing) 1.0f else 1.25f,
        animationSpec = tween(durationMillis = 200),
        label = "focusRingScale"
    )
    val ringSize = 68.dp
    val density = LocalDensity.current
    val halfRingPx = with(density) { (ringSize / 2).toPx() }
    val pxX = (point.x * viewWidthPx - halfRingPx).roundToInt()
    val pxY = (point.y * viewHeightPx - halfRingPx).roundToInt()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(pxX, pxY) }
                .size(ringSize)
                .scale(scale),
            contentAlignment = Alignment.Center
        ) {
            // Kotak fokus bergaya B: sudut amber tebal
            Canvas(modifier = Modifier.matchParentSize()) {
                val stroke = 4.dp.toPx()
                val arm = size.minDimension * 0.28f
                val inset = stroke / 2f
                val w = size.width
                val h = size.height
                val color = FgCamAccent
                // kiri atas
                drawLine(color, Offset(inset, inset + arm), Offset(inset, inset), stroke, StrokeCap.Round)
                drawLine(color, Offset(inset, inset), Offset(inset + arm, inset), stroke, StrokeCap.Round)
                // kanan atas
                drawLine(color, Offset(w - inset - arm, inset), Offset(w - inset, inset), stroke, StrokeCap.Round)
                drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + arm), stroke, StrokeCap.Round)
                // kiri bawah
                drawLine(color, Offset(inset, h - inset - arm), Offset(inset, h - inset), stroke, StrokeCap.Round)
                drawLine(color, Offset(inset, h - inset), Offset(inset + arm, h - inset), stroke, StrokeCap.Round)
                // kanan bawah
                drawLine(color, Offset(w - inset - arm, h - inset), Offset(w - inset, h - inset), stroke, StrokeCap.Round)
                drawLine(color, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), stroke, StrokeCap.Round)
            }
            if (focusState.isLocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = FgCamAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
