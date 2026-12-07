# Lia AI — Google Play Store Listing & Release Checklist

## Build Command (Play Edition)
```bash
gradle bundlePlayRelease
```
- **Output**: `app/build/outputs/bundle/playRelease/app-play-release.aab`
- **Signing**: Supply a root `keystore.properties` (git-ignored) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, or set `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`.

---

## Store Listing Metadata

- **App Name** (<= 30 chars): `Lia AI`
- **Short Description** (<= 80 chars):
  `Real-time bilingual voice companion, chat, and interactive 3D Website Forge.`
- **Full Description**:
  Lia AI is a warm, real-time conversational voice and chat companion powered by your own Gemini API key.

  Highlights:
  - **Real-Time Voice Mode**: Low-latency, full-duplex spoken conversations with natural turn-taking, echo protection, and 10 switchable personalities (Calm, Cheerful, Witty, Focused, Coach, Bestie, Professor, Storyteller, Coder, or Default).
  - **Bilingual Hindi, Hinglish & English**: Automatic language adaptation or explicit language preference.
  - **Typed Chat & Local History**: Fast streaming text replies, spoken playback, and searchable on-device history.
  - **Website Forge**: Ask Lia to design and build an interactive single-file website right on your phone, watch it assemble live in a 3D reactor scene, and preview, edit, or share the generated HTML.
  - **Privacy First**: Your Gemini API key and conversation history stay on your device.

---

## Play Edition Compliance Summary
- **No AccessibilityService**: Accessibility APIs, screen reading, and UI automation are excluded from the `play` build flavor.
- **No `SYSTEM_ALERT_WINDOW`**: Edge glow uses an in-app Compose overlay window (`Dialog`).
- **No `QUERY_ALL_PACKAGES`**: App launching uses standard package launcher intents.
- **No `SEND_SMS`**: Messaging prepares drafts via `ACTION_SENDTO` (`smsto:`) without automated SMS permissions.
- **No External Licensing Gate**: Access key licensing code paths are compiled out of the `play` flavor.

---

## Permissions & Justifications (Play Console)
1. **`RECORD_AUDIO` + `FOREGROUND_SERVICE_MICROPHONE`**: Required when the user explicitly starts a live voice session so Lia can listen even when switching briefly between screens.
2. **`READ_CONTACTS`** (optional, runtime): Used only when the user asks to call or draft a message to a named contact.
3. **`CALL_PHONE`** (optional, runtime): Used only when placing a call on the user's explicit request; gracefully falls back to `ACTION_DIAL` if denied.
4. **`POST_NOTIFICATIONS`** (optional, runtime Android 13+): Displays the ongoing voice session control notification and notifies when a background Website Forge build finishes.
5. **`INTERNET`**: Connects directly to Google's Gemini API using the user's configured key.

---

## Data Safety Declaration Notes
- **Data collected by developer**: None. No developer backend receives user prompts, audio, contacts, or generated HTML.
- **Third-party transmission**: Audio and text prompts are sent directly from the device to the Gemini API over TLS using the user's own API key.
- **On-device storage**: API key (`nova_prefs`), assistant preferences (`assistant_settings` DataStore), local conversation JSON, and generated HTML files in app-private `filesDir/Websites`.
