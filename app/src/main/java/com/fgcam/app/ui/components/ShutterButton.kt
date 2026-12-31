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
    modifier: Modifier = Modifier,
    isVideo: Boolean = false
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
            .scale(scale)
            .semantics { contentDescription = cd }
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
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
        // Ala Kamera iPhone: putih untuk foto, merah untuk video, kotak saat merekam.
        Box(
            modifier = Modifier
                .size(if (isRecording) 30.dp else 62.dp)
                .clip(if (isRecording) RoundedCornerShape(7.dp) else CircleShape)
                .background(if (isRecording || isVideo) Color(0xFFFF453A) else Color.White)
        )
    }
}
