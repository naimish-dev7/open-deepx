package com.naimish.opendeepx.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Authentic iOS 26-inspired Liquid Glass surface modifier (pure Compose, 60fps on Snapdragon 680).
 * Combines translucent obsidian tint, top-lit specular gloss sheen, subtle bottom cyan refraction,
 * and crisp gradient hairline rim — zero heavy RenderEffect/blur stutter.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(22.dp),
    intensity: Float = 0.78f,
    active: Boolean = false,
    elevation: Dp = 8.dp
): Modifier {
    val k = intensity.coerceIn(0.3f, 1.0f)
    val topFill = Color(0xFF16243D).copy(alpha = (0.38f + 0.30f * k))
    val midFill = Color(0xFF0E182A).copy(alpha = (0.50f + 0.30f * k))
    val botFill = Color(0xFF0A1120).copy(alpha = (0.62f + 0.28f * k))

    val topRim = Color.White.copy(alpha = if (active) 0.44f else (0.14f + 0.14f * k))
    val midRim = if (active) {
        DeepXColors.PrimaryCyan.copy(alpha = 0.35f)
    } else {
        Color.White.copy(alpha = 0.05f + 0.04f * k)
    }
    val botRim = if (active) {
        DeepXColors.ElectricBlue.copy(alpha = 0.42f)
    } else {
        DeepXColors.PrimaryCyan.copy(alpha = 0.07f + 0.08f * k)
    }

    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.55f),
            spotColor = if (active) DeepXColors.PrimaryCyan.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f)
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(topFill, midFill, botFill)))
        .border(
            width = if (active) 1.dp else 0.75.dp,
            brush = Brush.verticalGradient(listOf(topRim, midRim, botRim)),
            shape = shape
        )
}

/**
 * Interactive iOS-grade Liquid Glass Slider with specular capsule thumb that expands,
 * refracts, and gives subtle haptic ticks while dragged or tapped.
 */
@Composable
fun LiquidGlassSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    accent: Color = DeepXColors.PrimaryCyan,
    glassIntensity: Float = 0.78f,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val thumbScaleX by animateFloatAsState(
        targetValue = if (dragging) 1.24f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
        label = "sliderThumbX"
    )
    val thumbScaleY by animateFloatAsState(
        targetValue = if (dragging) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
        label = "sliderThumbY"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (dragging) 0.42f else 0.14f,
        animationSpec = tween(180),
        label = "sliderHalo"
    )

    fun emitFromFraction(f: Float) {
        val clamped = f.coerceIn(0f, 1f)
        val bucket = (clamped * 10f).roundToInt()
        if (bucket != lastHapticBucket && (bucket == 0 || bucket == 5 || bucket == 10)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastHapticBucket = bucket
        onValueChange(valueRange.start + clamped * span)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = DeepXColors.Ink
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(0.75.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        BoxWithConstraints(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        dragging = false
                        emitFromFraction(offset.x / size.width.toFloat().coerceAtLeast(1f))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            emitFromFraction(offset.x / size.width.toFloat().coerceAtLeast(1f))
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            emitFromFraction(change.position.x / size.width.toFloat().coerceAtLeast(1f))
                        }
                    )
                }
        ) {
            val trackW = maxWidth
            val thumbW = 36.dp
            val travelPx = with(density) { (trackW - thumbW).toPx().coerceAtLeast(0f) }
            val thumbOffsetX = (travelPx * fraction).roundToInt()

            // Frosted recessed glass track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A1221).copy(alpha = 0.78f))
                    .border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.08f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        ),
                        shape = CircleShape
                    )
            ) {
                // Active glowing liquid fill
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accent.copy(alpha = 0.85f),
                                    DeepXColors.ElectricBlue.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
            }

            // Soft refraction halo behind thumb
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetX, 0) }
                    .size(width = thumbW, height = 28.dp)
                    .graphicsLayer {
                        scaleX = thumbScaleX * 1.15f
                        scaleY = thumbScaleY * 1.25f
                        alpha = haloAlpha
                    }
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accent, Color.Transparent)
                        )
                    )
            )

            // Tactile specular Liquid Glass thumb pill (iOS 26 style)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetX, 0) }
                    .size(width = thumbW, height = 24.dp)
                    .graphicsLayer {
                        scaleX = thumbScaleX
                        scaleY = thumbScaleY
                    }
                    .shadow(
                        elevation = if (dragging) 10.dp else 5.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black,
                        spotColor = accent.copy(alpha = 0.45f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dragging) 0.56f else (0.32f + 0.16f * glassIntensity)),
                                accent.copy(alpha = if (dragging) 0.30f else 0.18f),
                                Color(0xFF0E1B30).copy(alpha = if (dragging) 0.42f else 0.68f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.82f),
                                Color.White.copy(alpha = 0.22f),
                                accent.copy(alpha = 0.55f)
                            )
                        ),
                        shape = CircleShape
                    )
            ) {
                // Inner top gloss reflection bar
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 3.dp)
                        .size(width = 16.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.68f))
                )
            }
        }
    }
}

