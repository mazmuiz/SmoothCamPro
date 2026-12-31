package com.fgcam.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography

/** Liquid Glass pill button with spring scale feedback and a neutral silver active rim. */
@Composable
fun GlassButton(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 50.dp
) {
    val fill by animateColorAsState(if (active) Color.White else Color(0x99202022), label = "capsuleFill")
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = FgCamTypography.labelMedium,
            color = if (active) Color.Black else Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
