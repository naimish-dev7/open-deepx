package com.naimish.opendeepx.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.ConfirmationRequest
import com.naimish.opendeepx.security.SafetyGuard
import com.naimish.opendeepx.ui.audio.JarvisSfx
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import org.json.JSONArray
import org.json.JSONObject

data class DispatchResult(
    val ok: Boolean,
    val message: String,
    val changed: Boolean = false,
    val blocked: Boolean = false,
    val needsConfirmation: Boolean = false
)

/**
 * Super Screen Control dispatcher adapted from MIT joungminsung/OpenPhoneUse patterns:
 * - Full action set (tap, tap_node, double_tap, long_press, swipe, drag, scroll,
 *   type_text w/ clipboard paste fallback & optional submit, nav, open_app w/ label lookup,
 *   wait, batch, screenshot_snapshot, hand_to_user)
 * - Post-action screen-hash change verification & single stale-bound retry
 * - Updates AgentVisualHub targetNormX/targetNormY + mode=ACTING before every gesture
 * - Strict SafetyGuard banking/password/STOP gates & confirmation modal
 */
object ActionDispatcher {

    fun checkGate(): SafetyGuard.BlockReason? {
        val svc = OpenDeepXAccessibilityService.instance
        val snap = svc?.captureCompactSnapshot()
        val pkg = snap?.packageName ?: AgentStateHub.lastForegroundPkg.value
        val hasPwd = snap?.hasPasswordField ?: false
        return SafetyGuard.checkExecutionAllowed(pkg, hasPwd)
    }

    fun executeAction(
        context: Context,
        action: String,
        params: JSONObject,
        bypassConfirm: Boolean = false
    ): DispatchResult {
        val normalized = action.trim().lowercase()
        val svc = OpenDeepXAccessibilityService.instance

        if (normalized == "hand_to_user") {
            val reason = params.optString("reason", "Sensitive step requires your touch.")
            AgentStateHub.setPausedForBanking(true)
            AgentVisualHub.setMode(AgentVisualMode.PAUSED_BANKING, "hand_to_user")
            return DispatchResult(ok = true, message = "Handed to user: $reason")
        }

        if (normalized == "wait") {
            val ms = params.optLong("ms", 400L).coerceIn(50L, 5000L)
            Thread.sleep(ms)
            return DispatchResult(ok = true, message = "Waited ${ms}ms")
        }

        val block = checkGate()
        if (block != null) {
            AgentVisualHub.setMode(
                if (block == SafetyGuard.BlockReason.BANKING_APP || block == SafetyGuard.BlockReason.PAUSED_FOR_BANKING) {
                    AgentVisualMode.PAUSED_BANKING
                } else {
                    AgentVisualMode.ERROR
                },
                normalized
            )
            return DispatchResult(ok = false, message = block.message, blocked = true)
        }

        val detail = params.optString("text", params.optString("label", params.optString("package_name", "")))
        if (!bypassConfirm && SafetyGuard.requiresConfirmation(normalized, detail)) {
            AgentStateHub.requestConfirm(
                ConfirmationRequest(
                    actionName = normalized,
                    summary = "Allow \"$normalized\" ${if (detail.isNotBlank()) "($detail)" else ""}?",
                    onApprove = {
                        AgentStateHub.clearConfirm()
                        Thread {
                            executeAction(context.applicationContext, normalized, params, bypassConfirm = true)
                        }.start()
                    },
                    onDeny = {
                        AgentStateHub.clearConfirm()
                    }
                )
            )
            return DispatchResult(
                ok = false,
                message = "confirmation_required: user approval dialog shown on screen.",
                needsConfirmation = true
            )
        }

        val beforeHash = svc?.captureCompactSnapshot()?.stateHash ?: 0
        val res = runActionInternal(context, svc, normalized, params)
        if (!res.ok) return res

        // Post-action verification: settle briefly, re-read hash to confirm screen changed
        val visualMutator = normalized in setOf(
            "tap", "screen_tap", "tap_node", "double_tap", "screen_double_tap",
            "long_press", "screen_long_press", "swipe", "screen_swipe",
            "drag", "screen_drag", "scroll", "screen_scroll", "back", "home", "recents", "nav", "nav_action"
        )
        var changed = false
        if (visualMutator && svc != null) {
            Thread.sleep(240L)
            val afterHash = svc.captureCompactSnapshot().stateHash
            changed = afterHash != beforeHash
            if (!changed && normalized in setOf("tap", "screen_tap", "tap_node")) {
                // Single retry for stale UI bounds
                val retry = runActionInternal(context, svc, normalized, params)
                Thread.sleep(220L)
                changed = svc.captureCompactSnapshot().stateHash != beforeHash
                if (retry.ok) {
                    AgentVisualHub.setMode(AgentVisualMode.IDLE)
                    return DispatchResult(true, "${retry.message} (changed=$changed, retried=true)", changed = changed)
                }
            }
            AgentVisualHub.setMode(AgentVisualMode.IDLE)
        }
        return res.copy(
            message = if (visualMutator) "${res.message} (changed=$changed)" else res.message,
            changed = changed
        )
    }

