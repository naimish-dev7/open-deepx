package com.naimish.opendeepx.ui.visual

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.sin

enum class AgentVisualMode(val label: String) {
    IDLE("IDLE"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING"),
    ACTING("ACTING"),
    PAUSED_BANKING("PAUSED"),
    ERROR("ERROR")
}

enum class HeroVisualStyle(val label: String) {
    FIREBALL("Fireball"),
    HOLO_FIGURE("Figure"),
    DUAL_SWITCH("Both")
}

enum class GraphicsQuality(val label: String) {
    BATTERY_SAVER("Battery Saver"),
    AUTO("Auto"),
    HIGH("High")
}

enum class AccentPalette(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val core: Color,
    val ember: Color
) {
    OBSIDIAN_CYAN(
        label = "Obsidian Cyan",
        primary = Color(0xFF22D3EE),
        secondary = Color(0xFF3B82F6),
        core = Color(0xFFF8FAFC),
        ember = Color(0xFF0EA5E9)
    ),
    MOLTEN_AMBER(
        label = "Molten Amber",
        primary = Color(0xFFF59E0B),
        secondary = Color(0xFFEA580C),
        core = Color(0xFFFFFBEB),
        ember = Color(0xFFDC2626)
    ),
    ARMOR_CRIMSON(
        label = "Armor Crimson",
        primary = Color(0xFFEF4444),
        secondary = Color(0xFFF59E0B),
        core = Color(0xFFFEF3C7),
        ember = Color(0xFF991B1B)
    ),
    STEALTH_MONO(
        label = "Stealth Mono",
        primary = Color(0xFFE2E8F0),
        secondary = Color(0xFF64748B),
        core = Color(0xFFFFFFFF),
        ember = Color(0xFF334155)
    )
}

data class AgentVisualTelemetry(
    val mode: AgentVisualMode = AgentVisualMode.IDLE,
    val micLevel: Float = 0f,
    val speechLevel: Float = 0f,
    val targetNormX: Float = 0f,
    val targetNormY: Float = 0f,
    val activeToolName: String = "",
    val heroStyle: HeroVisualStyle = HeroVisualStyle.DUAL_SWITCH,
    val activeDualTab: HeroVisualStyle = HeroVisualStyle.HOLO_FIGURE,
    val palette: AccentPalette = AccentPalette.OBSIDIAN_CYAN,
    val quality: GraphicsQuality = GraphicsQuality.AUTO,
    val blinkingEnabled: Boolean = true,
    val lipSyncEnabled: Boolean = true,
    val floatingMini3d: Boolean = true,
    val reducedMotion: Boolean = false,
    val compactBubbles: Boolean = false,
    val showTokenBadges: Boolean = true,
    val strictCleanMode: Boolean = false,
    val tokenSaverMode: Boolean = true,
    val historyWindow: Int = 8,
    val fallbackChainEnabled: Boolean = true,
    val sessionInputTokens: Int = 0,
    val sessionOutputTokens: Int = 0
)

/**
 * Shared reactive StateFlow connecting Accessibility actions, WakeWordService,
 * LiveVoiceService, MCP Server, and the 3D Fireball / Holographic Figure visuals.
 */
object AgentVisualHub {
    private val _state = MutableStateFlow(AgentVisualTelemetry())
    val state: StateFlow<AgentVisualTelemetry> = _state.asStateFlow()

    fun update(transform: (AgentVisualTelemetry) -> AgentVisualTelemetry) {
        _state.value = transform(_state.value)
    }

    fun setMode(mode: AgentVisualMode, toolName: String = "") {
        _state.value = _state.value.copy(mode = mode, activeToolName = toolName)
    }

    fun setTarget(normX: Float, normY: Float, toolName: String = "screen_action") {
        _state.value = _state.value.copy(
            mode = AgentVisualMode.ACTING,
            targetNormX = normX.coerceIn(-1f, 1f),
            targetNormY = normY.coerceIn(-1f, 1f),
            activeToolName = toolName
        )
    }

    fun setMicLevel(level: Float) {
        _state.value = _state.value.copy(micLevel = level.coerceIn(0f, 1f))
    }

    fun setSpeechLevel(level: Float) {
        _state.value = _state.value.copy(speechLevel = level.coerceIn(0f, 1f))
    }

    fun addTokens(inputTokens: Int, outputTokens: Int) {
        val cur = _state.value
        _state.value = cur.copy(
            sessionInputTokens = cur.sessionInputTokens + inputTokens.coerceAtLeast(0),
            sessionOutputTokens = cur.sessionOutputTokens + outputTokens.coerceAtLeast(0)
        )
    }
}

/* ---- Zero-allocation 3D projection helpers for locked 60fps Compose Canvas ---- */

class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }
}

class ProjectedPoint(var sx: Float = 0f, var sy: Float = 0f, var depth: Float = 1f, var z: Float = 0f)

object Math3D {
    fun rotateXY(
        x: Float,
        y: Float,
        z: Float,
        yawRad: Float,
        pitchRad: Float,
        out: Vec3
    ): Vec3 {
        val cy = cos(yawRad)
        val sy = sin(yawRad)
        val rx = x * cy + z * sy
        val rz1 = -x * sy + z * cy

        val cp = cos(pitchRad)
        val sp = sin(pitchRad)
        val ry = y * cp - rz1 * sp
        val rz = y * sp + rz1 * cp
        return out.set(rx, ry, rz)
    }

    fun project(
        p: Vec3,
        cx: Float,
        cy: Float,
        scale: Float,
        camDist: Float = 3.2f,
        out: ProjectedPoint
    ): ProjectedPoint {
        val denom = (camDist - p.z).coerceAtLeast(0.45f)
        val k = camDist / denom
        out.sx = cx + p.x * scale * k
        out.sy = cy + p.y * scale * k
        out.depth = k
        out.z = p.z
        return out
    }
}
