package com.naimish.opendeepx.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.LiveDiagState
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import com.naimish.opendeepx.ui.visual.AgentVisualTelemetry
import com.naimish.opendeepx.ui.visual.Fireball3D
import com.naimish.opendeepx.ui.visual.HeroVisualStyle
import com.naimish.opendeepx.ui.visual.HoloFigure3D
import com.naimish.opendeepx.voice.DeviceTelemetry
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Full-screen calm obsidian "Jarvis Mode" Cinema HUD.
 * Pure Kotlin, zero emojis, zero cluttering card borders.
 * Swipe up or tap the top-right exit control to return to Cockpit/Chat.
 */
@Composable
fun JarvisCinemaHud(
    visual: AgentVisualTelemetry,
    hudState: VoiceHudState,
    liveDiag: LiveDiagState,
    pausedForBanking: Boolean,
    orbScale: Float,
    onToggleBanking: () -> Unit,
    onSwapHero: () -> Unit,
    onToggleLive: () -> Unit,
    onStopLive: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(DeviceTelemetry.read(context)) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            snapshot = DeviceTelemetry.read(context)
            delay(15_000L)
        }
    }

    val liveActive = hudState == VoiceHudState.LISTENING ||
        hudState == VoiceHudState.SPEAKING ||
        liveDiag.wsState in setOf("CONNECTING", "SETUP_SENT", "READY", "AUDIO_RX")

    val levelRaw = max(visual.micLevel, visual.speechLevel).coerceIn(0f, 1f)
    val smoothLevel by animateFloatAsState(
        targetValue = levelRaw,
        animationSpec = tween(durationMillis = 80),
        label = "hudAudioLevel"
    )

    val effectiveHero = when (visual.heroStyle) {
        HeroVisualStyle.FIREBALL -> HeroVisualStyle.FIREBALL
        HeroVisualStyle.HOLO_FIGURE -> HeroVisualStyle.HOLO_FIGURE
        HeroVisualStyle.DUAL_SWITCH -> visual.activeDualTab
    }

    val statusText = when {
        pausedForBanking -> "Banking pause active"
        visual.mode == AgentVisualMode.ACTING && visual.activeToolName.isNotBlank() ->
            "Executing ${visual.activeToolName}"
        hudState == VoiceHudState.SPEAKING || visual.mode == AgentVisualMode.SPEAKING -> "Speaking"
        hudState == VoiceHudState.THINKING || visual.mode == AgentVisualMode.THINKING -> "Processing"
        hudState == VoiceHudState.LISTENING || visual.mode == AgentVisualMode.LISTENING -> "Listening"
        hudState == VoiceHudState.ERROR || visual.mode == AgentVisualMode.ERROR -> "Link fault"
        else -> "Standing by"
    }

    val accent = when {
        pausedForBanking -> DeepXColors.AmberShield
        hudState == VoiceHudState.ERROR || visual.mode == AgentVisualMode.ERROR -> DeepXColors.CoralStop
        hudState == VoiceHudState.SPEAKING -> visual.palette.primary
        hudState == VoiceHudState.LISTENING -> DeepXColors.EmeraldLive
        else -> visual.palette.primary
    }
    val shieldTint by animateColorAsState(
        if (pausedForBanking) DeepXColors.AmberShield else Color.White.copy(alpha = 0.55f),
        label = "cinemaShield"
    )

    val showCaption = liveDiag.lastCaption.isNotBlank() &&
        (hudState == VoiceHudState.SPEAKING || visual.speechLevel > 0.04f)

    val infinite = rememberInfiniteTransition(label = "hudIdleWave")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wavePhase"
    )
    val ringAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (liveActive) 18000 else 36000, easing = androidx.compose.animation.core.LinearEasing),
            RepeatMode.Restart
        ),
        label = "ringAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A1120), Color(0xFF050811), Color(0xFF02040A)),
                    radius = 1250f
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                        if (dragAccum < -110f) {
                            dragAccum = 0f
                            onExit()
                        }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle ambient core halo + rotating precision arc-reactor tick ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.46f
            val haloAlpha = (0.10f + smoothLevel * 0.22f).coerceAtMost(0.36f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = haloAlpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = size.minDimension * (0.48f + smoothLevel * 0.14f)
                ),
                radius = size.minDimension * 0.62f,
                center = Offset(cx, cy)
            )
            if (!visual.reducedMotion) {
                val rOuter = size.minDimension * (0.40f + smoothLevel * 0.025f)
                val rInner = size.minDimension * 0.35f
                val alphaRing = (0.11f + smoothLevel * 0.22f).coerceAtMost(0.35f)
                drawCircle(
                    color = accent.copy(alpha = alphaRing * 0.55f),
                    radius = rOuter,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2f)
                )
                rotate(degrees = ringAngle, pivot = Offset(cx, cy)) {
                    drawArc(
                        color = accent.copy(alpha = alphaRing),
                        startAngle = 0f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter, cy - rOuter),
                        size = Size(rOuter * 2f, rOuter * 2f),
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accent.copy(alpha = alphaRing),
                        startAngle = 180f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter, cy - rOuter),
                        size = Size(rOuter * 2f, rOuter * 2f),
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                }
                rotate(degrees = -ringAngle * 0.6f, pivot = Offset(cx, cy)) {
                    val ticks = 24
                    for (t in 0 until ticks) {
                        val ang = Math.toRadians((t * (360.0 / ticks)))
                        val major = t % 6 == 0
                        val len = if (major) 9f else 4.5f
                        val x1 = cx + (kotlin.math.cos(ang) * rInner).toFloat()
                        val y1 = cy + (kotlin.math.sin(ang) * rInner).toFloat()
                        val x2 = cx + (kotlin.math.cos(ang) * (rInner - len)).toFloat()
                        val y2 = cy + (kotlin.math.sin(ang) * (rInner - len)).toFloat()
                        drawLine(
                            color = accent.copy(alpha = if (major) alphaRing * 1.15f else alphaRing * 0.55f),
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = if (major) 1.8f else 1f
                        )
                    }
                }
            }
        }

        // Top minimal corner telemetry (no borders/boxes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Top-left: live clock + battery % + charging + network
            Column {
                val chg = if (snapshot.charging) " CHG" else ""
                val netTag = when (snapshot.network) {
                    "WiFi" -> "WIFI"
                    "Cellular" -> "CELL"
                    "Offline" -> "OFF"
                    else -> "NET"
                }
                Text(
                    text = "${snapshot.clockText}  ${snapshot.batteryPct}%$chg  $netTag",
                    color = Color.White.copy(alpha = 0.72f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp
                )
                if (liveDiag.wsState != "IDLE") {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(liveDiag.wsState)
                            if (liveDiag.sampleRateHz > 0 && liveDiag.pcmChunksRx > 0) {
                                append("  ${liveDiag.sampleRateHz / 1000}kHz")
                            }
                            if (liveDiag.activeVoice.isNotBlank()) {
                                append("  ${liveDiag.activeVoice}")
                            }
                        },
                        color = accent.copy(alpha = 0.7f),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            // Top-right: Hero swap + Shield status + tiny Exit button
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable { onSwapHero() }
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = if (effectiveHero == HeroVisualStyle.FIREBALL) "ORB" else "HOLO",
                        color = accent.copy(alpha = 0.85f),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { onToggleBanking() }
                ) {
                    Icon(
                        imageVector = DeepXIcons.Shield,
                        contentDescription = if (pausedForBanking) "Banking Paused" else "Banking Shield",
                        tint = shieldTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable { onExit() }
                ) {
                    Icon(
                        imageVector = CinemaIcons.ExitHud,
                        contentDescription = "Exit Jarvis Mode",
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Centered 3D Hero Stage
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 52.dp)
        ) {
            val heroDp = (256f * orbScale.coerceIn(0.85f, 1.2f)).dp
            if (effectiveHero == HeroVisualStyle.FIREBALL) {
                Fireball3D(telemetry = visual, size = heroDp, onTap = onToggleLive)
            } else {
                HoloFigure3D(telemetry = visual, size = heroDp, onTap = onToggleLive)
            }
        }

        // Bottom-center status, live audio bar, caption, and minimal controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Live caption shown only while speaking
            AnimatedVisibility(
                visible = showCaption,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(420))
            ) {
                Text(
                    text = liveDiag.lastCaption,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp, start = 8.dp, end = 8.dp)
                )
            }

            // Single clean status line + active tool badge
            if (liveDiag.lastToolName.isNotBlank() && visual.mode == AgentVisualMode.ACTING) {
                Text(
                    text = "EXEC ${liveDiag.lastToolName.uppercase()}",
                    color = accent.copy(alpha = 0.85f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.1.sp,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Text(
                text = statusText,
                color = Color.White.copy(alpha = 0.9f),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp
            )

            Spacer(Modifier.height(10.dp))

            // Subtle live RMS audio bar
            Canvas(
                modifier = Modifier
                    .width(156.dp)
                    .height(22.dp)
            ) {
                val barCount = 21
                val gap = size.width / barCount
                val barW = gap * 0.42f
                val midY = size.height / 2f
                for (i in 0 until barCount) {
                    val dist = abs(i - barCount / 2f) / (barCount / 2f)
                    val envelope = (1f - dist * 0.82f).coerceAtLeast(0.18f)
                    val idleWave = if (liveActive) 0.14f + 0.08f * sin(wavePhase + i * 0.55f) else 0.09f
                    val amp = (idleWave + smoothLevel * 0.88f * envelope).coerceIn(0.08f, 1f)
                    val h = size.height * amp
                    drawRoundRect(
                        color = accent.copy(alpha = 0.35f + amp * 0.55f),
                        topLeft = Offset(i * gap + (gap - barW) / 2f, midY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Small Mic / Stop control row
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (liveActive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                        .clickable { onToggleLive() }
                ) {
                    Icon(
                        imageVector = DeepXIcons.Mic,
                        contentDescription = if (liveActive) "Voice active" else "Start Live voice",
                        tint = if (liveActive) accent else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (liveActive) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(DeepXColors.CoralStop.copy(alpha = 0.16f))
                            .clickable { onStopLive() }
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "STOP",
                            color = DeepXColors.CoralStop,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "SWIPE UP FOR COCKPIT",
                color = Color.White.copy(alpha = 0.28f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.4.sp
            )
        }
    }
}

object CinemaIcons {
    /** Minimal corner-frame reticle icon for entering Jarvis Cinema HUD. */
    val HudFrame: ImageVector by lazy {
        ImageVector.Builder(
            name = "HudFrame",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Top-left bracket
                moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                // Top-right bracket
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                // Bottom-left bracket
                moveTo(4f, 15f); lineTo(4f, 20f); lineTo(9f, 20f)
                // Bottom-right bracket
                moveTo(15f, 20f); lineTo(20f, 20f); lineTo(20f, 15f)
                // Center dot diamond
                moveTo(12f, 10f); lineTo(14f, 12f); lineTo(12f, 14f); lineTo(10f, 12f); close()
            }
        }.build()
    }

    /** Minimal collapse / exit icon returning to Cockpit/Chat. */
    val ExitHud: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExitHud",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f)
            }
        }.build()
    }
}
