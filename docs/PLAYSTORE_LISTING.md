# Lia AI — Google Play Store Listing & Compliance Guide

## Artifact to Upload
- Build variant: **`playRelease`** App Bundle (`.aab`)
- Command: `./gradlew bundlePlayRelease`
- Never upload the `direct` flavor to Google Play.

## Store Listing Copy
- **App Title:** Lia AI
- **Short Description:** Voice-first AI companion in Hindi, Hinglish, and English with 3D Website Forge.
- **Full Description:**
  Lia AI is a calm, real-time voice companion designed for everyday conversations in Hindi, Hinglish, and English. Pick from 10 distinct personalities, rename your assistant, chat via text or full-duplex voice powered by your own Gemini API key, open apps, call contacts, draft messages safely in your messaging apps, and create live 3D websites with Website Forge.

  In the Google Play edition, Lia never uses AccessibilityService, never reads your screen, and never sends SMS or social posts automatically — you always stay in control and tap Send yourself.

## Data Safety Answers
- **Data collected by developer:** None (no developer backend or telemetry in the Play flavor).
- **API key storage:** Stored locally in private `SharedPreferences` on the user's device; sent directly over HTTPS/WSS to Google's Gemini API.
- **Audio / transcripts:** Streamed directly between the user's device and Google's Gemini API during active voice sessions; never logged.
- **Data encrypted in transit:** Yes (TLS / HTTPS / WSS only; `usesCleartextTraffic="false"`).
- **Data deletion:** Users can clear history, remove their API key, or uninstall the app to wipe all local data.

## Permission Justifications
1. **`FOREGROUND_SERVICE_MICROPHONE` / `RECORD_AUDIO`:** Required solely while the user starts an active live voice conversation, accompanied by a persistent ongoing notification with a one-tap **Stop** button.
2. **`READ_CONTACTS`:** Used on demand when the user asks to call or draft a message to a contact by name.
3. **`CALL_PHONE`:** Optional; places a phone call directly when granted, otherwise gracefully falls back to `ACTION_DIAL`.
4. **`POST_NOTIFICATIONS`:** Shows active voice session controls and alerts when a Website Forge build finishes while the screen is backgrounded.
5. **No `SEND_SMS`, No `QUERY_ALL_PACKAGES`, No `SYSTEM_ALERT_WINDOW`, No `BIND_ACCESSIBILITY_SERVICE`.**

## Pre-Submission Checklist
- [ ] Run `./gradlew testDirectDebugUnitTest testPlayDebugUnitTest`
- [ ] Run `./gradlew assembleDirectDebug assemblePlayDebug`
- [ ] Configure release keystore via `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` (or git-ignored `keystore.properties`)
- [ ] Verify no API keys, `.jks`, or `google-services.json` files exist in git history
- [ ] Smoke-test live voice session, barge-in, reconnect, chat, and Website Forge on a physical Android device
- [ ] Confirm Play AAB manifest contains no AccessibilityService or restricted permissions
