# OpenDeepX

Standalone **100% Kotlin** Android AI agent cockpit for **Vivo Y35** (Android 11+, no root, no PC, no ADB/Shizuku) combining:
- **iOS 26 Liquid Glass UI** — translucent layered obsidian surfaces, top specular gloss rims, drifting ambient aurora glow pools, and draggable **Liquid Glass Tab Slider** (`Chat / History / Saved / Settings`)
- **Always-On Jarvis Wake-Word (`WakeWordService.kt`)** — works across **other apps** (`"Wake up daddy's home"`, `"Hey Jarvis"`, `"Jarvis"`, plus editable custom phrases). Pops up the glowing floating HUD orb, fires haptic + chime + built-in TTS greeting, runs inline commands (`open youtube`, `scroll down`, `go home`, `go back`, `recents`, `pause banking`), or starts hands-free Live Voice. Auto-pauses on Banking/UPI apps.
- **Liquid Glass Master Phone Control Deck** — live Media Volume, Screen Brightness (with safe `WRITE_SETTINGS` shortcut), Gesture/Scroll Pace, Wake Listen Pace, Glass Glow/Frost, Reactor Orb Scale, Live Voice Speed, and Screen Token Budget sliders + 8 instant hardware/system action chips
- **OpenPhoneUse-inspired** model-picker sheet, step accordion, preset routines, and 5-provider "Connect an AI" screen (masked keys + live **Test Active Key**)
- **Strict Safety Guardrails**: aggressive token trimming, persistent STOP kill-switch, send/delete/payment confirmation modal, password field & UPI/banking auto-pause, and quick "Bank" toggle
- **Full Pure-Kotlin MCP Server & Client** (`McpProtocol.kt`, `McpServerService.kt`, `McpClient.kt`) connectable directly to `agy` CLI over loopback HTTP (`127.0.0.1`)

## Latest Release
Download the installable APK directly from [GitHub Releases](https://github.com/naimish-dev7/open-deepx/releases/latest).

## Pure Kotlin Architecture
- Zero `.java`, `.py`, `.js`, or Node.js bridge files
- Package: `com.naimish.opendeepx` (installs cleanly side-by-side with `com.naimish.sixeyes`)
- Gradle Kotlin DSL (`*.gradle.kts`), JDK 17, Compose BOM `2024.10.01`, OkHttp `4.12.0`, EncryptedSharedPreferences with safe fallback
- Compiled via GitHub Actions (`.github/workflows/build-apk.yml`) — downloads as `app-debug.apk` artifact

## Connecting `agy` CLI to OpenDeepX MCP Server
Verified `agy mcp add` format (Streamable HTTP natively supported):

```bash
agy mcp add --type http --header "Authorization: Bearer <YOUR_TOKEN>" open-deepx http://127.0.0.1:8765/mcp
```

> Copy your exact randomly generated Bearer token from **Settings → MCP / Connect to agy** inside OpenDeepX. The server binds **strictly to `127.0.0.1`** and returns `HTTP 401` for any missing or invalid Bearer token.

### Termux Curl Smoke Test
```bash
# 1. Initialize MCP session
curl -sS -X POST http://127.0.0.1:8765/mcp \
  -H "Authorization: Bearer <YOUR_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"curl-test","version":"1.0"}}}'

# 2. List exposed tools
curl -sS -X POST http://127.0.0.1:8765/mcp \
  -H "Authorization: Bearer <YOUR_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}'
```

## License
MIT License — see [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
