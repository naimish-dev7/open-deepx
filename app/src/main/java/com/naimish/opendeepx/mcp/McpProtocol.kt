package com.naimish.opendeepx.mcp

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin JSON-RPC 2.0 + MCP protocol definitions (V6 Master).
 * Exposes all 19 Super Screen Control, visual telemetry, device telemetry, and safety tools + 3 resources.
 */
object McpProtocol {

    const val SERVER_NAME = "open-deepx"
    const val SERVER_VERSION = "6.0.0-master"
    const val DEFAULT_PROTOCOL_VERSION = "2025-03-26"
    const val SCREEN_RESOURCE_URI = "opendeepx://screen/current"
    const val STATS_RESOURCE_URI = "opendeepx://stats/tokens"
    const val TELEMETRY_RESOURCE_URI = "opendeepx://device/telemetry"

    data class RpcRequest(
        val id: Any?,
        val method: String,
        val params: JSONObject
    ) {
        val isNotification: Boolean get() = id == null || id === JSONObject.NULL
    }

    fun parseRequest(rawJson: String): RpcRequest {
        val obj = JSONObject(rawJson)
        val id = if (obj.has("id")) obj.get("id") else null
        val method = obj.getString("method")
        val params = obj.optJSONObject("params") ?: JSONObject()
        return RpcRequest(id, method, params)
    }

