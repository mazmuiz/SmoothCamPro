package com.fgcam.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fgcam.app.R
import com.fgcam.app.camera.EisStatusState
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamDanger
import com.fgcam.app.ui.theme.FgCamSuccess
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography

@Composable
fun GlassTopBar(
    settings: CameraSettings,
    eisStatus: EisStatusState,
    supports10BitHdr: Boolean,
    showAudioMeter: Boolean = false,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "eisPulse")
    val eisPulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eisAlpha"
    )

    Row(
        modifier = modifier
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = androidx.compose.ui.Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (settings.hdrUltraEnabled) {
                Text(
                    text = stringResource(id = R.string.label_hdr),
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamSuccess
                )
            }
            if (settings.mode.name == "CINEMATIC") {
                Text(
                    text = stringResource(id = R.string.label_cinema_24),
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamAccent
                )
            }
            if (settings.mode.name == "LIVE_PHOTO" || settings.liveEnabled) {
                Text(
                    text = "LIVE ${settings.liveSeconds}s",
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamAccent
                )
            }
            if (settings.walkingStabilizationEnabled) {
                Text(
                    text = stringResource(id = R.string.label_walk_mode),
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamAccent
                )
            }
            if (settings.logProfileEnabled) {
                Text(
                    text = stringResource(id = R.string.label_log),
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamAccent
                )
            }
            if (settings.mode.name == "VIDEO" || settings.mode.name == "CINEMATIC") {
                Text(
                    text = if (settings.hdr10BitVideoEnabled && supports10BitHdr) {
                        stringResource(id = R.string.label_10bit_hdr)
                    } else {
                        stringResource(id = R.string.label_8bit)
                    },
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = if (settings.hdr10BitVideoEnabled && supports10BitHdr) {
                        FgCamSuccess
                    } else {
                        FgCamTextSecondary
                    }
                )
            }
            if (showAudioMeter) {
                AudioLevelBar(
                    active = true,
                    modifier = Modifier.width(48.dp)
                )
            }
            val eisColor = when {
                !eisStatus.eisSupported && !eisStatus.oisSupported -> FgCamTextSecondary
                eisStatus.eisActive || eisStatus.oisActive -> FgCamSuccess
                else -> FgCamTextSecondary
            }
            Text(
                text = eisStatus.badgeLabel,
                style = FgCamTypography.labelSmall,
                color = eisColor,
                modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp).alpha(
                    if (eisStatus.eisActive || eisStatus.oisActive) eisPulseAlpha else 1f
                )
            )
            if (settings.thermalThrottled) {
                Text(
                    text = stringResource(id = R.string.label_thermal_reduced),
                    style = FgCamTypography.labelSmall,
                    modifier = Modifier.liquidGlass(cornerRadius = 50.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = FgCamDanger
                )
            }
        }

    }
}
