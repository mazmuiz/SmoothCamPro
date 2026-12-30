package com.fgcam.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography

/** Compact Liquid Glass feature tile; callbacks and setting state remain unchanged. */
@Composable
fun FeatureTile(
    title: String,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    status: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .glassPressable(cornerRadius = 18.dp, active = active, onClick = onClick, onClickLabel = description)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, style = FgCamTypography.labelSmall, color = FgCamTextPrimary, maxLines = 3)
        if (status == "AKTIF" || status == "NONAKTIF" || status == "RAW AKTIF" || status == "JPEG NORMAL") {
            IosSwitch(active)
        } else if (!status.isNullOrBlank()) {
            Text(text = status, style = FgCamTypography.labelMedium, color = if (active) FgCamAccent else FgCamTextSecondary, maxLines = 1)
        }
    }
}

/** Glass control card for a setting with a value slider. */
@Composable
fun FeatureSliderTile(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    hint: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(cornerRadius = 22.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = FgCamTypography.labelMedium, color = FgCamTextPrimary)
            Text(text = valueText, style = FgCamTypography.labelSmall, color = FgCamAccent)
        }
        if (!hint.isNullOrBlank()) {
            Text(text = hint, style = FgCamTypography.labelSmall, color = FgCamTextSecondary)
        }
        GlassSliderBar(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}