data class LiquidNavItem(val label: String, val icon: ImageVector)

/**
 * Floating iOS 26 Liquid Glass Bottom Tab Slider.
 * Users can either TAP any tab OR smoothly DRAG the glowing Liquid Glass lens
 * right across Chat / History / Saved / Settings with spring physics & haptics!
 */
@Composable
fun LiquidGlassTabSlider(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    glassIntensity: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat() / (items.size - 1).coerceAtLeast(1)) }
    var lastDragTab by remember { mutableIntStateOf(selectedIndex) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 4.dp, bottom = 10.dp)
            .liquidGlass(
                shape = RoundedCornerShape(30.dp),
                intensity = glassIntensity,
                active = isDragging,
                elevation = 14.dp
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(5.dp)
                .pointerInput(items.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val f = (offset.x / w).coerceIn(0f, 1f)
                            dragFraction = f
                            val idx = (f * (items.size - 1)).roundToInt().coerceIn(0, items.lastIndex)
                            lastDragTab = idx
                        },
                        onDragEnd = {
                            isDragging = false
                            val idx = (dragFraction * (items.size - 1)).roundToInt().coerceIn(0, items.lastIndex)
                            onSelect(idx)
                        },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val f = (change.position.x / w).coerceIn(0f, 1f)
                            dragFraction = f
                            val idx = (f * (items.size - 1)).roundToInt().coerceIn(0, items.lastIndex)
                            if (idx != lastDragTab) {
                                lastDragTab = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        }
                    )
                }
        ) {
            val tabW = maxWidth / items.size
            val maxTravelDp = tabW * (items.size - 1)
            val targetDp = if (isDragging) maxTravelDp * dragFraction else tabW * selectedIndex
            val lensOffset by animateDpAsState(
                targetValue = targetDp,
                animationSpec = if (isDragging) {
                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessHigh)
                } else {
                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
                },
                label = "lensOffset"
            )
            val lensScaleX by animateFloatAsState(
                targetValue = if (isDragging) 1.07f else 1f,
                animationSpec = spring(dampingRatio = 0.55f),
                label = "lensStretchX"
            )
            val lensScaleY by animateFloatAsState(
                targetValue = if (isDragging) 0.94f else 1f,
                animationSpec = spring(dampingRatio = 0.55f),
                label = "lensStretchY"
            )

            // Sliding Liquid Glass bubble lens
            Box(
                modifier = Modifier
                    .offset(x = lensOffset)
                    .width(tabW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = lensScaleX
                        scaleY = lensScaleY
                    }
                    .shadow(
                        elevation = if (isDragging) 10.dp else 4.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = Color.Black,
                        spotColor = DeepXColors.PrimaryCyan.copy(alpha = 0.35f)
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isDragging) 0.24f else 0.16f),
                                DeepXColors.PrimaryCyan.copy(alpha = if (isDragging) 0.20f else 0.13f),
                                DeepXColors.ElectricBlue.copy(alpha = 0.15f)
                            )
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isDragging) 0.58f else 0.36f),
                                DeepXColors.PrimaryCyan.copy(alpha = 0.25f),
                                DeepXColors.ElectricBlue.copy(alpha = 0.30f)
                            )
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                // Specular top gloss sheen inside lens
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.42f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { idx, item ->
                    val active = idx == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (active) Color(0xFFF8FAFC) else DeepXColors.InkSoft,
                        animationSpec = tween(180),
                        label = "tabTint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (active) 1.12f else 0.95f,
                        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
                        label = "tabIconScale"
                    )
                    val src = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(interactionSource = src, indication = null) {
                                if (idx != selectedIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                            }
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (active) DeepXColors.PrimaryCyan else tint,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = tint,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
