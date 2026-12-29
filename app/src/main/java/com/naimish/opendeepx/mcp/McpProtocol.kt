package com.naimish.opendeepx.mcp

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin JSON-RPC 2.0 + MCP protocol definitions and envelope helpers.
 * Supports: initialize, notifications/initialized, ping, tools/list, tools/call,
 * resources/list, resources/read.
 */
object McpProtocol {

    const val SERVER_NAME = "open-deepx"
    const val SERVER_VERSION = "1.0.0"
    const val DEFAULT_PROTOCOL_VERSION = "2025-03-26"
    const val SCREEN_RESOURCE_URI = "opendeepx://screen/current"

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
            JSONObject()
                .put("type", "text")
                .put("text", text)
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
            put(tool("screen_read", "Return compact capped UI tree and active foreground package name.", schema()))
            put(tool("screen_tap", "Tap at absolute screen coordinates (x, y).", schema(
                props = mapOf(
                    "x" to prop("number", "X pixel coordinate"),
                    "y" to prop("number", "Y pixel coordinate")
                ),
                required = listOf("x", "y")
            )))
            put(tool("screen_swipe", "Swipe from (x1, y1) to (x2, y2) over ms milliseconds.", schema(
                props = mapOf(
                    "x1" to prop("number", "Start X"),
                    "y1" to prop("number", "Start Y"),
                    "x2" to prop("number", "End X"),
                    "y2" to prop("number", "End Y"),
                    "ms" to prop("integer", "Duration in ms (60-2000)")
                ),
                required = listOf("x1", "y1", "x2", "y2")
            )))
            put(tool("screen_scroll", "Scroll screen in direction: up | down | left | right.", schema(
                props = mapOf("direction" to prop("string", "up | down | left | right")),
                required = listOf("direction")
            )))
            put(tool("screen_type", "Type text into the focused non-password input field.", schema(
                props = mapOf("text" to prop("string", "Text to input")),
                required = listOf("text")
            )))
            put(tool("nav_action", "Perform global Android navigation: back | home | recents.", schema(
                props = mapOf("action" to prop("string", "back | home | recents")),
                required = listOf("action")
            )))
            put(tool("open_app", "Launch an app by Android package name (blocks banking/UPI apps).", schema(
                props = mapOf("package_name" to prop("string", "Android package name")),
                required = listOf("package_name")
            )))
            put(tool("batch_actions", "Execute an ordered list of actions (max 12).", schema(
                props = mapOf(
                    "actions" to JSONObject()
                        .put("type", "array")
                        .put("description", "Array of {action, params} objects")
                        .put("items", JSONObject().put("type", "object"))
                ),
                required = listOf("actions")
            )))
            put(tool("agent_status", "Inspect MCP server, pause/banking shield, STOP switch, and Accessibility readiness.", schema()))
            put(tool("pause_agent", "Engage Pause for Banking / manual safety pause.", schema()))
            put(tool("resume_agent", "Clear manual pause and STOP kill-switch.", schema()))
            put(tool("hud_notify", "Display a brief status message on the floating HUD pill.", schema(
                props = mapOf("message" to prop("string", "Short HUD status message")),
                required = listOf("message")
            )))
        }
        return JSONObject().put("tools", tools)
    }

    fun resourcesListResult(): JSONObject {
        val list = JSONArray().put(
            JSONObject().apply {
                put("uri", SCREEN_RESOURCE_URI)
                put("name", "Current Screen Snapshot")
                put("description", "Read-only compact snapshot of visible non-sensitive UI labels.")
                put("mimeType", "text/plain")
            }
        )
        return JSONObject().put("resources", list)
    }

    fun resourceReadResult(uri: String, text: String): JSONObject = JSONObject().apply {
        put("contents", JSONArray().put(
            JSONObject()
                .put("uri", uri)
                .put("mimeType", "text/plain")
                .put("text", text)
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