    private fun runActionInternal(
        context: Context,
        svc: OpenDeepXAccessibilityService?,
        normalized: String,
        params: JSONObject
    ): DispatchResult {
        val (dw, dh) = svc?.displaySize() ?: (1080 to 2408)
        fun updateTarget(x: Float, y: Float) {
            val nx = ((x / dw.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
            val ny = ((y / dh.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
            AgentVisualHub.setTarget(nx, ny, normalized)
            JarvisSfx.play(JarvisSfx.Effect.ACTION_LOCK)
        }

        return when (normalized) {
            "tap", "screen_tap" -> {
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) return DispatchResult(false, "Invalid x/y coordinates.")
                updateTarget(x, y)
                ActionCursorOverlay.showTap(context, x, y, "TAP")
                val ok = svc?.dispatchTap(x, y) ?: false
                DispatchResult(ok, if (ok) "Tapped (${x.toInt()}, ${y.toInt()})" else "Accessibility service not active.")
            }

            "tap_node" -> {
                val id = params.optInt("id", -1)
                val node = ScreenReader.lastIndexed[id]
                    ?: return DispatchResult(false, "Node id $id not found. Call screen_read first.")
                updateTarget(node.centerX.toFloat(), node.centerY.toFloat())
                ActionCursorOverlay.showTap(context, node.centerX.toFloat(), node.centerY.toFloat(), "NODE #$id")
                val ok = svc?.dispatchTap(node.centerX.toFloat(), node.centerY.toFloat()) ?: false
                DispatchResult(ok, if (ok) "Tapped node [$id] \"${node.label}\" (${node.centerX},${node.centerY})" else "Accessibility service not active.")
            }

            "double_tap", "screen_double_tap" -> {
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) return DispatchResult(false, "Invalid x/y coordinates.")
                updateTarget(x, y)
                ActionCursorOverlay.showTap(context, x, y, "2X TAP")
                val ok = svc?.dispatchDoubleTap(x, y) ?: false
                DispatchResult(ok, if (ok) "Double-tapped (${x.toInt()}, ${y.toInt()})" else "Accessibility service not active.")
            }

            "long_press", "screen_long_press" -> {
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                val ms = params.optLong("ms", 650L)
                if (x < 0f || y < 0f) return DispatchResult(false, "Invalid x/y coordinates.")
                updateTarget(x, y)
                ActionCursorOverlay.showTap(context, x, y, "HOLD ${ms}MS")
                val ok = svc?.dispatchLongPress(x, y, ms) ?: false
                DispatchResult(ok, if (ok) "Long-pressed (${x.toInt()}, ${y.toInt()}) ${ms}ms" else "Accessibility service not active.")
            }

            "swipe", "screen_swipe" -> {
                val x1 = params.optDouble("x1", 0.0).toFloat()
                val y1 = params.optDouble("y1", 0.0).toFloat()
                val x2 = params.optDouble("x2", 0.0).toFloat()
                val y2 = params.optDouble("y2", 0.0).toFloat()
                val ms = params.optLong("ms", 260L).coerceIn(60L, 2000L)
                updateTarget(x2, y2)
                ActionCursorOverlay.showTrail(context, x1, y1, x2, y2, "SWIPE")
                val ok = svc?.dispatchSwipe(x1, y1, x2, y2, ms) ?: false
                DispatchResult(ok, if (ok) "Swiped (${x1.toInt()},${y1.toInt()})->(${x2.toInt()},${y2.toInt()}) ${ms}ms" else "Accessibility service not active.")
            }

            "drag", "screen_drag" -> {
                val x1 = params.optDouble("x1", 0.0).toFloat()
                val y1 = params.optDouble("y1", 0.0).toFloat()
                val x2 = params.optDouble("x2", 0.0).toFloat()
                val y2 = params.optDouble("y2", 0.0).toFloat()
                val ms = params.optLong("ms", 650L).coerceIn(250L, 3000L)
                updateTarget(x2, y2)
                ActionCursorOverlay.showTrail(context, x1, y1, x2, y2, "DRAG")
                val ok = svc?.dispatchDrag(x1, y1, x2, y2, ms) ?: false
                DispatchResult(ok, if (ok) "Dragged (${x1.toInt()},${y1.toInt()})->(${x2.toInt()},${y2.toInt()}) ${ms}ms" else "Accessibility service not active.")
            }

            "scroll", "screen_scroll" -> {
                val dir = params.optString("direction", params.optString("dir", "down")).lowercase()
                val amount = params.optDouble("amount", 1.0).toFloat()
                val w = dw.toFloat()
                val h = dh.toFloat()
                val k = amount.coerceIn(0.3f, 1.5f)
                val dy = (h * 0.24f * k).coerceAtMost(h * 0.36f)
                val dx = (w * 0.28f * k).coerceAtMost(w * 0.40f)
                when (dir) {
                    "up" -> ActionCursorOverlay.showTrail(context, w * 0.5f, h * 0.5f - dy, w * 0.5f, h * 0.5f + dy, "SCROLL UP")
                    "left" -> ActionCursorOverlay.showTrail(context, w * 0.5f + dx, h * 0.5f, w * 0.5f - dx, h * 0.5f, "SCROLL L")
                    "right" -> ActionCursorOverlay.showTrail(context, w * 0.5f - dx, h * 0.5f, w * 0.5f + dx, h * 0.5f, "SCROLL R")
                    else -> ActionCursorOverlay.showTrail(context, w * 0.5f, h * 0.5f + dy, w * 0.5f, h * 0.5f - dy, "SCROLL DN")
                }
                AgentVisualHub.setTarget(0f, if (dir == "up") -0.6f else 0.6f, "screen_scroll")
                JarvisSfx.play(JarvisSfx.Effect.ACTION_LOCK)
                val ok = svc?.dispatchScroll(dir, amount) ?: false
                DispatchResult(ok, if (ok) "Scrolled $dir (amount=$amount)" else "Accessibility service not active.")
            }

            "type_text", "screen_type" -> {
                val text = params.optString("text", "")
                val submit = params.optBoolean("submit", false)
                if (text.isEmpty()) return DispatchResult(false, "Empty text.")
                AgentVisualHub.setMode(AgentVisualMode.ACTING, "screen_type")
                val ok = svc?.typeIntoFocusedInput(text, submit) ?: false
                DispatchResult(ok, if (ok) "Typed ${text.length} chars (submit=$submit)" else "No focused non-password input found.")
            }

            "back" -> globalNav(svc, AccessibilityService.GLOBAL_ACTION_BACK, "Navigated back")
            "home" -> globalNav(svc, AccessibilityService.GLOBAL_ACTION_HOME, "Navigated home")
            "recents" -> globalNav(svc, AccessibilityService.GLOBAL_ACTION_RECENTS, "Opened recents")
            "notifications" -> globalNav(svc, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Opened notifications")
            "quick_settings" -> globalNav(svc, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Opened quick settings")

            "nav", "nav_action" -> {
                val nav = params.optString("action", params.optString("name", "back")).lowercase()
                runActionInternal(context, svc, nav, JSONObject())
            }

            "open_app" -> {
                val rawTarget = params.optString("package_name", params.optString("pkg", params.optString("label", ""))).trim()
                if (rawTarget.isEmpty()) return DispatchResult(false, "Missing package_name.")
                val pkg = resolvePackageName(context, rawTarget)
                    ?: return DispatchResult(false, "App not found: $rawTarget")
                if (SafetyGuard.isBankingPackage(pkg)) {
                    return DispatchResult(false, "Blocked: refusing to auto-launch banking/UPI app ($pkg).", blocked = true)
                }
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                    ?: return DispatchResult(false, "No launch intent for $pkg")
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                DispatchResult(true, "Launched $pkg")
            }

            "screenshot_snapshot" -> {
                val b64 = svc?.takeScreenshotBase64()
                if (b64 == null) {
                    DispatchResult(false, "Screenshot unavailable (requires Android 11+, Accessibility ON, and Deep Mode).")
                } else {
                    DispatchResult(true, "data:image/jpeg;base64,${b64.take(80)}... (len=${b64.length})")
                }
            }

            "batch", "batch_actions" -> {
                val steps = params.optJSONArray("steps") ?: params.optJSONArray("actions") ?: JSONArray()
                val logs = mutableListOf<String>()
                for (i in 0 until steps.length().coerceAtMost(12)) {
                    val step = steps.optJSONObject(i) ?: continue
                    val act = step.optString("action", step.optString("name", ""))
                    val args = step.optJSONObject("params") ?: step
                    val r = executeAction(context, act, args, bypassConfirm = false)
                    logs.add("#${i + 1} $act: ${r.message}")
                    if (!r.ok) {
                        return DispatchResult(
                            ok = false,
                            message = logs.joinToString(" | "),
                            blocked = r.blocked,
                            needsConfirmation = r.needsConfirmation
                        )
                    }
                    Thread.sleep(200L)
                }
                DispatchResult(true, "Batch done (${logs.size} steps): ${logs.joinToString(" | ")}")
            }

            else -> DispatchResult(false, "Unknown action: $normalized")
        }
    }

    private fun globalNav(svc: OpenDeepXAccessibilityService?, code: Int, okMsg: String): DispatchResult {
        AgentVisualHub.setMode(AgentVisualMode.ACTING, "nav_action")
        val ok = svc?.performGlobalAction(code) ?: false
        return DispatchResult(ok, if (ok) okMsg else "Accessibility service not active.")
    }

    /** Label-to-package lookup so callers can pass either "YouTube" or "com.google.android.youtube". */
    private fun resolvePackageName(context: Context, input: String): String? {
        val pm = context.packageManager
        if (input.contains('.') && pm.getLaunchIntentForPackage(input) != null) return input
        val q = input.lowercase()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        return apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            val pkg = it.activityInfo.packageName.lowercase()
            label == q || label.contains(q) || pkg.contains(q)
        }?.activityInfo?.packageName
    }

    fun buildTapGesture(x: Float, y: Float, durationMs: Long = 60L): GestureDescription {
        val path = Path().apply { moveTo(x, y) }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(30L, 2500L)))
            .build()
    }

    fun buildSwipeGesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): GestureDescription {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, ms))
            .build()
    }

    fun findEditableNode(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable && !focused.isPassword) return focused
        fun search(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 12) return null
            if (node.isEditable && !node.isPassword && node.isVisibleToUser) return node
            for (i in 0 until node.childCount) {
                val found = search(node.getChild(i), depth + 1)
                if (found != null) return found
            }
            return null
        }
        return search(root, 0)
    }

    /** ACTION_SET_TEXT with clipboard + ACTION_PASTE fallback for stubborn Compose/WebView inputs. */
    fun setNodeTextWithFallback(context: Context, node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
        // Clipboard paste fallback
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("opendeepx_input", text))
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }.getOrDefault(false)
    }

    fun submitImeEnter(node: AccessibilityNodeInfo): Boolean {
        return node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }
}
