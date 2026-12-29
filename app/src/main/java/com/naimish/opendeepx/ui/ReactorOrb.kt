package com.naimish.opendeepx.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.naimish.opendeepx.model.VoiceHudState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Compose Arc-Reactor Hero Orb tuned for locked 60fps on Snapdragon 680 (Vivo Y35).
 * Animates via graphicsLayer & lightweight Canvas arcs (zero heavy blur passes).
 *
 * Reactive states:
 *  - IDLE: calm slow rotation + gentle breathing cyan/blue halo
 *  - LISTENING: faster pulsing concentric ripple waves + glowing core
 *  - THINKING: dual counter-rotating orbital arcs sweeping around core
 *  - SPEAKING: dynamic multi-bar curved waveform glow around outer ring
 *  - PAUSED / ERROR: amber shield / coral shimmer
 */
@Composable
fun ReactorOrb(
    state: VoiceHudState,
    size: Dp = 186.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "orbPress"
    )

    val infinite = rememberInfiniteTransition(label = "reactor")
    val spinSlow by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "spinSlow"
    )
    val spinCounter by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
        label = "spinCounter"
    )
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (state == VoiceHudState.LISTENING) 1400 else 3200, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "breath"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing)),
        label = "ripple"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "wave"
    )

    val primary = when (state) {
        VoiceHudState.PAUSED -> DeepXColors.AmberShield
        VoiceHudState.ERROR -> DeepXColors.CoralStop
        VoiceHudState.SPEAKING -> DeepXColors.EmeraldLive
        else -> DeepXColors.PrimaryCyan
    }
    val secondary = when (state) {
        VoiceHudState.PAUSED -> Color(0xFFFBBF24)
        VoiceHudState.ERROR -> Color(0xFFFDA4AF)
        VoiceHudState.SPEAKING -> DeepXColors.PrimaryCyan
        else -> DeepXColors.ElectricBlue
    }

    val boxModifier = if (onClick != null) {
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(interactionSource = interaction, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
    } else {
        modifier.size(size)
    }

    Box(contentAlignment = Alignment.Center, modifier = boxModifier) {
        Canvas(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    val bScale = 1f + breath * 0.035f
                    scaleX = bScale
                    scaleY = bScale
                }
        ) {
            val w = this.size.width
            val h = this.size.height
            val s = minOf(w, h)
            val center = Offset(w * 0.5f, h * 0.5f)
            val outerR = s * 0.45f

            // Soft radial ambient glow behind orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.24f + breath * 0.14f),
                        secondary.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = s * 0.5f
                ),
                radius = s * 0.5f,
                center = center
            )

            // LISTENING: pulsing concentric ripple waves
            if (state == VoiceHudState.LISTENING) {
                for (i in 0..1) {
                    val p = (ripple + i * 0.5f) % 1f
                    drawCircle(
                        color = primary.copy(alpha = (1f - p) * 0.45f),
                        radius = outerR * (0.58f + p * 0.48f),
                        center = center,
                        style = Stroke(width = 2.dp.toPx() * (1f - p * 0.5f))
                    )
                }
            }

            // Outer hairline orbital track
            drawCircle(
                color = primary.copy(alpha = 0.18f),
                radius = outerR * 0.96f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Dashed rotating orbital ring
            rotate(degrees = spinSlow, pivot = center) {
                drawCircle(
                    color = primary.copy(alpha = 0.52f),
                    radius = outerR * 0.84f,
                    center = center,
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f, 6f, 14f), 0f),
                        cap = StrokeCap.Round
                    )
                )
            }

            // THINKING: dual counter-rotating sweep arcs
            val arcSweepDeg = if (state == VoiceHudState.THINKING) 108f else 64f
            val arcRot = if (state == VoiceHudState.THINKING) spinCounter else -spinSlow * 1.4f
            rotate(degrees = arcRot, pivot = center) {
                val rArc = outerR * 0.72f
                val tl = Offset(center.x - rArc, center.y - rArc)
                val sz = Size(rArc * 2f, rArc * 2f)
                drawArc(
                    color = primary,
                    startAngle = 0f,
                    sweepAngle = arcSweepDeg,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = (if (state == VoiceHudState.THINKING) 3.4 else 2.2).dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondary.copy(alpha = 0.85f),
                    startAngle = 180f,
                    sweepAngle = arcSweepDeg,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = (if (state == VoiceHudState.THINKING) 3.4 else 2.0).dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // SPEAKING: dynamic radial waveform bars around outer ring
            if (state == VoiceHudState.SPEAKING) {
                val bars = 28
                val baseR = outerR * 0.78f
                for (i in 0 until bars) {
                    val angleRad = (i.toFloat() / bars) * (2f * PI.toFloat())
                    val amp = (0.35f + 0.65f * ((sin(wavePhase + i * 0.75f) + 1f) * 0.5f)) * (outerR * 0.22f)
                    val sx = center.x + cos(angleRad) * baseR
                    val sy = center.y + sin(angleRad) * baseR
                    val ex = center.x + cos(angleRad) * (baseR + amp)
                    val ey = center.y + sin(angleRad) * (baseR + amp)
                    drawLine(
                        color = primary.copy(alpha = 0.78f),
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Dark obsidian inner core socket
            drawCircle(
                color = Color(0xFF060D1A),
                radius = outerR * 0.56f,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF8FAFC).copy(alpha = 0.90f),
                        primary.copy(alpha = 0.72f + breath * 0.22f),
                        secondary.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerR * 0.54f
                ),
                radius = outerR * 0.54f,
                center = center
            )

            // Precision inner iris ring
            drawCircle(
                color = Color.White.copy(alpha = 0.35f + breath * 0.25f),
                radius = outerR * 0.38f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // Crisp reactor X mark anchored in center
        OpenDeepXMark(size = size * 0.25f, tint = if (state == VoiceHudState.PAUSED) DeepXColors.AmberShield else primary)
    }
}
