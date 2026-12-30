package com.naimish.opendeepx.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.security.SafetyGuard
import org.json.JSONArray
import org.json.JSONObject

data class IndexedElement(
    val id: Int,
    val className: String,
    val label: String,
    val centerX: Int,
    val centerY: Int,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean
)

data class ScreenSnapshot(
    val packageName: String,
    val hasPasswordField: Boolean,
    val compactText: String,
    val elementsJson: JSONArray,
    val indexed: Map<Int, IndexedElement>,
    val listContinues: Boolean,
    val stateHash: Int,
    val isBanking: Boolean
)

/**
 * Super Screen Reader inspired by MIT joungminsung/OpenPhoneUse TreeCompressor.kt &
 * AccessibilityTreeReader.kt:
 * - Compact indexed elements: [id] class "label/text" (cx, cy) flags(...)
 * - Saver Mode (lean tree ~2,500–3,500 tokens) vs Deep Mode (richer hierarchy)
 * - List continuation flag (listContinues) for scroll hints
 * - Stable stateHash for post-action change verification
 * - Strict UPI/banking redaction and password node skipping
 */
object ScreenReader {

    private const val SAVER_MAX_NODES = 65
    private const val DEEP_MAX_NODES = 140
    private const val MAX_TEXT_CHARS = 78
    private const val DEFAULT_MAX_CHARS = 3800

    @Volatile
    var lastIndexed: Map<Int, IndexedElement> = emptyMap()
        private set

    fun capture(root: AccessibilityNodeInfo?, activePackage: String): ScreenSnapshot {
        val pkg = activePackage.ifBlank { root?.packageName?.toString().orEmpty() }
        val prefs = runCatching { OpenDeepXApp.instance.prefs }.getOrNull()
        val bankAutoPause = prefs?.bankAutoPauseEnabled ?: true
        val isBanking = bankAutoPause && SafetyGuard.isBankingPackage(pkg)

        if (root == null || isBanking) {
            lastIndexed = emptyMap()
            return ScreenSnapshot(
                packageName = pkg,
                hasPasswordField = false,
                compactText = if (isBanking) "[REDACTED: UPI/BANKING APP]" else "[No accessible window]",
                elementsJson = JSONArray(),
                indexed = emptyMap(),
                listContinues = false,
                stateHash = 0,
                isBanking = isBanking
            )
        }

        val saver = prefs?.tokenSaverMode ?: true
        val maxNodes = if (saver) SAVER_MAX_NODES else DEEP_MAX_NODES
        val maxChars = if (saver) {
            (prefs?.tokenBudgetChars ?: DEFAULT_MAX_CHARS).coerceAtMost(4200)
        } else {
            ((prefs?.tokenBudgetChars ?: DEFAULT_MAX_CHARS) * 2).coerceAtMost(12000)
        }

        val elements = JSONArray()
        val indexedMap = LinkedHashMap<Int, IndexedElement>()
        val lines = StringBuilder()
        var hasPassword = false
        var listContinues = false
        val rect = Rect()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 16 || indexedMap.size >= maxNodes || lines.length >= maxChars) {
                return
            }
            if (!node.isVisibleToUser) return
            if (node.isPassword) {
                hasPassword = true
                return
            }

            if (node.isScrollable) {
                val acts = node.actionList
                if (acts.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }) {
                    listContinues = true
                }
            }

            val shortClass = node.className?.toString()?.substringAfterLast('.') ?: "View"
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
                    val id = indexedMap.size + 1
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val flags = buildList {
                        if (node.isClickable) add("clickable")
                        if (node.isEditable) add("editable")
                        if (node.isScrollable) add("scrollable")
                        if (node.isCheckable) add(if (node.isChecked) "checked" else "checkable")
                    }
                    indexedMap[id] = IndexedElement(
                        id = id,
                        className = shortClass,
                        label = label,
                        centerX = cx,
                        centerY = cy,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        checked = node.isChecked
                    )
                    elements.put(JSONObject().apply {
                        put("id", id)
                        put("cls", shortClass)
                        if (label.isNotEmpty()) put("t", label)
                        put("x", cx)
                        put("y", cy)
                        if (flags.isNotEmpty()) put("f", JSONArray(flags))
                    })
                    if (lines.length < maxChars) {
                        lines.append("[$id] $shortClass ")
                        if (label.isNotEmpty()) lines.append("\"$label\" ")
                        lines.append("($cx,$cy)")
                        if (flags.isNotEmpty()) lines.append(" ${flags.joinToString(",")}")
                        lines.append('\n')
                    }
                }
            }

            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (indexedMap.size >= maxNodes || lines.length >= maxChars) break
            }
        }

        walk(root, 0)
        if (listContinues && lines.length < maxChars) {
            lines.append("[MORE_BELOW] scrollable list continues down\n")
        }

        val text = lines.toString().trim()
        lastIndexed = indexedMap

        return ScreenSnapshot(
            packageName = pkg,
            hasPasswordField = hasPassword,
            compactText = text,
            elementsJson = elements,
            indexed = indexedMap,
            listContinues = listContinues,
            stateHash = "$pkg|$text".hashCode(),
            isBanking = false
        )
    }
}
