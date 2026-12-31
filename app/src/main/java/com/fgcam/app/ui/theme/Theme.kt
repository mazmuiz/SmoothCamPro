package com.fgcam.app.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.CompositionLocalProvider
import com.fgcam.app.ui.ios.IosPressIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val FgCamDarkColors = darkColorScheme(
    primary = FgCamAccent,
    onPrimary = FgCamBackground,
    secondary = FgCamSuccess,
    onSecondary = FgCamBackground,
    tertiary = FgCamWarning,
    background = FgCamBackground,
    onBackground = FgCamTextPrimary,
    surface = FgCamGlassSurface,
    onSurface = FgCamTextPrimary,
    surfaceVariant = FgCamCharcoal,
    onSurfaceVariant = FgCamTextSecondary,
    outline = FgCamGlassBorder,
    outlineVariant = FgCamGlassBorder.copy(alpha = 0.55f),
    primaryContainer = FgCamAccent.copy(alpha = 0.22f),
    onPrimaryContainer = FgCamTextPrimary,
    secondaryContainer = FgCamSuccess.copy(alpha = 0.18f),
    onSecondaryContainer = FgCamTextPrimary,
    tertiaryContainer = FgCamWarning.copy(alpha = 0.18f),
    onTertiaryContainer = FgCamTextPrimary,
    error = FgCamDanger,
    onError = FgCamBackground,
    scrim = FgCamBackground.copy(alpha = 0.72f)
)

@Composable
fun FgCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FgCamDarkColors,
        typography = FgCamTypography,
        content = {
            // Ripple Material diganti umpan balik redup ala iOS di seluruh aplikasi.
            CompositionLocalProvider(LocalIndication provides IosPressIndication, content = content)
        }
    )
}
