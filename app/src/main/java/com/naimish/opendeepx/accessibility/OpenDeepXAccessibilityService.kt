package com.naimish.opendeepx.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.security.SafetyGuard
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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
                val autoPause = runCatching { OpenDeepXApp.instance.prefs.bankAutoPauseEnabled }.getOrDefault(true)
                if (autoPause && SafetyGuard.isBankingPackage(pkg)) {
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

    fun displaySize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
    }

    fun captureCompactSnapshot(): ScreenSnapshot {
        return ScreenReader.capture(rootInActiveWindow, AgentStateHub.lastForegroundPkg.value)
    }

    fun dispatchTap(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        val (w, h) = displaySize()
        val cx = x.coerceIn(1f, w - 1f)
        val cy = y.coerceIn(1f, h - 1f)
        return dispatchGesture(ActionDispatcher.buildTapGesture(cx, cy, durationMs), null, null)
    }

    fun dispatchDoubleTap(x: Float, y: Float): Boolean {
        val first = dispatchTap(x, y, 45L)
        Thread.sleep(95L)
        val second = dispatchTap(x, y, 45L)
        return first && second
    }

    fun dispatchLongPress(x: Float, y: Float, ms: Long = 650L): Boolean {
        return dispatchTap(x, y, ms.coerceIn(350L, 2500L))
    }

    fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
        return dispatchGesture(ActionDispatcher.buildSwipeGesture(x1, y1, x2, y2, ms), null, null)
    }

    fun dispatchDrag(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long = 650L): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, ms.coerceIn(250L, 3000L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun dispatchScroll(direction: String, amount: Float = 1.0f): Boolean {
        val (wInt, hInt) = displaySize()
        val w = wInt.toFloat()
        val h = hInt.toFloat()
        val k = amount.coerceIn(0.3f, 1.5f)
        val dy = (h * 0.24f * k).coerceAtMost(h * 0.36f)
        val dx = (w * 0.28f * k).coerceAtMost(w * 0.40f)
        val ms = runCatching { OpenDeepXApp.instance.prefs.scrollDurationMs }.getOrDefault(260L)
        return when (direction) {
            "up" -> dispatchSwipe(w * 0.5f, h * 0.5f - dy, w * 0.5f, h * 0.5f + dy, ms)
            "left" -> dispatchSwipe(w * 0.5f + dx, h * 0.5f, w * 0.5f - dx, h * 0.5f, (ms * 0.9f).toLong().coerceAtLeast(120L))
            "right" -> dispatchSwipe(w * 0.5f - dx, h * 0.5f, w * 0.5f + dx, h * 0.5f, (ms * 0.9f).toLong().coerceAtLeast(120L))
            else -> dispatchSwipe(w * 0.5f, h * 0.5f + dy, w * 0.5f, h * 0.5f - dy, ms)
        }
    }

    fun typeIntoFocusedInput(text: String, submit: Boolean = false): Boolean {
        val node = ActionDispatcher.findEditableNode(rootInActiveWindow) ?: return false
        val wrote = ActionDispatcher.setNodeTextWithFallback(this, node, text)
        if (wrote && submit) {
            ActionDispatcher.submitImeEnter(node)
        }
        return wrote
    }

    /** Optional Android 11+ (API 30) throttled screenshot snapshot in Deep Mode only. */
    fun takeScreenshotBase64(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val prefs = runCatching { OpenDeepXApp.instance.prefs }.getOrNull()
        if (prefs?.tokenSaverMode == true) return null
        val latch = CountDownLatch(1)
        var encoded: String? = null
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        runCatching {
                            val bmp = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            if (bmp != null) {
                                val soft = bmp.copy(Bitmap.Config.ARGB_8888, false)
                                val scaled = Bitmap.createScaledBitmap(
                                    soft,
                                    (soft.width * 0.35f).toInt().coerceAtLeast(180),
                                    (soft.height * 0.35f).toInt().coerceAtLeast(320),
                                    true
                                )
                                val baos = ByteArrayOutputStream()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 55, baos)
                                encoded = Base64.getEncoder().encodeToString(baos.toByteArray())
                            }
                            screenshot.hardwareBuffer.close()
                        }
                        latch.countDown()
                    }
                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                }
            )
            latch.await(2500L, TimeUnit.MILLISECONDS)
        }
        return encoded
    }

    companion object {
        @Volatile
        var instance: OpenDeepXAccessibilityService? = null
            private set
    }
}
