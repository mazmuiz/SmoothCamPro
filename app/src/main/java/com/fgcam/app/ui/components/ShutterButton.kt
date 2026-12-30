package com.fgcam.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fgcam.app.R
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamAccentGlow
import com.fgcam.app.ui.theme.FgCamDanger
import com.fgcam.app.ui.theme.FgCamGlassRimHigh
import com.fgcam.app.ui.theme.FgCamGlassRimLow
import com.fgcam.app.ui.theme.FgCamTextPrimary

/**
 * Liquid Glass shutter: optical silver rim, translucent outer lens and a bright capture core.
 * Press/release callbacks and capture behavior remain unchanged.
 */
@Composable
fun ShutterButton(
    isRecording: Boolean,
    isPressed: Boolean,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "shutterScale"
    )
    // hindari lambda lama (timer dan pengaturan terbaru)
    val latestClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    val cd = stringResource(id = R.string.cd_shutter)

    Box(
        modifier = modifier
            .size(76.dp)
            .shadow(16.dp, CircleShape, clip = false)
            .scale(scale)
            .semantics { contentDescription = cd }
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xAAE9ECEE), Color(0x44282B2E), Color(0x77202224))), CircleShape)
            .border(
                4.dp,
                Brush.sweepGradient(listOf(Color(0xFFE7E2D8), Color(0xFF77756F), Color(0xFFD2CEC4), Color(0xFFAAA69C), Color(0xFFE7E2D8))),
                CircleShape
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressStart()
                        tryAwaitRelease()
                        onPressEnd()
                    },
                    onTap = { latestClick() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (isRecording) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(FgCamDanger)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(listOf(Color.White, Color(0xFFE4E1D9), Color(0x88918E86)))
                    )
                    .border(1.dp, Color(0xCCFFFFFF), CircleShape)
            )
        }
    }
}
