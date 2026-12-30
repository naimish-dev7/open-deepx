package com.naimish.opendeepx.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ProviderType(
    val label: String,
    val subtitle: String,
    val defaultModel: String,
    val defaultBaseUrl: String
) {
    OPENAI(
        label = "OpenAI / ChatGPT",
        subtitle = "GPT-4o / GPT-4.1 mini",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    ANTHROPIC(
        label = "Anthropic / Claude",
        subtitle = "Claude Sonnet / Haiku",
        defaultModel = "claude-3-5-sonnet-latest",
        defaultBaseUrl = "https://api.anthropic.com/v1"
    ),
    GEMINI(
        label = "Google / Gemini",
        subtitle = "Gemini Flash / Live WebSocket",
        defaultModel = "gemini-3.8-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
    ),
    XAI(
        label = "xAI / Grok",
        subtitle = "Grok-2 / Grok-3 mini",
        defaultModel = "grok-2-latest",
        defaultBaseUrl = "https://api.x.ai/v1"
    ),
    CUSTOM(
        label = "Your own server",
        subtitle = "OpenRouter / Groq / Local Termux",
        defaultModel = "openai/gpt-oss-20b",
        defaultBaseUrl = "https://api.groq.com/openai/v1"
    )
}

enum class VoiceHudState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    PAUSED("Bank-Paused"),
    ERROR("Reconnecting")
}

data class AgentStep(
    val title: String,
    val detail: String,
    val status: String = "OK" // OK | BLOCKED | CONFIRM | ERR
)

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val steps: List<AgentStep> = emptyList(),
    val estimatedTokens: Int = 0,
    val timestamp: String = nowClock()
)

data class HistoryEntry(
    val id: Long = System.nanoTime(),
    val title: String,
    val provider: String,
    val stepCount: Int,
    val timestamp: String = nowClock()
)

data class SavedPrompt(
    val id: String,
    val title: String,
    val prompt: String,
    val tag: String
)

data class McpLogEntry(
    val id: Long = System.nanoTime(),
    val tool: String,
    val status: String, // Allowed | Blocked | Needs Confirm | Error
    val note: String,
    val timestamp: String = nowClock()
)

data class ConfirmationRequest(
    val id: Long = System.nanoTime(),
    val actionName: String,
    val summary: String,
    val onApprove: () -> Unit,
    val onDeny: () -> Unit
)

object AgentStateHub {
    private val _hudState = MutableStateFlow(VoiceHudState.IDLE)
    val hudState: StateFlow<VoiceHudState> = _hudState.asStateFlow()

    private val _hudNote = MutableStateFlow("Ready")
    val hudNote: StateFlow<String> = _hudNote.asStateFlow()

    private val _pausedForBanking = MutableStateFlow(false)
    val pausedForBanking: StateFlow<Boolean> = _pausedForBanking.asStateFlow()

    private val _stopKillSwitch = MutableStateFlow(false)
    val stopKillSwitch: StateFlow<Boolean> = _stopKillSwitch.asStateFlow()

    private val _mcpRunning = MutableStateFlow(false)
    val mcpRunning: StateFlow<Boolean> = _mcpRunning.asStateFlow()

    private val _wakeWordRunning = MutableStateFlow(false)
    val wakeWordRunning: StateFlow<Boolean> = _wakeWordRunning.asStateFlow()

    private val _lastWakeEvent = MutableStateFlow("")
    val lastWakeEvent: StateFlow<String> = _lastWakeEvent.asStateFlow()

    private val _mcpLogs = MutableStateFlow<List<McpLogEntry>>(emptyList())
    val mcpLogs: StateFlow<List<McpLogEntry>> = _mcpLogs.asStateFlow()

    private val _pendingConfirm = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirm: StateFlow<ConfirmationRequest?> = _pendingConfirm.asStateFlow()

    private val _lastForegroundPkg = MutableStateFlow("")
    val lastForegroundPkg: StateFlow<String> = _lastForegroundPkg.asStateFlow()

    private val _autoPausedBankPkg = MutableStateFlow<String?>(null)
    val autoPausedBankPkg: StateFlow<String?> = _autoPausedBankPkg.asStateFlow()

    fun setHud(state: VoiceHudState, note: String = state.label) {
        _hudState.value = state
        _hudNote.value = note
    }

    fun setPausedForBanking(paused: Boolean) {
        _pausedForBanking.value = paused
        if (paused) setHud(VoiceHudState.PAUSED, "Bank-Safe active")
        else if (_hudState.value == VoiceHudState.PAUSED) setHud(VoiceHudState.IDLE, "Resumed")
    }

    fun setAutoPausedBankPkg(pkg: String?) {
        _autoPausedBankPkg.value = pkg
    }

    fun setStopKillSwitch(stopped: Boolean) {
        _stopKillSwitch.value = stopped
        if (stopped) setHud(VoiceHudState.IDLE, "STOP engaged")
    }

    fun setMcpRunning(running: Boolean) {
        _mcpRunning.value = running
    }

    fun setWakeWordRunning(running: Boolean) {
        _wakeWordRunning.value = running
    }

    fun setLastWakeEvent(text: String) {
        _lastWakeEvent.value = text
    }

    fun setForegroundPkg(pkg: String) {
        _lastForegroundPkg.value = pkg
    }

    fun addMcpLog(tool: String, status: String, note: String) {
        val safeNote = note.take(120)
        val entry = McpLogEntry(tool = tool, status = status, note = safeNote)
        _mcpLogs.value = (listOf(entry) + _mcpLogs.value).take(60)
    }

    fun requestConfirm(req: ConfirmationRequest) {
        _pendingConfirm.value = req
    }

    fun clearConfirm() {
        _pendingConfirm.value = null
    }
}

fun nowClock(): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
