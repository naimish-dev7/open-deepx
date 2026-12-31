package com.naimish.opendeepx.ai

import android.content.Context
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AgentRunResult(
    val ok: Boolean,
    val finalText: String,
    val steps: List<AgentStep>,
    val httpCode: Int = 200,
    val providerUsed: String = "",
    val totalTokens: Int = 0
)

/**
 * Autonomous multi-step phone agent loop working across ALL 5 AI providers.
 * When autonomousToolLoop is enabled, injects a strict compact tool protocol so the model
 * can emit {"tool":"...","args":{...},"thought":"..."} envelopes executed by ActionDispatcher
 * (triggering ActionCursorOverlay, JarvisSfx.ACTION_LOCK, SafetyGuard & state-hash verification).
 */
object AgentExecutor {

    private val TOOL_PROTOCOL = """
        You can optionally execute ONE Android phone tool per turn by replying ONLY with a single raw JSON object (no markdown fences, no extra prose):
        {"tool":"<name>","args":{...},"thought":"<short note>"}
        Available tools:
        - screen_read {}
        - tap_node {"id":int}
        - screen_tap {"x":num,"y":num}
        - screen_double_tap {"x":num,"y":num}
        - screen_long_press {"x":num,"y":num,"ms":int}
        - screen_scroll {"direction":"up|down|left|right"}
        - screen_swipe {"x1":num,"y1":num,"x2":num,"y2":num,"ms":int}
        - screen_type {"text":"...","submit":bool}
        - nav_action {"action":"back|home|recents|notifications|quick_settings"}
        - open_app {"package_name":"app label or pkg"}
        - wait {"ms":int}
        - hand_to_user {"reason":"..."}
        Only call a tool when the user wants you to act on the phone or inspect a fresh screen. Otherwise reply directly in natural concise text. Never guess node IDs — read screen first.
    """.trimIndent()

