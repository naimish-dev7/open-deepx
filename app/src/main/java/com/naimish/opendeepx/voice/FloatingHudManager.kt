package com.naimish.opendeepx.voice

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.MainActivity
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draggable obsidian glass floating mini-orb HUD pill shown over other apps.
 * Displays a pulsing reactor dot, live 7-bar audio-reactive waveform, status label,
 * quick tap-to-open cockpit, and crisp Coral (#FB7185) STOP button.
 */
class FloatingHudManager(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var dotHalo: View? = null
    private var dotCore: View? = null
    private var waveView: MiniWaveView? = null
    private var statusText: TextView? = null
    private var pulseAnim: ObjectAnimator? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private var waveRunning = false

    private val waveTicker = object : Runnable {
        override fun run() {
            if (!waveRunning || !attached) return
            val t = AgentVisualHub.state.value
            val amp = maxOf(t.micLevel, t.speechLevel).coerceIn(0f, 1f)
            waveView?.updateAmplitude(amp)
            mainHandler.postDelayed(this, 60L)
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    fun show(onStop: () -> Unit) {
        mainHandler.post {
            if (attached || !Settings.canDrawOverlays(context)) return@post

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(7), dp(7))
                elevation = dp(10).toFloat()
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(28).toFloat()
                    setColor(Color.parseColor("#EC0A1220"))
                    setStroke(dp(1), Color.parseColor("#3322D3EE"))
                }
            }

            // Mini glowing reactor orb badge
            val orbFrame = android.widget.FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    marginEnd = dp(7)
                }
            }
            val halo = View(context).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#4422D3EE"))
                }
            }
            val core = View(context).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#22D3EE"))
                }
            }
            orbFrame.addView(halo)
            orbFrame.addView(core)

            val miniWave = MiniWaveView(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(16)).apply {
                    marginEnd = dp(8)
                }
            }

            val label = TextView(context).apply {
                text = "Listening..."
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, 0, dp(10), 0)
            }

            val stopBtn = TextView(context).apply {
                text = "STOP"
                setTextColor(Color.parseColor("#050811"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(Color.parseColor("#FB7185"))
                }
                setOnClickListener {
                    AgentStateHub.setStopKillSwitch(true)
                    onStop()
                }
            }

            container.addView(orbFrame)
            container.addView(miniWave)
            container.addView(label)
            container.addView(stopBtn)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(76)
            }

            var startX = 0
            var startY = 0
            var rawX = 0f
            var rawY = 0f
            var moved = false
            container.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        rawX = ev.rawX
                        rawY = ev.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (ev.rawX - rawX).roundToInt()
                        val dy = (ev.rawY - rawY).roundToInt()
                        if (abs(dx) > 6 || abs(dy) > 6) moved = true
                        lp.x = startX + dx
                        lp.y = startY + dy
                        runCatching { if (v.isAttachedToWindow) wm.updateViewLayout(v, lp) }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            runCatching {
                                val open = Intent(context, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                context.startActivity(open)
                            }
                        }
                        true
                    }
                    else -> false
                }
            }

            val anim = ObjectAnimator.ofFloat(halo, View.ALPHA, 0.3f, 1.0f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }

            runCatching {
                wm.addView(container, lp)
                rootView = container
                dotHalo = halo
                dotCore = core
                waveView = miniWave
                statusText = label
                pulseAnim = anim
                params = lp
                attached = true
                waveRunning = true
                mainHandler.post(waveTicker)
            }
        }
    }

    fun update(state: VoiceHudState, note: String) {
        mainHandler.post {
            val coreHex = when (state) {
                VoiceHudState.LISTENING -> "#22D3EE"
                VoiceHudState.THINKING -> "#3B82F6"
                VoiceHudState.SPEAKING -> "#10B981"
                VoiceHudState.PAUSED -> "#F59E0B"
                VoiceHudState.ERROR -> "#FB7185"
                VoiceHudState.IDLE -> "#94A3B8"
            }
            val haloHex = coreHex.replace("#", "#44")
            (dotCore?.background as? GradientDrawable)?.setColor(Color.parseColor(coreHex))
            (dotHalo?.background as? GradientDrawable)?.setColor(Color.parseColor(haloHex))
            waveView?.setColorHex(coreHex)
            statusText?.text = note.take(26)
        }
    }

    fun hide() {
        mainHandler.post {
            waveRunning = false
            mainHandler.removeCallbacks(waveTicker)
            pulseAnim?.cancel()
            pulseAnim = null
            val v = rootView
            if (v != null) {
                runCatching { if (v.isAttachedToWindow) wm.removeView(v) }
            }
            rootView = null
            dotHalo = null
            dotCore = null
            waveView = null
            statusText = null
            params = null
            attached = false
        }
    }

    private class MiniWaveView(context: Context) : View(context) {
        private var phase = 0f
        private var amp = 0.08f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            strokeCap = Paint.Cap.ROUND
        }

        fun setColorHex(hex: String) {
            paint.color = Color.parseColor(hex)
            invalidate()
        }

        fun updateAmplitude(newAmp: Float) {
            amp = amp * 0.45f + newAmp * 0.55f
            phase += 0.55f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val bars = 5
            val w = width.toFloat()
            val h = height.toFloat()
            val step = w / bars
            paint.strokeWidth = (step * 0.42f).coerceAtLeast(2f)
            for (i in 0 until bars) {
                val x = i * step + step / 2f
                val env = 1f - abs(i - 2f) * 0.25f
                val wave = (0.20f + 0.14f * sin(phase + i * 0.9f).toFloat() + amp * 0.78f * env).coerceIn(0.16f, 1f)
                val half = h * wave * 0.46f
                canvas.drawLine(x, h / 2f - half, x, h / 2f + half, paint)
            }
        }
    }
}
