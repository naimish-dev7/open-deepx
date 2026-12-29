package com.naimish.opendeepx.voice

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
 * Draggable dark-cockpit floating HUD pill displaying Listening / Thinking / Speaking /
 * Bank-Paused state plus an instant persistent STOP kill-switch button.
 */
class FloatingHudManager(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var dotView: View? = null
    private var statusText: TextView? = null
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
                setPadding(dp(12), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#E60B1220"))
                    setStroke(dp(1), Color.parseColor("#6638BDF8"))
                }
            }

            val dot = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                    marginEnd = dp(8)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#38BDF8"))
                }
            }

            val label = TextView(context).apply {
                text = "Deepx · Listening"
                setTextColor(Color.parseColor("#E6F4FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, 0, dp(10), 0)
            }

            val stopBtn = TextView(context).apply {
                text = "STOP"
                setTextColor(Color.parseColor("#FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#DC2626"))
                }
                setOnClickListener {
                    AgentStateHub.setStopKillSwitch(true)
                    onStop()
                }
            }

            container.addView(dot)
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

            runCatching {
                wm.addView(container, lp)
                rootView = container
                dotView = dot
                statusText = label
                params = lp
                attached = true
            }
        }
    }

    fun update(state: VoiceHudState, note: String) {
        mainHandler.post {
            val dotColor = when (state) {
                VoiceHudState.LISTENING -> "#22D3EE"
                VoiceHudState.THINKING -> "#FBBF24"
                VoiceHudState.SPEAKING -> "#34D399"
                VoiceHudState.PAUSED -> "#F59E0B"
                VoiceHudState.ERROR -> "#F87171"
                VoiceHudState.IDLE -> "#94A3B8"
            }
            (dotView?.background as? GradientDrawable)?.setColor(Color.parseColor(dotColor))
            statusText?.text = note.take(26)
        }
    }

    fun hide() {
        mainHandler.post {
            val v = rootView
            if (v != null) {
                runCatching { if (v.isAttachedToWindow) wm.removeView(v) }
            }
            rootView = null
            dotView = null
            statusText = null
            params = null
            attached = false
        }
    }
}