    fun okResponse(id: Any?, result: JSONObject): JSONObject = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id ?: JSONObject.NULL)
        put("result", result)
    }

    fun errorResponse(id: Any?, code: Int, message: String): JSONObject = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id ?: JSONObject.NULL)
        put("error", JSONObject().apply {
            put("code", code)
            put("message", message)
        })
    }

    fun toolTextResult(text: String, isError: Boolean = false): JSONObject = JSONObject().apply {
        put("isError", isError)
        put("content", JSONArray().put(
            JSONObject().put("type", "text").put("text", text)
        ))
    }

    fun initializeResult(clientRequestedVersion: String?): JSONObject {
        val negotiated = if (!clientRequestedVersion.isNullOrBlank()) clientRequestedVersion else DEFAULT_PROTOCOL_VERSION
        return JSONObject().apply {
            put("protocolVersion", negotiated)
            put("capabilities", JSONObject().apply {
                put("tools", JSONObject().put("listChanged", false))
                put("resources", JSONObject().put("subscribe", false).put("listChanged", false))
            })
            put("serverInfo", JSONObject().apply {
                put("name", SERVER_NAME)
                put("version", SERVER_VERSION)
            })
        }
    }

    fun toolsListResult(): JSONObject {
        val tools = JSONArray().apply {
            put(tool("screen_read", "Return compact indexed UI tree, stateHash, listContinues, and active package.", schema()))
            put(tool("screen_tap", "Tap at absolute screen coordinates (x, y) or indexed node id.", schema(
                props = mapOf(
                    "x" to prop("number", "X pixel coordinate"),
                    "y" to prop("number", "Y pixel coordinate"),
                    "id" to prop("integer", "Optional indexed node id from screen_read")
                )
            )))
            put(tool("screen_double_tap", "Double-tap at (x, y).", schema(
                props = mapOf("x" to prop("number", "X"), "y" to prop("number", "Y")),
                required = listOf("x", "y")
            )))
            put(tool("screen_long_press", "Long-press at (x, y) for ms duration.", schema(
                props = mapOf("x" to prop("number", "X"), "y" to prop("number", "Y"), "ms" to prop("integer", "Duration ms")),
                required = listOf("x", "y")
            )))
            put(tool("screen_swipe", "Swipe from (x1, y1) to (x2, y2) over ms milliseconds.", schema(
                props = mapOf(
                    "x1" to prop("number", "Start X"), "y1" to prop("number", "Start Y"),
                    "x2" to prop("number", "End X"), "y2" to prop("number", "End Y"),
                    "ms" to prop("integer", "Duration ms")
                ),
                required = listOf("x1", "y1", "x2", "y2")
            )))
            put(tool("screen_drag", "Drag smoothly from (x1, y1) to (x2, y2).", schema(
                props = mapOf(
                    "x1" to prop("number", "Start X"), "y1" to prop("number", "Start Y"),
                    "x2" to prop("number", "End X"), "y2" to prop("number", "End Y"),
                    "ms" to prop("integer", "Duration ms (default 650)")
                ),
                required = listOf("x1", "y1", "x2", "y2")
            )))
            put(tool("screen_scroll", "Scroll screen up | down | left | right with optional amount multiplier.", schema(
                props = mapOf(
                    "direction" to prop("string", "up | down | left | right"),
                    "amount" to prop("number", "Scroll multiplier (0.3-1.5)")
                ),
                required = listOf("direction")
            )))
            put(tool("screen_type", "Type text into focused non-password input (clipboard fallback + optional submit).", schema(
                props = mapOf(
                    "text" to prop("string", "Text to input"),
                    "submit" to prop("boolean", "Press IME enter after typing")
                ),
                required = listOf("text")
            )))
            put(tool("nav_action", "Global action: back | home | recents | notifications | quick_settings.", schema(
                props = mapOf("action" to prop("string", "Navigation action name")),
                required = listOf("action")
            )))
            put(tool("open_app", "Launch app by package name or visible label (blocks banking/UPI).", schema(
                props = mapOf("package_name" to prop("string", "Package name or label")),
                required = listOf("package_name")
            )))
            put(tool("batch_actions", "Execute ordered list of actions (max 12), aborting on error/block.", schema(
                props = mapOf(
                    "actions" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "object"))
                ),
                required = listOf("actions")
            )))
            put(tool("screen_verify_state", "Check current screen stateHash and compare against expectedHash.", schema(
                props = mapOf("expected_hash" to prop("integer", "Optional previous hash to compare"))
            )))
            put(tool("agent_status", "Inspect MCP server, pause/banking shield, STOP switch, and Accessibility status.", schema()))
            put(tool("pause_agent", "Enable Pause for Banking safety pause.", schema()))
            put(tool("resume_agent", "Clear manual pause and STOP kill-switch.", schema()))
            put(tool("hud_notify", "Display a short text message on the floating HUD pill.", schema(
                props = mapOf("message" to prop("string", "HUD message")),
                required = listOf("message")
            )))
            put(tool("visual_set_mode", "Drive 3D Fireball/Figure state: idle | listening | thinking | speaking | acting.", schema(
                props = mapOf(
                    "mode" to prop("string", "idle | listening | thinking | speaking | acting"),
                    "tool" to prop("string", "Optional active tool label")
                ),
                required = listOf("mode")
            )))
            put(tool("token_stats", "Return estimated session input/output token counts and mode.", schema()))
            put(tool("device_telemetry", "Return live local time, battery %, charging, network, foreground package, and MCP state.", schema()))
        }
        return JSONObject().put("tools", tools)
    }

    fun resourcesListResult(): JSONObject {
        val list = JSONArray().apply {
            put(JSONObject().apply {
                put("uri", SCREEN_RESOURCE_URI)
                put("name", "Current Screen Snapshot")
                put("description", "Compact read-only snapshot of visible non-sensitive UI labels.")
                put("mimeType", "text/plain")
            })
            put(JSONObject().apply {
                put("uri", STATS_RESOURCE_URI)
                put("name", "Token Usage & Mode Stats")
                put("description", "Estimated session tokens and active Token Saver/Deep mode.")
                put("mimeType", "application/json")
            })
            put(JSONObject().apply {
                put("uri", TELEMETRY_RESOURCE_URI)
                put("name", "Live Device Telemetry")
                put("description", "Battery, charging state, network type, clock, foreground app, and MCP state.")
                put("mimeType", "application/json")
            })
        }
        return JSONObject().put("resources", list)
    }

    fun resourceReadResult(uri: String, text: String, mime: String = "text/plain"): JSONObject = JSONObject().apply {
        put("contents", JSONArray().put(
            JSONObject().put("uri", uri).put("mimeType", mime).put("text", text)
        ))
    }

    private fun prop(type: String, desc: String): JSONObject =
        JSONObject().put("type", type).put("description", desc)

    private fun schema(
        props: Map<String, JSONObject> = emptyMap(),
        required: List<String> = emptyList()
    ): JSONObject = JSONObject().apply {
        put("type", "object")
        val p = JSONObject()
        props.forEach { (k, v) -> p.put(k, v) }
        put("properties", p)
        if (required.isNotEmpty()) put("required", JSONArray(required))
    }

    private fun tool(name: String, desc: String, inputSchema: JSONObject): JSONObject =
        JSONObject().apply {
            put("name", name)
            put("description", desc)
            put("inputSchema", inputSchema)
        }
}
