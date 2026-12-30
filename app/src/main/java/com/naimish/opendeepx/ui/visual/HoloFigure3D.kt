package com.naimish.opendeepx.ui.visual

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Original sculpted angular holographic armored bust/head figure in pure Compose Canvas.
 * Zero trademarked art or external assets — hand-crafted normalized 3D vertex/edge arrays
 * with perspective projection, natural blinking visor, talking jaw plate + harmonic bars,
 * head-turn target tracking while acting, laser visor scanline, and orbit drag spring-back.
 */
@Composable
fun HoloFigure3D(
    telemetry: AgentVisualTelemetry,
    size: Dp = 204.dp,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val mode = telemetry.mode
    val palette = telemetry.palette
    val blinkingOn = telemetry.blinkingEnabled
    val lipSyncOn = telemetry.lipSyncEnabled
    val reduced = telemetry.reducedMotion

    // Orbit drag that springs smoothly back to front gaze
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val smoothYaw by animateFloatAsState(
        targetValue = if (isDragging) dragYaw else (telemetry.targetNormX * 0.34f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "holoYaw"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = when {
            isDragging -> dragPitch
            mode == AgentVisualMode.LISTENING -> 0.12f
            mode == AgentVisualMode.ACTING -> telemetry.targetNormY * 0.22f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "holoPitch"
    )

    // Natural randomized visor blink cycle (~3.0–5.5s, quick ~140ms close/open, occasional double blink)
    var blinkClosed by remember { mutableStateOf(false) }
    var manualBlinkPulse by remember { mutableStateOf(false) }

    LaunchedEffect(blinkingOn, mode, manualBlinkPulse) {
        if (manualBlinkPulse) {
            blinkClosed = true; delay(130L); blinkClosed = false
            manualBlinkPulse = false
        }
        if (!blinkingOn || mode == AgentVisualMode.PAUSED_BANKING) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(2900L, 5400L))
            blinkClosed = true
            delay(135L)
            blinkClosed = false
            if (Random.nextFloat() < 0.24f) {
                delay(140L)
                blinkClosed = true
                delay(115L)
                blinkClosed = false
            }
        }
    }

    val eyeOpen by animateFloatAsState(
        targetValue = if (mode == AgentVisualMode.PAUSED_BANKING) 0.14f else if (blinkClosed) 0.08f else 1f,
        animationSpec = tween(durationMillis = if (blinkClosed) 70 else 110),
        label = "eyeOpen"
    )

    val infinite = rememberInfiniteTransition(label = "holoLoop")
    val drift by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (reduced) 6000 else 3800), RepeatMode.Reverse),
        label = "holoDrift"
    )
    val ringSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (mode == AgentVisualMode.THINKING) 2800 else 11000, easing = LinearEasing)),
        label = "holoRing"
    )
    val scanY by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "holoScan"
    )
    val talkWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing)),
        label = "holoTalk"
    )

    val primaryTarget = when (mode) {
        AgentVisualMode.ERROR -> Color(0xFFFB7185)
        AgentVisualMode.PAUSED_BANKING -> Color(0xFFF59E0B)
        else -> palette.primary
    }
    val secondaryTarget = when (mode) {
        AgentVisualMode.ERROR -> Color(0xFFEF4444)
        AgentVisualMode.PAUSED_BANKING -> Color(0xFF94A3B8)
        else -> palette.secondary
    }
    val primary by animateColorAsState(primaryTarget, tween(280), label = "holoPrimary")
    val secondary by animateColorAsState(secondaryTarget, tween(280), label = "holoSecondary")

    // Normalized original angular armored head/bust mesh vertices (x, y, z)
    val meshVerts = remember {
        arrayOf(
            // Helmet crown (0..4)
            floatArrayOf(0f, -0.78f, 0.08f),     // 0 apex
            floatArrayOf(-0.28f, -0.68f, 0.16f), // 1 brow crown L
            floatArrayOf(0.28f, -0.68f, 0.16f),  // 2 brow crown R
            floatArrayOf(-0.42f, -0.42f, 0.0f),  // 3 temple L
            floatArrayOf(0.42f, -0.42f, 0.0f),   // 4 temple R
            // Brow & faceplate ridge (5..8)
            floatArrayOf(-0.34f, -0.26f, 0.34f), // 5 brow L
            floatArrayOf(0f, -0.32f, 0.42f),     // 6 brow center
            floatArrayOf(0.34f, -0.26f, 0.34f),  // 7 brow R
            floatArrayOf(0f, -0.02f, 0.46f),     // 8 nose bridge
            // Cheekbones & side vents (9..12)
            floatArrayOf(-0.42f, -0.04f, 0.18f), // 9 cheek L
            floatArrayOf(0.42f, -0.04f, 0.18f),  // 10 cheek R
            floatArrayOf(-0.48f, -0.18f, -0.05f),// 11 vent L
            floatArrayOf(0.48f, -0.18f, -0.05f), // 12 vent R
            // Articulated jaw / chin plate (13..15)
            floatArrayOf(-0.28f, 0.24f, 0.26f),  // 13 jaw L
            floatArrayOf(0.28f, 0.24f, 0.26f),   // 14 jaw R
            floatArrayOf(0f, 0.36f, 0.36f),      // 15 chin tip
            // Segmented neck/collar (16..18)
            floatArrayOf(-0.22f, 0.46f, 0.05f),  // 16 neck L
            floatArrayOf(0.22f, 0.46f, 0.05f),   // 17 neck R
            floatArrayOf(0f, 0.56f, 0.22f),      // 18 collar center
            // Broad armored shoulders (19..22)
            floatArrayOf(-0.76f, 0.68f, -0.04f), // 19 shoulder outer L
            floatArrayOf(0.76f, 0.68f, -0.04f),  // 20 shoulder outer R
            floatArrayOf(-0.56f, 0.90f, 0.12f),  // 21 chest lower L
            floatArrayOf(0.56f, 0.90f, 0.12f),   // 22 chest lower R
            // Chest core center (23)
            floatArrayOf(0f, 0.72f, 0.28f)       // 23 chest arc core
        )
    }
    val meshEdges = remember {
        arrayOf(
            intArrayOf(0, 1), intArrayOf(0, 2), intArrayOf(0, 6),
            intArrayOf(1, 3), intArrayOf(2, 4), intArrayOf(1, 5), intArrayOf(2, 7),
            intArrayOf(3, 11), intArrayOf(4, 12), intArrayOf(3, 5), intArrayOf(4, 7),
            intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(6, 8),
            intArrayOf(5, 9), intArrayOf(7, 10), intArrayOf(9, 11), intArrayOf(10, 12),
            intArrayOf(9, 8), intArrayOf(10, 8),
            intArrayOf(9, 13), intArrayOf(10, 14), intArrayOf(13, 15), intArrayOf(14, 15),
            intArrayOf(13, 16), intArrayOf(14, 17), intArrayOf(16, 18), intArrayOf(17, 18),
            intArrayOf(15, 18),
            intArrayOf(16, 19), intArrayOf(17, 20), intArrayOf(19, 21), intArrayOf(20, 22),
            intArrayOf(18, 21), intArrayOf(18, 22), intArrayOf(21, 23), intArrayOf(22, 23),
            intArrayOf(18, 23)
        )
    }

    val proj = remember { Array(meshVerts.size) { ProjectedPoint() } }
    val scratch = remember { Vec3() }
    val facePath = remember { Path() }

    val cornerStatus = when (mode) {
        AgentVisualMode.ACTING -> if (telemetry.activeToolName.contains("read")) "READING" else if (telemetry.activeToolName.contains("mcp")) "MCP ACTIVE" else "TAPPING"
        AgentVisualMode.LISTENING -> "LISTENING"
        AgentVisualMode.THINKING -> "THINKING"
        AgentVisualMode.SPEAKING -> "SPEAKING"
        AgentVisualMode.PAUSED_BANKING -> "PAUSED"
        AgentVisualMode.ERROR -> "ALERT"
        AgentVisualMode.IDLE -> "STANDBY"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .pointerInput(onTap) {
                detectTapGestures(
                    onTap = {
                        manualBlinkPulse = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTap?.invoke()
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false; dragYaw = 0f; dragPitch = 0f },
                    onDragCancel = { isDragging = false; dragYaw = 0f; dragPitch = 0f }
                ) { change, drag ->
                    change.consume()
                    dragYaw = (dragYaw + drag.x * 0.010f).coerceIn(-0.62f, 0.62f)
                    dragPitch = (dragPitch + drag.y * 0.008f).coerceIn(-0.4f, 0.4f)
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = if (reduced) 0f else drift * 4f
                }
        ) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * 0.5f
            val cy = h * 0.46f
            val scale = minOf(w, h) * 0.46f
            val yaw = smoothYaw + (if (reduced) 0f else drift * 0.045f)
            val pitch = smoothPitch

            // 1. Subtle radial ambient holographic aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.22f), secondary.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = minOf(w, h) * 0.5f
                ),
                radius = minOf(w, h) * 0.5f,
                center = Offset(cx, cy)
            )

            // 2. Orbiting holographic HUD rings + calibration ticks behind head
            rotate(degrees = ringSpin, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = primary.copy(alpha = 0.24f),
                    radius = scale * 0.96f,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 16f), 0f)
                    )
                )
            }
            rotate(degrees = -ringSpin * 0.6f, pivot = Offset(cx, cy)) {
                val r = scale * 0.84f
                val tl = Offset(cx - r, cy - r)
                val sz = Size(r * 2f, r * 2f)
                drawArc(secondary.copy(alpha = 0.45f), 20f, 55f, false, tl, sz, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                drawArc(primary.copy(alpha = 0.45f), 200f, 55f, false, tl, sz, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }

            // 3. Synchronized jaw-plate dip while speaking
            val talkAmp = if (lipSyncOn && mode == AgentVisualMode.SPEAKING) {
                (0.35f + 0.65f * ((sin(talkWave) + 1f) * 0.5f)) * (0.55f + telemetry.speechLevel * 0.45f)
            } else {
                0f
            }
            val jawDip = talkAmp * 0.055f

            // Project all 3D vertices
            for (i in meshVerts.indices) {
                val v = meshVerts[i]
                val yMod = if (i in 13..15) v[1] + jawDip else v[1]
                Math3D.rotateXY(v[0], yMod, v[2], yaw, pitch, scratch)
                Math3D.project(scratch, cx, cy, scale, 3.0f, proj[i])
            }

            // 4. Translucent holographic faceplate fill
            facePath.reset()
            facePath.moveTo(proj[0].sx, proj[0].sy)
            facePath.lineTo(proj[2].sx, proj[2].sy)
            facePath.lineTo(proj[4].sx, proj[4].sy)
            facePath.lineTo(proj[10].sx, proj[10].sy)
            facePath.lineTo(proj[14].sx, proj[14].sy)
            facePath.lineTo(proj[15].sx, proj[15].sy)
            facePath.lineTo(proj[13].sx, proj[13].sy)
            facePath.lineTo(proj[9].sx, proj[9].sy)
            facePath.lineTo(proj[3].sx, proj[3].sy)
            facePath.lineTo(proj[1].sx, proj[1].sy)
            facePath.close()
            drawPath(
                path = facePath,
                brush = Brush.verticalGradient(
                    listOf(
                        primary.copy(alpha = 0.24f),
                        Color(0xFF0A1426).copy(alpha = 0.72f),
                        secondary.copy(alpha = 0.16f)
                    )
                )
            )

            // 5. Crisp holographic wireframe edges
            for (e in meshEdges) {
                val a = proj[e[0]]
                val b = proj[e[1]]
                val depthAlpha = (0.32f + ((a.depth + b.depth) * 0.5f - 0.8f) * 0.8f).coerceIn(0.24f, 0.92f)
                drawLine(
                    color = primary.copy(alpha = depthAlpha),
                    start = Offset(a.sx, a.sy),
                    end = Offset(b.sx, b.sy),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 6. Recessed vent ring pulses while listening
            if (mode == AgentVisualMode.LISTENING) {
                val pulseR = (4.5f + telemetry.micLevel * 8f).dp.toPx()
                drawCircle(primary.copy(alpha = 0.55f), pulseR, Offset(proj[11].sx, proj[11].sy), style = Stroke(1.4.dp.toPx()))
                drawCircle(primary.copy(alpha = 0.55f), pulseR, Offset(proj[12].sx, proj[12].sy), style = Stroke(1.4.dp.toPx()))
            }

            // 7. Twin luminous visor/eye slits with smooth blinking + pupil telemetry glow
            val eyeY = (proj[5].sy + proj[9].sy) * 0.48f
            val leftEyeX = (proj[5].sx + proj[6].sx) * 0.52f
            val rightEyeX = (proj[7].sx + proj[6].sx) * 0.48f
            val eyeW = scale * 0.23f
            val eyeH = (scale * 0.068f * eyeOpen).coerceAtLeast(1.8f)

            listOf(leftEyeX to -1f, rightEyeX to 1f).forEach { (ex, tiltDir) ->
                val ePath = Path().apply {
                    moveTo(ex - eyeW * 0.5f, eyeY - eyeH * 0.35f + tiltDir * -2f)
                    lineTo(ex + eyeW * 0.5f, eyeY - eyeH * 0.45f - tiltDir * -2f)
                    lineTo(ex + eyeW * 0.44f, eyeY + eyeH * 0.55f)
                    lineTo(ex - eyeW * 0.44f, eyeY + eyeH * 0.55f)
                    close()
                }
                drawPath(ePath, color = palette.core.copy(alpha = 0.92f))
                drawPath(
                    ePath,
                    color = primary.copy(alpha = 0.85f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }

            // 8. Talking harmonic voice bars behind lower mouth seam
            if (lipSyncOn && mode == AgentVisualMode.SPEAKING) {
                val mx = proj[15].sx
                val my = (proj[8].sy + proj[15].sy) * 0.55f
                val bars = 5
                for (i in 0 until bars) {
                    val bx = mx + (i - 2) * (scale * 0.085f)
                    val bh = (4f + 12f * ((sin(talkWave + i * 0.9f) + 1f) * 0.5f) * (0.4f + telemetry.speechLevel * 0.6f))
                    drawRoundRect(
                        color = palette.core.copy(alpha = 0.88f),
                        topLeft = Offset(bx - 1.5.dp.toPx(), my - bh * 0.5f),
                        size = Size(3.dp.toPx(), bh),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }

            // 9. Vertical laser scanline sweep across visor while reading/acting
            if (mode == AgentVisualMode.ACTING || mode == AgentVisualMode.THINKING) {
                val syLine = cy + scanY * scale
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, primary.copy(alpha = 0.88f), palette.core, primary.copy(alpha = 0.88f), Color.Transparent)
                    ),
                    start = Offset(cx - scale * 0.45f, syLine),
                    end = Offset(cx + scale * 0.45f, syLine),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // 10. Glowing hexagonal chest arc core
            val coreCenter = Offset(proj[23].sx, proj[23].sy)
            val coreR = scale * (0.145f + talkAmp * 0.03f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.core, primary.copy(alpha = 0.85f), Color.Transparent),
                    center = coreCenter,
                    radius = coreR * 1.9f
                ),
                radius = coreR * 1.9f,
                center = coreCenter
            )
            drawCircle(palette.core, coreR * 0.55f, coreCenter)
            drawCircle(primary, coreR * 0.92f, coreCenter, style = Stroke(width = 1.6.dp.toPx()))

            // 11. Subtle HUD calibration corner brackets
            val br = 12.dp.toPx()
            val pad = 10.dp.toPx()
            val bc = primary.copy(alpha = 0.45f)
            val bw = 1.2.dp.toPx()
            // TL
            drawLine(bc, Offset(pad, pad), Offset(pad + br, pad), bw)
            drawLine(bc, Offset(pad, pad), Offset(pad, pad + br), bw)
            // TR
            drawLine(bc, Offset(w - pad, pad), Offset(w - pad - br, pad), bw)
            drawLine(bc, Offset(w - pad, pad), Offset(w - pad, pad + br), bw)
            // BL
            drawLine(bc, Offset(pad, h - pad), Offset(pad + br, h - pad), bw)
            drawLine(bc, Offset(pad, h - pad), Offset(pad, h - pad - br), bw)
            // BR
            drawLine(bc, Offset(w - pad, h - pad), Offset(w - pad - br, h - pad), bw)
            drawLine(bc, Offset(w - pad, h - pad), Offset(w - pad, h - pad - br), bw)
        }

        // Crisp zero-emoji corner telemetry label
        Text(
            text = cornerStatus,
            color = primary.copy(alpha = 0.85f),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp, end = 16.dp)
        )
    }
}
