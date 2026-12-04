package com.filee.pro.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.filee.pro.core.ui.theme.FiloThemeTokens

/**
 * نشان‌واره برداری اختصاصی «فیلو پرو / Filo Pro»
 * نماد لایه‌بندی فایل با جهت‌دهی تبدیل دقیق در قاب گرادیانت نیلی-بنفش.
 */
@Composable
fun FiloBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    contentDescriptionText: String? = null
) {
    val tokens = FiloThemeTokens.colors
    val corner = size * 0.28f
    val gradient = Brush.linearGradient(
        colors = listOf(
            tokens.heroGradientStart,
            tokens.heroGradientMiddle,
            tokens.heroGradientEnd
        )
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(gradient)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.24f),
                shape = RoundedCornerShape(corner)
            )
            .padding(size * 0.18f)
            .let { base ->
                if (contentDescriptionText != null) {
                    base.semantics { contentDescription = contentDescriptionText }
                } else {
                    base
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.64f)) {
            val w = this.size.width
            val h = this.size.height

            // Back translucent document plate
            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = Offset(w * 0.22f, h * 0.06f),
                size = Size(w * 0.68f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )

            // Front crisp document sheet with folded corner accent
            drawRoundRect(
                color = Color.White.copy(alpha = 0.96f),
                topLeft = Offset(w * 0.08f, h * 0.20f),
                size = Size(w * 0.70f, h * 0.74f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )

            // Precision conversion arrow/wave glyph inside front sheet
            val arrowPath = Path().apply {
                moveTo(w * 0.25f, h * 0.56f)
                lineTo(w * 0.60f, h * 0.56f)
                moveTo(w * 0.46f, h * 0.42f)
                lineTo(w * 0.61f, h * 0.56f)
                lineTo(w * 0.46f, h * 0.70f)
            }
            drawPath(
                path = arrowPath,
                color = tokens.heroGradientMiddle,
                style = Stroke(
                    width = (w * 0.105f).coerceAtLeast(2.2f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
