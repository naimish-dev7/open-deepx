package com.naimish.opendeepx.mcp

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.security.SafetyGuard
import com.naimish.opendeepx.ui.MainActivity
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import com.naimish.opendeepx.voice.DeviceTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin HTTP/1.1 + SSE / Streamable HTTP MCP Server bound STRICTLY to 127.0.0.1.
 * Exposes all 19 Super Screen Control tools and 3 resources with Bearer auth (HTTP 401).
 */
class McpServerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    override fun onCreate() {
        super.onCreate()
        val port = OpenDeepXApp.instance.prefs.mcpServerPort
        startForeground(NOTIF_ID, buildNotification("127.0.0.1:$port (Bearer protected)"))
        startServer(port)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startServer(port: Int) {
        scope.launch {
            try {
                val ss = ServerSocket(port, 32, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                AgentStateHub.setMcpRunning(true)
                AgentStateHub.addMcpLog("server", "Allowed", "Listening on http://127.0.0.1:$port/mcp")

                while (isActive && !ss.isClosed) {
                    val sock = try {
                        ss.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    scope.launch { handleClient(sock) }
                }
            } catch (e: Exception) {
                AgentStateHub.setMcpRunning(false)
                AgentStateHub.addMcpLog("server", "Error", "Bind failed: ${e.message}")
                stopSelf()
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 15_000
            val input = BufferedInputStream(s.getInputStream())
            val out = s.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: return
            val lines = headerBytes.toString(StandardCharsets.ISO_8859_1).split("\r\n")
            if (lines.isEmpty()) return

            val requestParts = lines[0].split(" ")
            if (requestParts.size < 2) return
            val method = requestParts[0].uppercase()
            val path = requestParts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val idx = lines[i].indexOf(':')
                if (idx > 0) {
                    headers[lines[i].substring(0, idx).trim().lowercase()] = lines[i].substring(idx + 1).trim()
                }
            }

            val expectedToken = OpenDeepXApp.instance.prefs.mcpBearerToken
            val auth = headers["authorization"].orEmpty()
            if (expectedToken.isBlank() || auth != "Bearer $expectedToken") {
                AgentStateHub.addMcpLog("$method $path", "Blocked", "401 Unauthorized")
                writeJson(out, 401, "Unauthorized", JSONObject().put("error", "Unauthorized"))
                return
            }

            when {
                method == "GET" && path == "/sse" -> serveSse(s, out)
                method == "POST" && path == "/mcp" -> {
                    val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 512_000) ?: 0
                    val body = readExactBytes(input, contentLength).toString(StandardCharsets.UTF_8)
                    handleMcpPost(out, body)
                }
                method == "GET" && path == "/health" -> {
                    writeJson(out, 200, "OK", JSONObject().put("status", "ok").put("server", McpProtocol.SERVER_NAME))
                }
                else -> writeJson(out, 404, "Not Found", JSONObject().put("error", "Not found"))
            }
        }
    }

    private fun serveSse(socket: Socket, out: OutputStream) {
        socket.soTimeout = 0
        val port = OpenDeepXApp.instance.prefs.mcpServerPort
        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\nConnection: keep-alive\r\n\r\nevent: endpoint\ndata: http://127.0.0.1:$port/mcp\n\n"
        out.write(hdr.toByteArray(StandardCharsets.UTF_8))
        out.flush()
        try {
            while (scope.isActive && !socket.isClosed) {
                Thread.sleep(15_000L)
                out.write(": ping\n\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        } catch (_: Exception) { }
    }

    private fun handleMcpPost(out: OutputStream, rawBody: String) {
        val req = try {
            McpProtocol.parseRequest(rawBody)
        } catch (e: Exception) {
            writeJson(out, 400, "Bad Request", McpProtocol.errorResponse(null, -32700, "Parse error: ${e.message}"))
            return
        }

        if (req.isNotification) {
            out.write("HTTP/1.1 202 Accepted\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            out.flush()
            return
        }

        val response = when (req.method) {
            "initialize" -> {
                val ver = req.params.optString("protocolVersion", McpProtocol.DEFAULT_PROTOCOL_VERSION)
                AgentStateHub.addMcpLog("initialize", "Allowed", "Protocol $ver")
                McpProtocol.okResponse(req.id, McpProtocol.initializeResult(ver))
            }
            "ping" -> McpProtocol.okResponse(req.id, JSONObject())
            "tools/list" -> {
                AgentStateHub.addMcpLog("tools/list", "Allowed", "Listed 19 tools")
                McpProtocol.okResponse(req.id, McpProtocol.toolsListResult())
            }
            "tools/call" -> {
                val name = req.params.optString("name", "")
                val args = req.params.optJSONObject("arguments") ?: JSONObject()
                McpProtocol.okResponse(req.id, dispatchTool(name, args))
            }
            "resources/list" -> McpProtocol.okResponse(req.id, McpProtocol.resourcesListResult())
            "resources/read" -> {
                val uri = req.params.optString("uri", "")
                when (uri) {
                    McpProtocol.SCREEN_RESOURCE_URI -> {
                        val (blocked, text) = readScreenSafe()
                        AgentStateHub.addMcpLog("resources/read", if (blocked) "Blocked" else "Allowed", uri)
                        if (blocked) McpProtocol.errorResponse(req.id, -32001, text)
                        else McpProtocol.okResponse(req.id, McpProtocol.resourceReadResult(uri, text))
                    }
                    McpProtocol.STATS_RESOURCE_URI -> {
                        val stats = buildTokenStatsJson().toString()
                        McpProtocol.okResponse(req.id, McpProtocol.resourceReadResult(uri, stats, "application/json"))
                    }
                    McpProtocol.TELEMETRY_RESOURCE_URI -> {
                        val s = DeviceTelemetry.read(this)
                        val json = JSONObject()
                            .put("clock", s.clockText)
                            .put("batteryPct", s.batteryPct)
                            .put("charging", s.charging)
                            .put("network", s.network)
                            .put("foregroundPkg", s.foregroundPkg)
                            .put("mcpOnline", s.mcpOnline)
                            .toString()
                        McpProtocol.okResponse(req.id, McpProtocol.resourceReadResult(uri, json, "application/json"))
                    }
                    else -> McpProtocol.errorResponse(req.id, -32002, "Unknown resource: $uri")
                }
            }
            else -> McpProtocol.errorResponse(req.id, -32601, "Method not found: ${req.method}")
        }
        writeJson(out, 200, "OK", response)
    }

    private fun dispatchTool(name: String, args: JSONObject): JSONObject {
        return when (name) {
            "agent_status" -> {
                val accReady = OpenDeepXAccessibilityService.instance != null
                val status = JSONObject().apply {
                    put("mcpRunning", AgentStateHub.mcpRunning.value)
                    put("accessibilityReady", accReady)
                    put("pausedForBanking", AgentStateHub.pausedForBanking.value)
                    put("autoPausedBankPkg", AgentStateHub.autoPausedBankPkg.value ?: JSONObject.NULL)
                    put("stopKillSwitch", AgentStateHub.stopKillSwitch.value)
                    put("foregroundPackage", AgentStateHub.lastForegroundPkg.value)
                    put("visualMode", AgentVisualHub.state.value.mode.name)
                }
                AgentStateHub.addMcpLog(name, "Allowed", "acc=$accReady")
                McpProtocol.toolTextResult(status.toString(), isError = false)
            }
            "token_stats" -> {
                val s = buildTokenStatsJson().toString()
                AgentStateHub.addMcpLog(name, "Allowed", "Stats returned")
                McpProtocol.toolTextResult(s, isError = false)
            }
            "device_telemetry" -> {
                val s = DeviceTelemetry.read(this)
                val json = JSONObject()
                    .put("clock", s.clockText)
                    .put("batteryPct", s.batteryPct)
                    .put("charging", s.charging)
                    .put("network", s.network)
                    .put("foregroundPkg", s.foregroundPkg)
                    .put("mcpOnline", s.mcpOnline)
                    .toString()
                AgentStateHub.addMcpLog(name, "Allowed", "bat=${s.batteryPct}% net=${s.network}")
                McpProtocol.toolTextResult(json, isError = false)
            }
            "pause_agent" -> {
                AgentStateHub.setPausedForBanking(true)
                AgentVisualHub.setMode(AgentVisualMode.PAUSED_BANKING, "pause_agent")
                AgentStateHub.addMcpLog(name, "Allowed", "Paused")
                McpProtocol.toolTextResult("Agent paused.", isError = false)
            }
            "resume_agent" -> {
                AgentStateHub.setStopKillSwitch(false)
                AgentStateHub.setPausedForBanking(false)
                AgentVisualHub.setMode(AgentVisualMode.IDLE)
                AgentStateHub.addMcpLog(name, "Allowed", "Resumed")
                McpProtocol.toolTextResult("Agent resumed.", isError = false)
            }
            "hud_notify" -> {
                val msg = args.optString("message", "MCP update").take(80)
                AgentStateHub.setHud(VoiceHudState.SPEAKING, msg)
                AgentVisualHub.setMode(AgentVisualMode.SPEAKING, "hud_notify")
                AgentStateHub.addMcpLog(name, "Allowed", msg)
                McpProtocol.toolTextResult("HUD updated: $msg", isError = false)
            }
            "visual_set_mode" -> {
                val modeStr = args.optString("mode", "idle").uppercase()
                val toolLabel = args.optString("tool", "mcp")
                val mode = runCatching { AgentVisualMode.valueOf(modeStr) }.getOrDefault(AgentVisualMode.IDLE)
                AgentVisualHub.setMode(mode, toolLabel)
                AgentStateHub.addMcpLog(name, "Allowed", "mode=${mode.name}")
                McpProtocol.toolTextResult("Visual mode set to ${mode.name}", isError = false)
            }
            "screen_read" -> {
                AgentVisualHub.setMode(AgentVisualMode.ACTING, "screen_read")
                val (blocked, text) = readScreenSafe()
                if (!blocked) AgentVisualHub.setMode(AgentVisualMode.IDLE)
                AgentStateHub.addMcpLog(name, if (blocked) "Blocked" else "Allowed", if (blocked) text else "Snapshot returned")
                McpProtocol.toolTextResult(text, isError = blocked)
            }
            "screen_verify_state" -> {
                val svc = OpenDeepXAccessibilityService.instance
                    ?: return McpProtocol.toolTextResult("Accessibility service not active.", isError = true)
                val snap = svc.captureCompactSnapshot()
                val expected = if (args.has("expected_hash")) args.optInt("expected_hash") else null
                val out = JSONObject().apply {
                    put("package", snap.packageName)
                    put("stateHash", snap.stateHash)
                    put("listContinues", snap.listContinues)
                    if (expected != null) put("changed", snap.stateHash != expected)
                }
                AgentStateHub.addMcpLog(name, "Allowed", "hash=${snap.stateHash}")
                McpProtocol.toolTextResult(out.toString(), isError = false)
            }
            "screen_tap" -> {
                val mapped = if (args.has("id")) "tap_node" else "screen_tap"
                dispatchActionResult(name, mapped, args)
            }
            else -> dispatchActionResult(name, name, args)
        }
    }

    private fun dispatchActionResult(logName: String, actionName: String, args: JSONObject): JSONObject {
        val res = ActionDispatcher.executeAction(applicationContext, actionName, args)
        val safeNote = if (actionName == "screen_type") "Typed text [redacted]" else res.message
        val statusLabel = when {
            res.blocked -> "Blocked"
            res.needsConfirmation -> "Needs Confirm"
            res.ok -> "Allowed"
            else -> "Error"
        }
        AgentStateHub.addMcpLog(logName, statusLabel, safeNote)
        return McpProtocol.toolTextResult(
            if (res.needsConfirmation) "confirmation_required: ${res.message}" else res.message,
            isError = !res.ok
        )
    }

    private fun buildTokenStatsJson(): JSONObject {
        val v = AgentVisualHub.state.value
        val prefs = OpenDeepXApp.instance.prefs
        return JSONObject().apply {
            put("inputTokensEst", v.sessionInputTokens)
            put("outputTokensEst", v.sessionOutputTokens)
            put("totalTokensEst", v.sessionInputTokens + v.sessionOutputTokens)
            put("tokenSaverMode", prefs.tokenSaverMode)
            put("tokenBudgetChars", prefs.tokenBudgetChars)
        }
    }

    private fun readScreenSafe(): Pair<Boolean, String> {
        val gate = ActionDispatcher.checkGate()
        if (gate != null) return true to gate.message
        val svc = OpenDeepXAccessibilityService.instance
            ?: return true to "Accessibility service is not enabled."
        val snap = svc.captureCompactSnapshot()
        if (snap.isBanking || (OpenDeepXApp.instance.prefs.bankAutoPauseEnabled && SafetyGuard.isBankingPackage(snap.packageName))) {
            return true to SafetyGuard.BlockReason.BANKING_APP.message
        }
        if (snap.hasPasswordField) return true to SafetyGuard.BlockReason.PASSWORD_FIELD.message
        val payload = JSONObject().apply {
            put("package", snap.packageName)
            put("stateHash", snap.stateHash)
            put("listContinues", snap.listContinues)
            put("text", snap.compactText)
            put("elements", snap.elementsJson)
        }
        return false to payload.toString()
    }

    private fun writeJson(out: OutputStream, code: Int, reason: String, json: JSONObject) {
        val body = json.toString().toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
            .toByteArray(StandardCharsets.US_ASCII)
        out.write(header)
        out.write(body)
        out.flush()
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val buf = ByteArrayOutputStream()
        var state = 0
        while (buf.size() < 16_384) {
            val b = input.read()
            if (b == -1) return null
            buf.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return buf.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return null
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(data, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) data else data.copyOf(offset)
    }

    private fun buildNotification(text: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 20, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 21, Intent(this, McpServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, OpenDeepXApp.CHANNEL_MCP)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("OpenDeepX MCP Server")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    override fun onDestroy() {
        AgentStateHub.setMcpRunning(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 4201
        const val ACTION_STOP = "com.naimish.opendeepx.mcp.STOP"
    }
}
