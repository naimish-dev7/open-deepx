package com.naimish.opendeepx.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.ConfirmationRequest
import com.naimish.opendeepx.security.SafetyGuard
import org.json.JSONArray
import org.json.JSONObject

data class DispatchResult(
    val ok: Boolean,
    val message: String,
    val blocked: Boolean = false,
    val needsConfirmation: Boolean = false
)

/**
 * Shared compact JSON action dispatcher used by both the in-app Agent loop
 * and the pure-Kotlin local MCP Server (McpServerService).
 * Supports: tap, type_text, swipe, scroll, back, home, recents, open_app, batch, hand_to_user.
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

        // Always allow hand_to_user and safe status checks
        if (normalized == "hand_to_user") {
            val reason = params.optString("reason", "Sensitive step requires your touch.")
            AgentStateHub.setPausedForBanking(true)
            return DispatchResult(ok = true, message = "Handed to user: $reason")
        }

        // Strict SafetyGuard gate before every interactive action
        val block = checkGate()
        if (block != null) {
            return DispatchResult(ok = false, message = block.message, blocked = true)
        }

        // Confirmation gate for send / delete / payment actions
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

        return when (normalized) {
            "tap", "screen_tap" -> {
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) return DispatchResult(false, "Invalid x/y coordinates.")
                val ok = svc?.dispatchTap(x, y) ?: false
                DispatchResult(ok, if (ok) "Tapped ($x, $y)" else "Accessibility service not active.")
            }

            "type_text", "screen_type" -> {
                val text = params.optString("text", "")
                if (text.isEmpty()) return DispatchResult(false, "Empty text.")
                val ok = svc?.typeIntoFocusedInput(text) ?: false
                DispatchResult(ok, if (ok) "Typed ${text.length} chars" else "No focused non-password input found.")
            }

            "swipe", "screen_swipe" -> {
                val x1 = params.optDouble("x1", 0.0).toFloat()
                val y1 = params.optDouble("y1", 0.0).toFloat()
                val x2 = params.optDouble("x2", 0.0).toFloat()
                val y2 = params.optDouble("y2", 0.0).toFloat()
                val ms = params.optLong("ms", 260L).coerceIn(60L, 2000L)
                val ok = svc?.dispatchSwipe(x1, y1, x2, y2, ms) ?: false
                DispatchResult(ok, if (ok) "Swiped ($x1,$y1)->($x2,$y2) ${ms}ms" else "Accessibility service not active.")
            }

            "scroll", "screen_scroll" -> {
                val dir = params.optString("direction", params.optString("dir", "down")).lowercase()
                val ok = svc?.dispatchScroll(dir) ?: false
                DispatchResult(ok, if (ok) "Scrolled $dir" else "Accessibility service not active.")
            }

            "back" -> {
                val ok = svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ?: false
                DispatchResult(ok, if (ok) "Navigated back" else "Accessibility service not active.")
            }

            "home" -> {
                val ok = svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ?: false
                DispatchResult(ok, if (ok) "Navigated home" else "Accessibility service not active.")
            }

            "recents" -> {
                val ok = svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) ?: false
                DispatchResult(ok, if (ok) "Opened recents" else "Accessibility service not active.")
            }

            "nav_action" -> {
                val nav = params.optString("action", params.optString("name", "back")).lowercase()
                executeAction(context, nav, JSONObject(), bypassConfirm = true)
            }

            "open_app" -> {
                val pkg = params.optString("package_name", params.optString("pkg", "")).trim()
                if (pkg.isEmpty()) return DispatchResult(false, "Missing package_name.")
                if (SafetyGuard.isBankingPackage(pkg)) {
                    return DispatchResult(false, "Blocked: refusing to auto-launch banking/UPI app ($pkg).", blocked = true)
                }
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                    ?: return DispatchResult(false, "App not found: $pkg")
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                DispatchResult(true, "Launched $pkg")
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
                    Thread.sleep(220L)
                }
                DispatchResult(true, "Batch done (${logs.size} steps): ${logs.joinToString(" | ")}")
            }

            else -> DispatchResult(false, "Unknown action: $normalized")
        }
    }

    fun buildTapGesture(x: Float, y: Float): GestureDescription {
        val path = Path().apply { moveTo(x, y) }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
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

    fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }
}
