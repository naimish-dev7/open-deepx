package com.naimish.opendeepx.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reusable pure-Compose vector mark matching ic_launcher_foreground.xml.
 * Used in top bar, splash intro, assistant avatar, and onboarding headers.
 */
@Composable
fun OpenDeepXMark(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = DeepXColors.PrimaryCyan
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f

        // Subtle outer glow ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy),
                radius = s * 0.5f
            ),
            radius = s * 0.5f,
            center = Offset(cx, cy)
        )

        drawCircle(
            color = tint.copy(alpha = 0.42f),
            radius = s * 0.41f,
            center = Offset(cx, cy),
            style = Stroke(width = s * 0.045f)
        )

        // Futuristic reactor "X" blades
        val p1 = Path().apply {
            moveTo(cx - s * 0.24f, cy - s * 0.24f)
            lineTo(cx + s * 0.24f, cy + s * 0.24f)
            moveTo(cx + s * 0.24f, cy - s * 0.24f)
            lineTo(cx - s * 0.24f, cy + s * 0.24f)
        }
        drawPath(
            path = p1,
            color = tint,
            style = Stroke(width = s * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Upper luminous white chevron highlight
        val hi = Path().apply {
            moveTo(cx - s * 0.20f, cy - s * 0.20f)
            lineTo(cx, cy)
            lineTo(cx + s * 0.20f, cy - s * 0.20f)
        }
        drawPath(
            path = hi,
            color = Color(0xFFF8FAFC).copy(alpha = 0.92f),
            style = Stroke(width = s * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Diamond reactor core jewel
        val diamond = Path().apply {
            moveTo(cx, cy - s * 0.11f)
            lineTo(cx + s * 0.11f, cy)
            lineTo(cx, cy + s * 0.11f)
            lineTo(cx - s * 0.11f, cy)
            close()
        }
        drawPath(diamond, color = Color(0xFF050811))
        val core = Path().apply {
            moveTo(cx, cy - s * 0.06f)
            lineTo(cx + s * 0.06f, cy)
            lineTo(cx, cy + s * 0.06f)
            lineTo(cx - s * 0.06f, cy)
            close()
        }
        drawPath(core, color = Color(0xFFF8FAFC))
    }
}

/**
 * Lightweight hand-crafted ImageVector icons (zero material-icons-extended APK bloat).
 */
object DeepXIcons {

    private fun strokeIcon(
        name: String,
        block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    val Chat: ImageVector by lazy {
        strokeIcon("Chat") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 5f)
                horizontalLineTo(19f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineTo(15f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(10f)
                lineTo(5f, 20.5f)
                verticalLineTo(17f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(7f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
            }
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) {
                moveTo(8f, 10f); horizontalLineTo(16f)
                moveTo(8f, 13.5f); horizontalLineTo(13f)
            }
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 12f)
                arcToRelative(8f, 8f, 0f, true, true, 2.3f, 5.6f)
                moveTo(4f, 7.5f); verticalLineTo(12f); horizontalLineTo(8.5f)
                moveTo(12f, 7.5f); verticalLineTo(12f); lineTo(15.2f, 13.8f)
            }
        }
    }

    val Saved: ImageVector by lazy {
        strokeIcon("Saved") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 4f)
                horizontalLineTo(17.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, 1.5f)
                verticalLineTo(20f)
                lineTo(12f, 15.8f)
                lineTo(5f, 20f)
                verticalLineTo(5.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f); horizontalLineTo(14f)
                moveTo(18f, 7f); horizontalLineTo(20f)
                moveTo(4f, 12f); horizontalLineTo(7f)
                moveTo(11f, 12f); horizontalLineTo(20f)
                moveTo(4f, 17f); horizontalLineTo(13f)
                moveTo(17f, 17f); horizontalLineTo(20f)
            }
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f) {
                moveTo(16f, 5.2f); arcToRelative(1.8f, 1.8f, 0f, true, true, -0.01f, 0f)
                moveTo(9f, 10.2f); arcToRelative(1.8f, 1.8f, 0f, true, true, -0.01f, 0f)
                moveTo(15f, 15.2f); arcToRelative(1.8f, 1.8f, 0f, true, true, -0.01f, 0f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("Mic") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, 3f)
                verticalLineTo(11.5f)
                arcToRelative(3f, 3f, 0f, false, true, -6f, 0f)
                verticalLineTo(6.5f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, -3f)
                close()
                moveTo(6f, 11.2f)
                arcToRelative(6f, 6f, 0f, false, false, 12f, 0f)
                moveTo(12f, 17.2f); verticalLineTo(20.5f)
                moveTo(9f, 20.5f); horizontalLineTo(15f)
            }
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f); verticalLineTo(5f)
                moveTo(6.5f, 10.5f); lineTo(12f, 5f); lineTo(17.5f, 10.5f)
            }
        }
    }

    val Waveform: ImageVector by lazy {
        strokeIcon("Waveform") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round) {
                moveTo(5f, 10.5f); verticalLineTo(13.5f)
                moveTo(9f, 7f); verticalLineTo(17f)
                moveTo(13f, 4.5f); verticalLineTo(19.5f)
                moveTo(17f, 8f); verticalLineTo(16f)
                moveTo(20f, 10.8f); verticalLineTo(13.2f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5.5f); verticalLineTo(18.5f)
                moveTo(5.5f, 12f); horizontalLineTo(18.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.2f)
                lineTo(19f, 6.2f)
                verticalLineTo(11.6f)
                curveTo(19f, 16.0f, 16.0f, 19.3f, 12f, 20.8f)
                curveTo(8.0f, 19.3f, 5f, 16.0f, 5f, 11.6f)
                verticalLineTo(6.2f)
                close()
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 9.5f); lineTo(12f, 15f); lineTo(17.5f, 9.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 12.5f); lineTo(10f, 17f); lineTo(18.5f, 7.5f)
            }
        }
    }

    val Doc: ImageVector by lazy {
        strokeIcon("Doc") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 4f); horizontalLineTo(14f); lineTo(18f, 8f); verticalLineTo(19f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, 1.5f)
                horizontalLineTo(7f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, -1.5f)
                verticalLineTo(5.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f)
                close()
                moveTo(9f, 12f); horizontalLineTo(15f)
                moveTo(9f, 15.5f); horizontalLineTo(13.5f)
            }
        }
    }

    val Compass: ImageVector by lazy {
        strokeIcon("Compass") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f); arcToRelative(8.5f, 8.5f, 0f, true, true, -0.01f, 0f)
                moveTo(15.5f, 8.5f); lineTo(13.6f, 13.6f); lineTo(8.5f, 15.5f); lineTo(10.4f, 10.4f); close()
            }
        }
    }

    val Reply: ImageVector by lazy {
        strokeIcon("Reply") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 7f); lineTo(4.5f, 12f); lineTo(9.5f, 17f)
                moveTo(5f, 12f); horizontalLineTo(14.5f)
                arcToRelative(5f, 5f, 0f, false, true, 5f, 5f)
                verticalLineTo(18.5f)
            }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("Play") {
            path(fill = SolidColor(Color.White)) {
                moveTo(8.5f, 6.2f); lineTo(18f, 12f); lineTo(8.5f, 17.8f); close()
            }
        }
    }
}
