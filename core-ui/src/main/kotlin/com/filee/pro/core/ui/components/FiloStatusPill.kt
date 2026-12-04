package com.filee.pro.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.core.ui.theme.FiloThemeTokens

enum class FiloStatusTone {
    WAITING,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED,
    WARNING,
    INFO
}

@Composable
fun FiloStatusPill(
    label: String,
    tone: FiloStatusTone,
    modifier: Modifier = Modifier,
    iconOverride: ImageVector? = null
) {
    val semantic = FiloThemeTokens.colors
    val containerColor: Color
    val contentColor: Color
    val defaultIcon: ImageVector

    when (tone) {
        FiloStatusTone.WAITING -> {
            containerColor = semantic.infoContainer.copy(alpha = 0.72f)
            contentColor = semantic.onInfoContainer
            defaultIcon = Icons.Outlined.HourglassTop
        }
        FiloStatusTone.PROCESSING -> {
            containerColor = MaterialTheme.colorScheme.primaryContainer
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            defaultIcon = Icons.Outlined.Sync
        }
        FiloStatusTone.COMPLETED -> {
            containerColor = semantic.successContainer
            contentColor = semantic.onSuccessContainer
            defaultIcon = Icons.Outlined.CheckCircle
        }
        FiloStatusTone.FAILED -> {
            containerColor = MaterialTheme.colorScheme.errorContainer
            contentColor = MaterialTheme.colorScheme.onErrorContainer
            defaultIcon = Icons.Outlined.ErrorOutline
        }
        FiloStatusTone.CANCELLED -> {
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            defaultIcon = Icons.Outlined.Block
        }
        FiloStatusTone.WARNING -> {
            containerColor = semantic.warningContainer
            contentColor = semantic.onWarningContainer
            defaultIcon = Icons.Outlined.WarningAmber
        }
        FiloStatusTone.INFO -> {
            containerColor = semantic.infoContainer
            contentColor = semantic.onInfoContainer
            defaultIcon = Icons.Outlined.Info
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = iconOverride ?: defaultIcon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
