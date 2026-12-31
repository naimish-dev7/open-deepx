package com.naimish.opendeepx.accessibility

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin non-touchable full-screen overlay cursor/reticle for hands-free control.
 * Shows an animated holographic cyan lock reticle + expanding ripple on tap/double-tap/long-press,
 * and a luminous vector trail with a moving pulse head on swipe/drag/scroll.
 */
object ActionCursorOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var activeView: CursorCanvasView? = null
    private var animator: ValueAnimator? = null

    fun showTap(context: Context, x: Float, y: Float, label: String = "TAP") {
        val appCtx = context.applicationContext
        if (!canShow(appCtx)) return
        showGestureInternal(appCtx, GestureSpec(isTrail = false, x1 = x, y1 = y, x2 = x, y2 = y, label = label, durationMs = 680L))
    }

    fun showTrail(context: Context, x1: Float, y1: Float, x2: Float, y2: Float, label: String = "SWIPE") {
        val appCtx = context.applicationContext
        if (!canShow(appCtx)) return
        showGestureInternal(appCtx, GestureSpec(isTrail = true, x1 = x1, y1 = y1, x2 = x2, y2 = y2, label = label, durationMs = 760L))
    }

    private fun canShow(context: Context): Boolean {
        val prefs = runCatching { OpenDeepXApp.instance.prefs }.getOrNull() ?: return false
        if (!prefs.showAgentCursor) return false
        if (AgentStateHub.pausedForBanking.value || AgentStateHub.autoPausedBankPkg.value != null) return false
        return Settings.canDrawOverlays(context)
    }

    private fun showGestureInternal(context: Context, spec: GestureSpec) {
        mainHandler.post {
            val manager = wm ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).also { wm = it }
            removeCurrentView(manager)

            val view = CursorCanvasView(context, spec)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )

            val added = runCatching {
                manager.addView(view, lp)
                true
            }.getOrDefault(false)
            if (!added) return@post

            activeView = view
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = spec.durationMs
                interpolator = DecelerateInterpolator(1.35f)
                addUpdateListener { a ->
                    view.progress = a.animatedValue as Float
                    view.invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeCurrentView(manager)
                    }
                    override fun onAnimationCancel(animation: Animator) {
                        removeCurrentView(manager)
                    }
                })
                start()
            }
        }
    }

    private fun removeCurrentView(manager: WindowManager) {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
        val v = activeView
        activeView = null
        if (v != null) {
            runCatching {
                if (v.isAttachedToWindow) manager.removeView(v)
            }
        }
    }

    private data class GestureSpec(
        val isTrail: Boolean,
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val label: String,
        val durationMs: Long
    )

    private class CursorCanvasView(
        context: Context,
        private val spec: GestureSpec
    ) : View(context) {

        var progress: Float = 0f
        private val density = context.resources.displayMetrics.density

        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#22D3EE")
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#22D3EE")
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#38BDF8")
        }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#22D3EE")
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#D9050B16")
        }
        private val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = Color.parseColor("#8022D3EE")
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F2FE")
            textSize = 10.5f * density
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = progress.coerceIn(0f, 1f)
            val fade = if (p < 0.72f) 1f else (1f - (p - 0.72f) / 0.28f).coerceIn(0f, 1f)

            if (!spec.isTrail) {
                drawTapReticle(canvas, spec.x1, spec.y1, p, fade, spec.label)
            } else {
                drawTrailVector(canvas, spec.x1, spec.y1, spec.x2, spec.y2, p, fade, spec.label)
            }
        }

        private fun drawTapReticle(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            p: Float,
            fade: Float,
            label: String
        ) {
            // Soft outer halo
            haloPaint.alpha = (65 * fade).toInt()
            canvas.drawCircle(cx, cy, (22f + p * 18f) * density, haloPaint)

            // Expanding ripple ring
            ringPaint.strokeWidth = (2.4f - p * 1.4f).coerceAtLeast(0.8f) * density
            ringPaint.alpha = (220 * (1f - p)).toInt()
            canvas.drawCircle(cx, cy, (10f + p * 44f) * density, ringPaint)

            // Precision corner brackets rotating gently to lock
            val bracketR = (28f - p * 10f).coerceAtLeast(16f) * density
            val rotDeg = (1f - p) * 28f
            ringPaint.strokeWidth = 2.0f * density
            ringPaint.alpha = (235 * fade).toInt()
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(rotDeg)
            val seg = 7f * density
            for (sx in listOf(-1f, 1f)) {
                for (sy in listOf(-1f, 1f)) {
                    val bx = sx * bracketR
                    val by = sy * bracketR
                    canvas.drawLine(bx, by, bx - sx * seg, by, ringPaint)
                    canvas.drawLine(bx, by, bx, by - sy * seg, ringPaint)
                }
            }
            canvas.restore()

            // Crisp glowing center dot
            corePaint.alpha = (255 * fade).toInt()
            canvas.drawCircle(cx, cy, 4.5f * density, corePaint)

            // Tiny monospace action badge above target
            drawBadge(canvas, cx, cy - 36f * density, label, fade)
        }

        private fun drawTrailVector(
            canvas: Canvas,
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            p: Float,
            fade: Float,
            label: String
        ) {
            val headT = (p * 1.35f).coerceIn(0f, 1f)
            val tailT = ((p - 0.25f) * 1.15f).coerceIn(0f, headT)
            val hx = x1 + (x2 - x1) * headT
            val hy = y1 + (y2 - y1) * headT
            val tx = x1 + (x2 - x1) * tailT
            val ty = y1 + (y2 - y1) * tailT

            // Faint full trajectory guide
            trailPaint.strokeWidth = 2f * density
            trailPaint.alpha = (60 * fade).toInt()
            canvas.drawLine(x1, y1, x2, y2, trailPaint)

            // Active luminous tail -> head
            trailPaint.strokeWidth = 4.2f * density
            trailPaint.alpha = (230 * fade).toInt()
            canvas.drawLine(tx, ty, hx, hy, trailPaint)

            // Start anchor dot
            corePaint.alpha = (140 * fade).toInt()
            canvas.drawCircle(x1, y1, 4f * density, corePaint)

            // Moving cursor head halo + core
            haloPaint.alpha = (95 * fade).toInt()
            canvas.drawCircle(hx, hy, 18f * density, haloPaint)
            corePaint.alpha = (255 * fade).toInt()
            canvas.drawCircle(hx, hy, 6f * density, corePaint)

            // Arrowhead oriented along stroke
            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val len = 11f * density
            ringPaint.strokeWidth = 2.2f * density
            ringPaint.alpha = (240 * fade).toInt()
            val a1 = angle + Math.PI * 0.80
            val a2 = angle - Math.PI * 0.80
            canvas.drawLine(hx, hy, hx + (cos(a1) * len).toFloat(), hy + (sin(a1) * len).toFloat(), ringPaint)
            canvas.drawLine(hx, hy, hx + (cos(a2) * len).toFloat(), hy + (sin(a2) * len).toFloat(), ringPaint)

            drawBadge(canvas, hx, hy - 26f * density, label, fade)
        }

        private fun drawBadge(canvas: Canvas, cx: Float, cy: Float, label: String, fade: Float) {
            if (label.isBlank()) return
            val clean = label.uppercase().take(18)
            val tw = textPaint.measureText(clean)
            val padH = 7f * density
            val padV = 3.5f * density
            val rectW = tw + padH * 2f
            val rectH = 16f * density
            val safeCx = cx.coerceIn(rectW / 2f + 12f, (width - rectW / 2f - 12f).coerceAtLeast(rectW / 2f + 12f))
            val safeCy = cy.coerceIn(rectH + 24f, (height - rectH - 24f).coerceAtLeast(rectH + 24f))
            val left = safeCx - rectW / 2f
            val top = safeCy - rectH / 2f
            val r = 6f * density

            pillPaint.alpha = (210 * fade).toInt()
            pillStroke.alpha = (150 * fade).toInt()
            textPaint.alpha = (245 * fade).toInt()
            canvas.drawRoundRect(left, top, left + rectW, top + rectH, r, r, pillPaint)
            canvas.drawRoundRect(left, top, left + rectW, top + rectH, r, r, pillStroke)
            canvas.drawText(clean, left + padH, top + rectH - padV - 1f * density, textPaint)
        }
    }
}