    suspend fun run(
        context: Context,
        prefs: AgentPrefs,
        userMessage: String,
        history: List<ChatTurn>,
        provider: ProviderType,
        onStep: (AgentStep) -> Unit,
        onProgress: (String) -> Unit
    ): AgentRunResult = withContext(Dispatchers.IO) {
        val steps = mutableListOf<AgentStep>()
        var totalTokens = 0
        val maxSteps = if (prefs.autonomousToolLoop) prefs.maxAgentSteps.coerceIn(1, 8) else 1
        val extraPrompt = if (prefs.autonomousToolLoop) TOOL_PROTOCOL else ""

        val workingHistory = history.toMutableList()
        var currentPrompt = userMessage
        var lastReply = AiReply(false, "No response.", 0, provider.label, 0)

        for (stepIdx in 1..maxSteps) {
            if (AgentStateHub.stopKillSwitch.value) {
                val abort = AgentStep("Aborted", "Kill-switch engaged before step $stepIdx", "BLOCKED")
                steps.add(abort)
                onStep(abort)
                return@withContext AgentRunResult(false, "Stopped by user.", steps, 0, provider.label, totalTokens)
            }

            val snap = OpenDeepXAccessibilityService.instance?.captureCompactSnapshot()
            val screenCtx = when {
                snap == null -> "[Accessibility off — no screen context]"
                snap.isBanking -> "[REDACTED: Banking/UPI app]"
                snap.hasPasswordField -> "[REDACTED: Password field detected]"
                else -> "pkg=${snap.packageName}\n${snap.compactText}"
            }
            if (stepIdx == 1) {
                val capStep = AgentStep(
                    "Capture screen",
                    if (snap == null) "Accessibility off" else "${snap.compactText.length} chars (${snap.packageName.ifBlank { "active" }})",
                    if (snap?.isBanking == true || snap?.hasPasswordField == true) "BLOCKED" else "OK"
                )
                steps.add(capStep)
                onStep(capStep)
            }

            onProgress(if (stepIdx == 1) "Thinking..." else "Step $stepIdx/$maxSteps: Reasoning...")
            AgentVisualHub.setMode(AgentVisualMode.THINKING, provider.label)

            val reply = AiRouter.chat(
                prefs = prefs,
                userMessage = currentPrompt,
                screenContext = screenCtx,
                providerOverride = provider,
                allowFallback = true,
                history = workingHistory,
                extraInstruction = extraPrompt
            )
            lastReply = reply
            totalTokens += reply.estimatedTokens

            if (!reply.ok) {
                val errStep = AgentStep("Route to ${provider.label}", "HTTP ${reply.httpCode}", "ERR")
                steps.add(errStep)
                onStep(errStep)
                return@withContext AgentRunResult(false, reply.text, steps, reply.httpCode, reply.providerUsed, totalTokens)
            }

            // If tool calling is off, or reply isn't a tool call JSON envelope, finish cleanly!
            val parsedTool = if (prefs.autonomousToolLoop) tryParseToolEnvelope(reply.text) else null
            if (parsedTool == null) {
                val doneStep = AgentStep("Response ready", "${reply.providerUsed} (HTTP ${reply.httpCode})", "OK")
                steps.add(doneStep)
                onStep(doneStep)
                return@withContext AgentRunResult(true, reply.text, steps, reply.httpCode, reply.providerUsed, totalTokens)
            }

            val (toolName, toolArgs, thought) = parsedTool
            onProgress("Step $stepIdx/$maxSteps: Executing $toolName")
            AgentVisualHub.setMode(AgentVisualMode.ACTING, toolName)

            val toolResultText = if (toolName == "screen_read") {
                val fresh = OpenDeepXAccessibilityService.instance?.captureCompactSnapshot()
                val note = if (fresh == null) "Accessibility service not active." else "Read ${fresh.indexed.size} nodes on ${fresh.packageName}"
                val s = AgentStep("Tool: screen_read", note, if (fresh == null) "ERR" else "OK")
                steps.add(s)
                onStep(s)
                fresh?.compactText?.take(2000) ?: note
            } else {
                val dr = ActionDispatcher.executeAction(context, toolName, toolArgs)
                val status = when {
                    dr.needsConfirmation -> "CONFIRM"
                    dr.blocked -> "BLOCKED"
                    dr.ok -> "OK"
                    else -> "ERR"
                }
                val detail = if (thought.isNotBlank()) "$thought — ${dr.message}" else dr.message
                val s = AgentStep("Tool: $toolName", detail.take(140), status)
                steps.add(s)
                onStep(s)
                if (dr.needsConfirmation) {
                    return@withContext AgentRunResult(
                        true,
                        "Awaiting your approval on the confirmation dialog before running $toolName, ${prefs.honorific}.",
                        steps,
                        200,
                        reply.providerUsed,
                        totalTokens
                    )
                }
                if (dr.blocked || toolName == "hand_to_user") {
                    return@withContext AgentRunResult(true, dr.message, steps, 200, reply.providerUsed, totalTokens)
                }
                dr.message
            }

            workingHistory.add(ChatTurn(isUser = true, text = currentPrompt.take(400)))
            workingHistory.add(ChatTurn(isUser = false, text = reply.text.take(400)))
            currentPrompt = "Tool \"$toolName\" result: $toolResultText\nIf the task is complete, respond concisely in plain text (no JSON). Otherwise emit the next single JSON tool call."
            delay(280L)
        }

        // Max steps reached — summarize cleanly
        val summary = if (tryParseToolEnvelope(lastReply.text) != null) {
            "Completed $maxSteps autonomous steps, ${prefs.honorific}. Tap the step timeline above for details."
        } else {
            lastReply.text
        }
        AgentRunResult(true, summary, steps, lastReply.httpCode, lastReply.providerUsed, totalTokens)
    }

    private data class ToolCallSpec(val name: String, val args: JSONObject, val thought: String)

    private fun tryParseToolEnvelope(raw: String): ToolCallSpec? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        val name = obj.optString("tool", "").trim()
        if (name.isBlank()) return null
        val args = obj.optJSONObject("args") ?: JSONObject()
        val thought = obj.optString("thought", "").trim()
        return ToolCallSpec(name, args, thought)
    }
}
