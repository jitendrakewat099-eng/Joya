# AGENTS.md — Joya Voice Assistant (Android / Kotlin / Jetpack Compose)

## What this app is
**Joya** (`com.Lia.assistant`) is a 24/7 native Android AI voice & chat companion built with Kotlin and Jetpack Compose.
It combines:
- Real-time bi-directional PCM16 audio streaming over WebSocket to the **Gemini Live API** (`models/gemini-live-1` primary with resilient failover to `gemini-live-duplex-1`, `gemini-4-live`, `gemini-2.5-flash-native-audio-preview-12-2025`, and `gemini-3.1-flash-live-preview`).
- Direct **Gemini REST & Streaming** (`GeminiTextClient` / `WebsiteForgeClient`) for typed chat, deep research, and Website Forge using the user's Gemini API key stored locally in Settings.
- Dual build flavors: `direct` (full device automation via Accessibility & NotificationListener) and `play` (Google Play policy-compliant edition).
- **Important naming rule:** Keep the app name **`Joya`** in `metadata.json` and `app/src/main/res/values/strings.xml`.

## Key Files
- `app/src/main/java/com/Lia/assistant/MainActivity.kt` — App entry point, splash/lock overlays, wake standby resume, and Compose root.
- `app/src/main/java/com/Lia/assistant/voice/GeminiLiveClient.kt` — Gemini Live WebSocket client, PCM16 streaming, cooldown-aware multi-model failover.
- `app/src/main/java/com/Lia/assistant/voice/LiveAudioIO.kt` — Thread-safe `AudioRecord` / `AudioTrack` PCM16 engine with `VOICE_COMMUNICATION`, hardware AEC/NS/AGC, speakerphone routing, and 300ms barge-in echo gate.
- `app/src/main/java/com/Lia/assistant/voice/VoiceSessionManager.kt` — Live session lifecycle, reconnect logic, tool dispatch, and mode/memory prompt wiring.
- `app/src/main/java/com/Lia/assistant/voice/VoiceForegroundService.kt` — Persistent 24/7 foreground service & notification.
- `app/src/main/java/com/Lia/assistant/voice/WakeWordMatcher.kt` — Local wake-phrase matching (`"हे जोया"`, `"Hey Joya"`, `"Hey Zoya"`, `"Zoya"`).
- `app/src/main/java/com/Lia/assistant/action/DeviceControlHelper.kt` — Torch (`CameraManager.setTorchMode`), battery (`ACTION_BATTERY_CHANGED` sticky intent with AC/USB/wireless), and volume (`STREAM_MUSIC` + `STREAM_VOICE_CALL`).
- `app/src/main/java/com/Lia/assistant/action/ToolExecutionEngine.kt` — Native tools (`open_app`, `search_and_call_contact`, `send_whatsapp_message`, `send_gmail`) with runtime permission guardrails.
- `app/src/main/java/com/Lia/assistant/core/LayeredMemoryStore.kt` — L1 rolling short-term context & L2 DMAE Worldbook with keyword/priority lifecycle updates.
- `app/src/main/java/com/Lia/assistant/core/LongTermMemoryStore.kt` — Local persistent long-term memory bank.
- `app/src/main/java/com/Lia/assistant/core/JoyaOperationalMode.kt` — `Chat` (strict no-tools), `Work`, `Code` (confirm-first), and `Learn` (`[[links]]` + quizzes) modes.
- `app/src/main/java/com/Lia/assistant/data/NovaPreferences.kt` — Local preferences store (auto-read notifications defaults to `false`).
- `app/src/main/java/com/Lia/assistant/ui/screens/home/HomeScreen.kt` — Outer/front screen displaying the glowing owner portrait hero orb and live controls.
- `app/src/main/java/com/Lia/assistant/ui/screens/voice/VoiceScreen.kt` — Fullscreen dark voice stage with animated orb and waveform visualizer.
- `app/src/main/java/com/Lia/assistant/ui/screens/chat/ChatScreen.kt` — Mode-aware chat screen wired directly to `GeminiTextClient`.
- `app/src/main/java/com/Lia/assistant/ui/screens/onboarding/OnboardingScreen.kt` — First-run onboarding including live Permissions Onboarding (`RECORD_AUDIO`, `READ_CONTACTS`, `CALL_PHONE`, `POST_NOTIFICATIONS`).

## Build & Test Command
```bash
./gradlew assembleDirectDebug assemblePlayDebug testDirectDebugUnitTest testPlayDebugUnitTest --no-configuration-cache
```

## APK Output Locations
- Direct Debug APK: `app/build/outputs/apk/direct/debug/`
- Play Debug APK: `app/build/outputs/apk/play/debug/`

## Project Rules
1. Always build and pass unit tests for **both** `direct` and `play` flavors after code changes.
2. Bump `versionName` carefully only when cutting a release build.
3. **Never** hardcode or log API keys, secrets, or tokens in code, Gradle files, or logs.
4. Do not modify `debug.keystore`, `debug.keystore.base64`, or `signingConfigs` in `app/build.gradle.kts`.
5. Keep `AUTO_READ_ALL_NOTIFICATIONS` default `false` — never auto-read incoming messages aloud unless explicitly enabled by the user.
6. Keep the app name **`Joya`** in both `metadata.json` and `app/src/main/res/values/strings.xml`.
