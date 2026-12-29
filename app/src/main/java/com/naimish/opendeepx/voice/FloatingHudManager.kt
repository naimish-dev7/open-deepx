package com.naimish.opendeepx.voice

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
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
import kotlin.math.roundToInt

/**
 * Draggable obsidian glass floating mini-orb HUD pill shown over other apps.
 * Displays a pulsing glowing reactor dot, Listening/Thinking/Speaking shimmer,
 * and a crisp Coral (#FB7185) STOP button.
 */
class FloatingHudManager(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var dotHalo: View? = null
    private var dotCore: View? = null
    private var statusText: TextView? = null
    private var pulseAnim: ObjectAnimator? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false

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
                    setColor(Color.parseColor("#EC0C1424"))
                    setStroke(dp(1), Color.parseColor("#29FFFFFF"))
                }
            }

            // Mini glowing reactor orb badge
            val orbFrame = android.widget.FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    marginEnd = dp(8)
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

            val label = TextView(context).apply {
                text = "Listening..."
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, 0, dp(10), 0)
            }

            val stopBtn = TextView(context).apply {
                text = "STOP"
                setTextColor(Color.parseColor("#050811"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(11), dp(5), dp(11), dp(5))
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
            container.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        rawX = ev.rawX
                        rawY = ev.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = startX + (ev.rawX - rawX).roundToInt()
                        lp.y = startY + (ev.rawY - rawY).roundToInt()
                        runCatching { if (v.isAttachedToWindow) wm.updateViewLayout(v, lp) }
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
                statusText = label
                pulseAnim = anim
                params = lp
                attached = true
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
            statusText?.text = note.take(26)
        }
    }

    fun hide() {
        mainHandler.post {
            pulseAnim?.cancel()
            pulseAnim = null
            val v = rootView
            if (v != null) {
                runCatching { if (v.isAttachedToWindow) wm.removeView(v) }
            }
            rootView = null
            dotHalo = null
            dotCore = null
            statusText = null
            params = null
            attached = false
        }
    }
}
