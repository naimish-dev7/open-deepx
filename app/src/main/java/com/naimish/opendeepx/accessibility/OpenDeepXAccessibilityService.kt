package com.naimish.opendeepx.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.security.SafetyGuard

class OpenDeepXAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotEmpty() && pkg != packageName) {
                AgentStateHub.setForegroundPkg(pkg)
                if (SafetyGuard.isBankingPackage(pkg)) {
                    AgentStateHub.setAutoPausedBankPkg(pkg)
                } else {
                    AgentStateHub.setAutoPausedBankPkg(null)
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun captureCompactSnapshot(): ScreenSnapshot {
        val root = rootInActiveWindow
        return ScreenReader.capture(root, AgentStateHub.lastForegroundPkg.value)
    }

    fun dispatchTap(x: Float, y: Float): Boolean {
        val dm = resources.displayMetrics
        val cx = x.coerceIn(1f, dm.widthPixels - 1f)
        val cy = y.coerceIn(1f, dm.heightPixels - 1f)
        return dispatchGesture(ActionDispatcher.buildTapGesture(cx, cy), null, null)
    }

    fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
        return dispatchGesture(ActionDispatcher.buildSwipeGesture(x1, y1, x2, y2, ms), null, null)
    }

    fun dispatchScroll(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val ms = runCatching { OpenDeepXApp.instance.prefs.scrollDurationMs }.getOrDefault(260L)
        return when (direction) {
            "up" -> dispatchSwipe(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.74f, ms)
            "left" -> dispatchSwipe(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f, (ms * 0.9f).toLong().coerceAtLeast(120L))
            "right" -> dispatchSwipe(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f, (ms * 0.9f).toLong().coerceAtLeast(120L))
            else -> dispatchSwipe(w * 0.5f, h * 0.74f, w * 0.5f, h * 0.26f, ms)
        }
    }

    fun typeIntoFocusedInput(text: String): Boolean {
        val node = ActionDispatcher.findEditableNode(rootInActiveWindow) ?: return false
        return ActionDispatcher.setNodeText(node, text)
    }

    companion object {
        @Volatile
        var instance: OpenDeepXAccessibilityService? = null
            private set
    }
}
