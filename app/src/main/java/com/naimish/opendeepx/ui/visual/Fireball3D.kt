package com.naimish.opendeepx.ui.visual

import android.graphics.RuntimeShader
import android.os.Build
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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * True 3D-projected volumetric plasma fireball built in pure Kotlin Compose Canvas.
 * - Multi-layer incandescent core sphere
 * - 3D Fibonacci-sphere distributed flame particles & rising wisps (zero per-frame allocations)
 * - 4 swirling 3D orbital plasma ribbons with additive BlendMode.Plus (safe normal fallback)
 * - Optional Android 13+ (API 33+) AGSL RuntimeShader heat distortion strictly gated to HIGH quality
 * - Interactive 3D drag spin with momentum decay + tap to toggle Listening
 */
@Composable
fun Fireball3D(
    telemetry: AgentVisualTelemetry,
    size: Dp = 196.dp,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val mode = telemetry.mode
    val palette = telemetry.palette
    val quality = telemetry.quality
    val reduced = telemetry.reducedMotion

    val particleCount = when (quality) {
        GraphicsQuality.HIGH -> 108
        GraphicsQuality.AUTO -> 68
        GraphicsQuality.BATTERY_SAVER -> 34
    }

    // Precomputed Fibonacci-sphere particle base vectors (allocated once per quality tier)
    val baseParticles = remember(particleCount) {
        Array(particleCount) { i ->
            val phi = acos(1f - 2f * (i + 0.5f) / particleCount.toFloat())
            val theta = (PI * (1.0 + sqrt(5.0)) * i).toFloat()
            floatArrayOf(
                (sin(phi) * cos(theta)).toFloat(),
                cos(phi).toFloat(),
                (sin(phi) * sin(theta)).toFloat(),
                (i % 7) / 6f // phase seed
            )
        }
    }
    val scratchVec = remember { Vec3() }
    val scratchPt = remember { ProjectedPoint() }
    val ribbonPath = remember { Path() }

    // Interactive 3D spin with momentum decay
    var spinYaw by remember { mutableFloatStateOf(0f) }
    var spinPitch by remember { mutableFloatStateOf(0.18f) }
    var velYaw by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            if (kotlin.math.abs(velYaw) > 0.0005f) {
                spinYaw += velYaw
                velYaw *= 0.94f
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "fireball3d")
    val timeRad by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (reduced) 9000 else 5200, easing = LinearEasing)
        ),
        label = "fbTime"
    )
    val fastRad by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (reduced) 4200 else 1900, easing = LinearEasing)
        ),
        label = "fbFast"
    )
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (mode == AgentVisualMode.PAUSED_BANKING) 3600 else 1800),
            RepeatMode.Reverse
        ),
        label = "fbBreath"
    )

    // Reactive color transitions
    val targetCoreColor = when (mode) {
        AgentVisualMode.ERROR -> Color(0xFFFEE2E2)
        AgentVisualMode.PAUSED_BANKING -> Color(0xFF94A3B8)
        AgentVisualMode.ACTING -> Color(0xFFFFFFFF)
        else -> palette.core
    }
    val targetMidColor = when (mode) {
        AgentVisualMode.ERROR -> Color(0xFFEF4444)
        AgentVisualMode.PAUSED_BANKING -> Color(0xFF475569)
        AgentVisualMode.SPEAKING -> Color(0xFFFBBF24)
        else -> palette.primary
    }
    val targetOuterColor = when (mode) {
        AgentVisualMode.ERROR -> Color(0xFF991B1B)
        AgentVisualMode.PAUSED_BANKING -> Color(0xFF1E293B)
        else -> palette.ember
    }
    val coreCol by animateColorAsState(targetCoreColor, tween(320), label = "fbCore")
    val midCol by animateColorAsState(targetMidColor, tween(320), label = "fbMid")
    val outerCol by animateColorAsState(targetOuterColor, tween(320), label = "fbOut")

    val pressScale by animateFloatAsState(
        targetValue = pressed,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "fbScale"
    )

    // Optional Android 13+ AGSL heat/plasma turbulence shader strictly gated to API 33+ & HIGH quality
    val agslBrush = remember(quality) {
        if (Build.VERSION.SDK_INT >= 33 && quality == GraphicsQuality.HIGH) {
            runCatching {
                val src = """
                    uniform float2 uRes;
                    uniform float uTime;
                    uniform float4 uColA;
                    uniform float4 uColB;
                    half4 main(float2 p) {
                        float2 uv = (p - 0.5 * uRes) / max(1.0, min(uRes.x, uRes.y));
                        float r = length(uv);
                        float ang = atan(uv.y, uv.x);
                        float turb = sin(ang * 5.0 + uTime * 2.0) * 0.04 + sin(r * 18.0 - uTime * 3.0) * 0.03;
                        float glow = smoothstep(0.46, 0.06, r + turb);
                        float3 col = mix(uColB.rgb, uColA.rgb, smoothstep(0.32, 0.04, r));
                        return half4(col * glow, glow * 0.45);
                    }
                """.trimIndent()
                RuntimeShader(src)
            }.getOrNull()
        } else {
            null
        }
    }

    val useAdditive = quality != GraphicsQuality.BATTERY_SAVER
    val energyAmp = when (mode) {
        AgentVisualMode.IDLE -> 0.08f
        AgentVisualMode.LISTENING -> 0.14f + telemetry.micLevel * 0.24f
        AgentVisualMode.THINKING -> 0.18f
        AgentVisualMode.SPEAKING -> 0.16f + telemetry.speechLevel * 0.28f
        AgentVisualMode.ACTING -> 0.26f
        AgentVisualMode.PAUSED_BANKING -> 0.02f
        AgentVisualMode.ERROR -> 0.30f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .pointerInput(onTap) {
                detectTapGestures(
                    onPress = {
                        pressed = 0.92f
                        tryAwaitRelease()
                        pressed = 1f
                    },
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTap?.invoke()
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    spinYaw += drag.x * 0.012f
                    spinPitch = (spinPitch + drag.y * 0.008f).coerceIn(-0.9f, 0.9f)
                    velYaw = drag.x * 0.0025f
                }
            }
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val baseR = minOf(w, h) * 0.34f
            val activePhase = if (mode == AgentVisualMode.THINKING || mode == AgentVisualMode.ACTING) fastRad else timeRad
            val yaw = spinYaw + activePhase * (if (mode == AgentVisualMode.PAUSED_BANKING) 0.25f else 1.0f)
            val pitch = spinPitch + sin(timeRad) * 0.10f

            // Optional AGSL plasma turbulence aura on Android 13+ HIGH
            if (Build.VERSION.SDK_INT >= 33 && agslBrush != null) {
                agslBrush.setFloatUniform("uRes", w, h)
                agslBrush.setFloatUniform("uTime", activePhase)
                agslBrush.setColorUniform("uColA", midCol.copy(alpha = 1f).toArgbInt())
                agslBrush.setColorUniform("uColB", outerCol.copy(alpha = 1f).toArgbInt())
                drawCircle(
                    brush = ShaderBrush(agslBrush),
                    radius = minOf(w, h) * 0.5f,
                    center = Offset(cx, cy)
                )
            }

            // 1. Deep outer halo aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        midCol.copy(alpha = if (mode == AgentVisualMode.PAUSED_BANKING) 0.18f else 0.38f + breath * 0.16f),
                        outerCol.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minOf(w, h) * 0.5f
                ),
                radius = minOf(w, h) * 0.5f,
                center = Offset(cx, cy)
            )

            // 2. Back-side 3D Fibonacci flame particles
            val bm = if (useAdditive) BlendMode.Plus else BlendMode.SrcOver
            for (i in 0 until baseParticles.size) {
                val p = baseParticles[i]
                val pulseR = 1.0f + sin(activePhase * 2f + p[3] * 6.28f) * energyAmp + breath * 0.08f
                Math3D.rotateXY(p[0] * pulseR, p[1] * pulseR, p[2] * pulseR, yaw + p[3] * 0.4f, pitch, scratchVec)
                if (scratchVec.z > 0f) continue
                Math3D.project(scratchVec, cx, cy, baseR * 1.15f, 3.2f, scratchPt)
                val alpha = (0.18f + (scratchVec.z + 1.2f) * 0.22f).coerceIn(0.08f, 0.45f)
                drawCircle(
                    color = outerCol.copy(alpha = alpha),
                    radius = (2.2f + scratchPt.depth * 2.2f).coerceIn(1.5f, 5.5f),
                    center = Offset(scratchPt.sx, scratchPt.sy),
                    blendMode = bm
                )
            }

            // 3. Multi-layer incandescent volumetric core sphere
            val coreScale = 1f + breath * (if (mode == AgentVisualMode.PAUSED_BANKING) 0.03f else 0.09f) +
                telemetry.speechLevel * 0.12f + telemetry.micLevel * 0.08f
            val rCore = baseR * 0.86f * coreScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreCol,
                        midCol.copy(alpha = 0.92f),
                        outerCol.copy(alpha = 0.65f),
                        Color.Transparent
                    ),
                    center = Offset(cx - rCore * 0.1f, cy - rCore * 0.1f),
                    radius = rCore * 1.18f
                ),
                radius = rCore * 1.18f,
                center = Offset(cx, cy)
            )

            // SPEAKING: crisp radial solar flare wave ring
            if (mode == AgentVisualMode.SPEAKING || mode == AgentVisualMode.ERROR) {
                val waveR = baseR * (0.95f + breath * 0.45f + telemetry.speechLevel * 0.25f)
                drawCircle(
                    color = (if (mode == AgentVisualMode.ERROR) Color(0xFFFB7185) else midCol).copy(alpha = (1f - breath) * 0.65f),
                    radius = waveR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            // 4. Four swirling 3D orbital plasma ribbons
            val ribbonCount = if (quality == GraphicsQuality.BATTERY_SAVER) 2 else 4
            for (rIdx in 0 until ribbonCount) {
                ribbonPath.reset()
                val tilt = 0.42f + rIdx * 0.56f
                val dir = if (rIdx % 2 == 0) 1f else -1f
                val rYaw = yaw * dir + rIdx * 1.2f
                val steps = if (quality == GraphicsQuality.BATTERY_SAVER) 20 else 32
                var started = false
                for (s in 0..steps) {
                    val ang = (s.toFloat() / steps) * (2f * PI.toFloat())
                    val rr = 1.02f + sin(ang * 3f + activePhase * 2f) * (0.06f + energyAmp * 0.3f)
                    val x = cos(ang) * rr
                    val y = sin(ang) * rr * sin(tilt)
                    val z = sin(ang) * rr * cos(tilt)
                    Math3D.rotateXY(x, y, z, rYaw, pitch + rIdx * 0.25f, scratchVec)
                    Math3D.project(scratchVec, cx, cy, baseR * 1.08f, 3.2f, scratchPt)
                    if (!started) {
                        ribbonPath.moveTo(scratchPt.sx, scratchPt.sy)
                        started = true
                    } else {
                        ribbonPath.lineTo(scratchPt.sx, scratchPt.sy)
                    }
                }
                drawPath(
                    path = ribbonPath,
                    color = (if (rIdx % 2 == 0) midCol else palette.secondary).copy(
                        alpha = if (mode == AgentVisualMode.PAUSED_BANKING) 0.22f else 0.58f
                    ),
                    style = Stroke(width = (if (mode == AgentVisualMode.THINKING) 2.4 else 1.7).dp.toPx(), cap = StrokeCap.Round),
                    blendMode = bm
                )
            }

            // 5. Front-side 3D luminous particles & rising embers
            for (i in 0 until baseParticles.size) {
                val p = baseParticles[i]
                val pulseR = 1.02f + sin(activePhase * 2.2f + p[3] * 6.28f) * energyAmp
                val rise = if (mode == AgentVisualMode.PAUSED_BANKING) 0f else ((sin(timeRad + p[3] * 9f) * 0.08f))
                Math3D.rotateXY(p[0] * pulseR, p[1] * pulseR - rise, p[2] * pulseR, yaw + p[3] * 0.4f, pitch, scratchVec)
                if (scratchVec.z <= 0f) continue
                Math3D.project(scratchVec, cx, cy, baseR * 1.18f, 3.2f, scratchPt)
                val alpha = (0.35f + scratchVec.z * 0.55f).coerceIn(0.25f, 0.95f)
                drawCircle(
                    color = (if (i % 4 == 0) coreCol else midCol).copy(alpha = alpha),
                    radius = (1.8f + scratchPt.depth * 2.8f).coerceIn(1.5f, 6.2f),
                    center = Offset(scratchPt.sx, scratchPt.sy),
                    blendMode = bm
                )
            }

            // 6. ACTING: directional plasma arc jet pointing toward active touch/scroll target
            if (mode == AgentVisualMode.ACTING) {
                val tx = cx + telemetry.targetNormX * (w * 0.46f)
                val ty = cy + telemetry.targetNormY * (h * 0.46f)
                drawLine(
                    brush = Brush.linearGradient(listOf(coreCol, midCol, Color.Transparent), Offset(cx, cy), Offset(tx, ty)),
                    start = Offset(cx, cy),
                    end = Offset(tx, ty),
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    blendMode = bm
                )
                drawCircle(
                    color = coreCol.copy(alpha = 0.9f),
                    radius = 5.dp.toPx(),
                    center = Offset(tx, ty)
                )
            }
        }
    }
}

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f).toInt().coerceIn(0, 255)
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
