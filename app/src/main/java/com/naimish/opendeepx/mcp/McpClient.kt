package com.naimish.opendeepx.mcp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class McpClientResult(
    val ok: Boolean,
    val summary: String,
    val tools: List<String> = emptyList(),
    val raw: String = ""
)

/**
 * Pure-Kotlin outbound MCP client for calling external HTTP JSON-RPC 2.0 MCP servers
 * or Termux/agy bridges: initialize -> tools/list -> tools/call.
 */
object McpClient {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val seq = AtomicInteger(1)
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(url: String, bearerToken: String): McpClientResult =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) {
                return@withContext McpClientResult(false, "Enter an external MCP URL first.")
            }
            val init = postRpc(
                url = url,
                token = bearerToken,
                method = "initialize",
                params = JSONObject().apply {
                    put("protocolVersion", McpProtocol.DEFAULT_PROTOCOL_VERSION)
                    put("capabilities", JSONObject())
                    put("clientInfo", JSONObject().put("name", "open-deepx-client").put("version", "1.0.0"))
                }
            )
            if (!init.ok) return@withContext init

            val listed = listTools(url, bearerToken)
            if (!listed.ok) return@withContext listed
            McpClientResult(
                ok = true,
                summary = "Connected! Found ${listed.tools.size} tool(s): ${listed.tools.joinToString(", ")}",
                tools = listed.tools,
                raw = listed.raw
            )
        }

    suspend fun listTools(url: String, bearerToken: String): McpClientResult =
        withContext(Dispatchers.IO) {
            val res = postRpc(url, bearerToken, "tools/list", JSONObject())
            if (!res.ok) return@withContext res
            val tools = mutableListOf<String>()
            runCatching {
                val arr = JSONObject(res.raw).optJSONObject("result")?.optJSONArray("tools")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        tools.add(arr.getJSONObject(i).optString("name", "unknown"))
                    }
                }
            }
            McpClientResult(true, "Listed ${tools.size} tools", tools, res.raw)
        }

    suspend fun callTool(
        url: String,
        bearerToken: String,
        toolName: String,
        arguments: JSONObject
    ): McpClientResult = withContext(Dispatchers.IO) {
        val params = JSONObject()
            .put("name", toolName)
            .put("arguments", arguments)
        postRpc(url, bearerToken, "tools/call", params)
    }

    private fun postRpc(
        url: String,
        token: String,
        method: String,
        params: JSONObject
    ): McpClientResult {
        val body = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", seq.getAndIncrement())
            put("method", method)
            put("params", params)
        }
        val reqBuilder = Request.Builder()
            .url(url.trim())
            .post(body.toString().toRequestBody(jsonType))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${token.trim()}")
        }
        return try {
            http.newCall(reqBuilder.build()).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    McpClientResult(false, "HTTP ${res.code}: ${raw.take(180)}", raw = raw)
                } else {
                    McpClientResult(true, "OK (${res.code})", raw = raw)
                }
            }
        } catch (e: Exception) {
            McpClientResult(false, "Connection failed: ${e.message}")
        }
    }
}
