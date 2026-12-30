package com.fgcam.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTypography

/** Judul bagian: huruf kapital tebal dengan jarak antar huruf lebar. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier.liquidGlass(cornerRadius = 13.dp).then(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)),
        style = FgCamTypography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 3.sp
        ),
        color = FgCamTextPrimary
    )
}
