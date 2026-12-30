# Third-Party Notices

OpenDeepX is an original pure-Kotlin Android application created by Naimish (`naimish.dev`). It adapts architectural ideas and patterns from the following open-source repositories (inspected read-only):

## 1. joungminsung/OpenPhoneUse
- **Repository**: https://github.com/joungminsung/OpenPhoneUse
- **License**: MIT License
- **Copyright**: `Copyright (c) 2026 joungminsung`
- **Inspected Kotlin Source Files & Adapted Patterns**:
  - `app/src/main/java/com/phoneuse/screen/TreeCompressor.kt` — compact indexed UI snapshot (`[id] class "label" (cx, cy)`), truncated vs full label separation, and `listContinues` scrolling hint.
  - `app/src/main/java/com/phoneuse/service/AccessibilityTreeReader.kt` — keyboard window skipping (`TYPE_INPUT_METHOD`), own-package filtering, bounded read budgets, and visibility checks.
  - `app/src/main/java/com/phoneuse/service/AccessibilityDeviceController.kt` — gesture dispatch (`tap`, `longPress`, `swipe`/`drag`, middle-60% scroll), `ACTION_SET_TEXT` with refresh/focus fallback and `ACTION_IME_ENTER` submit, `globalAction` (`BACK`, `HOME`, `RECENTS`, `NOTIFICATIONS`, `QUICK_SETTINGS`), `takeScreenshot` (API 30+), and post-action screen-hash settle verification.
  - `app/src/main/java/com/phoneuse/agent/ModelRetry.kt` — HTTP `429`/`5xx` exponential backoff with jitter and non-retryable usage-cap/4xx classification.
  - `app/src/main/java/com/phoneuse/agent/ConfirmPolicyGate.kt` — risk-category confirmation gate (`SEND`, `DELETE`, `MONEY`/`PAYMENT`, `SECURITY`).

## 2. OpenUltron (`naimish-dev7/OpenUltron` fork of `codeWithNitish01/OpenUltron`)
- **Repository**: https://github.com/naimish-dev7/OpenUltron (upstream: https://github.com/codeWithNitish01/OpenUltron, derivative of `open-jarvis/OpenJarvis`)
- **License**: Apache License, Version 2.0 (`Copyright 2026 Nitish`; OpenJarvis Copyright The OpenJarvis Authors and contributors)
- **Inspiration**: Dark cockpit / HUD aesthetics, status pill hierarchy, and floating overlay ergonomics. No source files were copied directly.

## 3. Android & Kotlin Open-Source Libraries
- AndroidX / Jetpack Compose / Material 3 / Security-Crypto — Apache License 2.0
- Kotlinx Coroutines — Apache License 2.0
- OkHttp 4 (`com.squareup.okhttp3:okhttp`) — Apache License 2.0
