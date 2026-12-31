# OpenDeepX VI — Master Edition (`v6.0.0-master`)

100% pure-Kotlin Android autonomous AI cockpit, full-duplex Gemini Live voice assistant, holographic overlay cursor, and loopback MCP server for Vivo Y35 / Android 8.0–15.

- Zero `.java`, Python, Node.js, or bundled audio/video assets
- Zero emojis in UI, logs, notifications, or defaults
- Built via GitHub Actions (`.github/workflows/build-apk.yml`) -> `app-debug.apk`

## Core Systems

| Module | File | What It Does |
| --- | --- | --- |
| Holographic Cursor Overlay | `accessibility/ActionCursorOverlay.kt` | Non-touchable full-screen cyan reticle, rotating corner brackets, ripple ring, and vector swipe/drag/scroll trails over any app during hands-free control |
| Autonomous Tool Loop | `ai/AgentExecutor.kt` | Multi-step phone control loop (`1..8` configurable steps) across all 5 providers with history window, SafetyGuard gates, confirmations, live progress pill, and Stop abort |
| Offline Command Engine | `ai/LocalCommandEngine.kt` | Zero-token instant local execution for app launches, nav, scroll, volume %, brightness %, battery/time/status, banking pause, emergency stop, and Jarvis Mode |
| Atomic Local Store | `data/LocalStore.kt` | Crash-safe temp+rename JSON persistence for chat messages, session history, custom routines, and redacted Diagnostics JSON export (never leaks keys/tokens) |
| Gemini Live PCM + Tools | `voice/LiveVoiceService.kt` | Full-duplex `AudioTrack` (`24kHz` default / MIME-parsed) + `16kHz` `AudioRecord` (AEC + NS), barge-in, WS diagnostics, and native `functionDeclarations` tool calling |
| Wake Word Handoff | `voice/WakeWordService.kt` | Background wake listener that yields the mic cleanly to `LiveVoiceService` to avoid Android 13/14 contention |
| Floating Waveform Pill | `voice/FloatingHudManager.kt` | Draggable obsidian glass overlay pill with live audio-reactive 5-bar waveform, tap-to-open cockpit, and STOP button |
| Jarvis Cinema HUD | `ui/JarvisCinemaHud.kt` | Full-screen radial stage, rotating arc-reactor precision tick ring, live clock/battery/network/WS telemetry, fading captions, Orb/Holo swap, and swipe-up exit |
| Procedural Sci-Fi SFX | `ui/audio/JarvisSfx.kt` | Pure-Kotlin synthesized `AudioTrack` micro-SFX (toggleable + volume slider, auto-muted during Banking Pause) |
| 3D Heroes | `ui/visual/Fireball3D.kt`, `HoloFigure3D.kt` | Fibonacci plasma fireball and blinking/talking armored holo figure driven by real audio RMS and screen action coordinates |
| MCP Server | `mcp/McpServerService.kt`, `McpProtocol.kt` | Loopback `127.0.0.1:8765` Bearer-authenticated MCP server exposing **19 tools + 3 resources** (`device_telemetry`, `opendeepx://device/telemetry`) |

## Build & Download

Push to `main` triggers `.github/workflows/build-apk.yml`, which verifies zero `.java` files, builds `app-debug.apk` on JDK 17 / Gradle 8.10.2, uploads the artifact, and publishes the GitHub Release.

- Latest Release: `https://github.com/naimish-dev7/open-deepx/releases/tag/v6.0.0-master`
- Direct APK: `https://github.com/naimish-dev7/open-deepx/releases/download/v6.0.0-master/app-debug.apk`

## Safety Defaults

- Banking / UPI auto-pause & password field redaction (`SafetyGuard.kt`)
- User approval dialogs before Send, Delete, or Payment actions
- Strict loopback-only MCP server (`127.0.0.1`) with random Bearer token stored in `EncryptedSharedPreferences`
- Diagnostics export strictly redacts all API keys, Bearer tokens, and screen text
