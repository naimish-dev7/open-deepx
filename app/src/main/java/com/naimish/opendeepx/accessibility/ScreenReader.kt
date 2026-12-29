package com.naimish.opendeepx.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.security.SafetyGuard
import org.json.JSONArray
import org.json.JSONObject

data class ScreenSnapshot(
    val packageName: String,
    val hasPasswordField: Boolean,
    val compactText: String,
    val elementsJson: JSONArray,
    val isBanking: Boolean
)

/**
 * Aggressive token-trimming UI reader targeting ~2,500–4,000 tokens total
 * (including system prompt and tool schema) so free tiers like Groq's 7,000 ITPM
 * limit stay comfortably usable on Vivo Y35.
 */
object ScreenReader {

    private const val MAX_NODES = 65
    private const val MAX_TEXT_CHARS = 72
    private const val MAX_TOTAL_CHARS = 3800

    fun capture(root: AccessibilityNodeInfo?, activePackage: String): ScreenSnapshot {
        val pkg = activePackage.ifBlank { root?.packageName?.toString().orEmpty() }
        val isBanking = SafetyGuard.isBankingPackage(pkg)

        if (root == null || isBanking) {
            return ScreenSnapshot(
                packageName = pkg,
                hasPasswordField = false,
                compactText = if (isBanking) "[REDACTED: UPI/BANKING APP]" else "[No accessible window]",
                elementsJson = JSONArray(),
                isBanking = isBanking
            )
        }

        val elements = JSONArray()
        val lines = StringBuilder()
        var hasPassword = false
        val rect = Rect()

        val maxChars = runCatching { OpenDeepXApp.instance.prefs.tokenBudgetChars }.getOrDefault(MAX_TOTAL_CHARS)
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || elements.length() >= MAX_NODES || lines.length >= maxChars) {
                return
            }
            if (!node.isVisibleToUser) return

            if (node.isPassword) {
                hasPassword = true
                return // Never read password values or siblings near them
            }

            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                rawText.isNotEmpty() -> rawText
                rawDesc.isNotEmpty() -> rawDesc
                else -> ""
            }.replace(Regex("\\s+"), " ").take(MAX_TEXT_CHARS)

            val interactive = node.isClickable || node.isEditable || node.isScrollable ||
                node.isCheckable || node.isLongClickable

            if (interactive || label.isNotEmpty()) {
                node.getBoundsInScreen(rect)
                if (rect.width() > 4 && rect.height() > 4) {
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val obj = JSONObject().apply {
                        put("i", elements.length())
                        if (label.isNotEmpty()) put("t", label)
                        val role = buildString {
                            if (node.isEditable) append("in,")
                            if (node.isClickable) append("tap,")
                            if (node.isScrollable) append("scr,")
                            if (node.isCheckable) append("chk,")
                        }.trimEnd(',')
                        if (role.isNotEmpty()) put("r", role)
                        put("b", JSONArray(listOf(cx, cy)))
                    }
                    elements.put(obj)
                    if (lines.length < maxChars) {
                        lines.append("[${elements.length() - 1}] ")
                        if (roleTag(node).isNotEmpty()) lines.append("${roleTag(node)} ")
                        lines.append(if (label.isNotEmpty()) "\"$label\" " else "")
                        lines.append("@($cx,$cy)\n")
                    }
                }
            }

            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (elements.length() >= MAX_NODES || lines.length >= maxChars) break
            }
        }

        walk(root, 0)

        return ScreenSnapshot(
            packageName = pkg,
            hasPasswordField = hasPassword,
            compactText = lines.toString().trim(),
            elementsJson = elements,
            isBanking = false
        )
    }

    private fun roleTag(n: AccessibilityNodeInfo): String = when {
        n.isEditable -> "INPUT"
        n.isScrollable -> "SCROLL"
        n.isCheckable -> if (n.isChecked) "CHECKED" else "CHECK"
        n.isClickable -> "BTN"
        else -> ""
    }
}
