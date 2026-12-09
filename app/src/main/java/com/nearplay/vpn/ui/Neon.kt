package com.nearplay.vpn.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * أدوات شكل النيون:
 *  - NeonIcon: أيقونة بلون نيون + توهّج حواليها (blur على أندرويد 12+، وطبقة شفافة على الأقدم).
 *  - neonRing: حلقة دائرية بتدرّج سماوي/بنفسجي وطبقات توهّج.
 *  - neonBorder: إطار رفيع متدرّج للكروت.
 *  - PowerGlyph: رمز زرار التشغيل مرسوم بخطوط متوهجة.
 */

@Composable
fun NeonIcon(
    icon: ImageVector,
    contentDescription: String?,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    glow: Boolean = true,
) {
    Box(modifier.size(size + 10.dp), contentAlignment = Alignment.Center) {
        if (glow) {
            if (Build.VERSION.SDK_INT >= 31) {
                Icon(
                    icon, null, tint = color,
                    modifier = Modifier.size(size).blur(7.dp, BlurredEdgeTreatment.Unbounded),
                )
            } else {
                Icon(icon, null, tint = color.copy(alpha = 0.35f), modifier = Modifier.size(size + 4.dp))
            }
        }
        Icon(icon, contentDescription, tint = color, modifier = Modifier.size(size))
    }
}

/** حلقة نيون حوالين العنصر. intensity من 0 لـ 1 (متصل = 1، غير متصل = أقل) */
fun Modifier.neonRing(colors: List<Color>, intensity: Float): Modifier = drawBehind {
    val brush = Brush.sweepGradient(colors + colors.first(), center)
    val radius = size.minDimension / 2 - 10.dp.toPx()
    for (i in 6 downTo 1) {
        drawCircle(brush = brush, radius = radius, style = Stroke(width = (3 + i * 5).dp.toPx()), alpha = 0.045f * intensity)
    }
    drawCircle(brush = brush, radius = radius, style = Stroke(width = 3.dp.toPx()), alpha = 0.4f + 0.6f * intensity)
}

/** إطار نيون رفيع للكروت */
fun Modifier.neonBorder(alpha: Float = 0.45f, radius: Dp = 16.dp): Modifier =
    border(1.dp, Brush.linearGradient(listOf(Accent.copy(alpha = alpha), AccentAlt.copy(alpha = alpha))), RoundedCornerShape(radius))

/** نص متوهّج */
fun neonText(color: Color, glow: Float = 18f): TextStyle =
    TextStyle(color = color, shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = glow))

/** رمز التشغيل (دائرة مفتوحة من فوق + خط) بخطوط متوهجة */
@Composable
fun PowerGlyph(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width * 0.085f
        val inset = w * 2.2f
        fun layer(stroke: Float, alpha: Float) {
            drawArc(
                color = color.copy(alpha = alpha),
                startAngle = -60f, sweepAngle = 300f, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - inset * 2, this.size.height - inset * 2),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawLine(
                color = color.copy(alpha = alpha),
                start = Offset(center.x, inset * 0.6f), end = Offset(center.x, center.y * 0.95f),
                strokeWidth = stroke, cap = StrokeCap.Round,
            )
        }
        layer(w * 3.4f, 0.10f)
        layer(w * 2.0f, 0.25f)
        layer(w, 1f)
    }
}
