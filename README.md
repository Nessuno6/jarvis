# Jarvis

A privacy-first personal Android assistant built with the **Samsung One UI 9** design system, powered by your own **Google Gemini API key** (modern Interactions API with `store=false`), and deeply linked with your entire personal app ecosystem.

## Key Features

- **Strict Privacy Firewall (`JarvisPrivacyEngine`)**:
  - **3 Privacy Modes**: *On-device only*, *Private hybrid* (default), and *Scoped cloud* — with automatic policy syncing from **System Intelligence**.
  - **Default-Deny Per-Source Cloud Gates**: Calendar, Notifications, Contacts, Photos/Files, and Paired Devices stay strictly on-device unless explicitly enabled per source.
  - **On-Device Query Scoping & Date Narrowing**: Extracts exact date windows and keywords locally before querying — never dumps entire calendars, inboxes, or contacts.
  - **On-Device PII Redaction**: Strips emails, phone numbers, IBANs, 12–20 digit card/secret numbers, and local storage paths before any cloud request.
  - **Inspect & Confirm Before Cloud Send**: Optional modal showing the exact redacted prompt, target Gemini model, `store=false` guarantee, and attached sources before transmitting to Google (with one-tap "On-device instead").
  - **History Isolation & Ephemeral Private Sessions**: On-device private turns never leak into subsequent cloud conversation history; Private Sessions enforce `FLAG_SECURE`, store zero messages to disk, and support optional Biometric App Lock + one-tap Wipe All Data.
- **Google Gemini API Vault & System Intelligence Broker**:
  - Store one or multiple Google Gemini API keys encrypted at rest with **Android Keystore AES-256-GCM** (excluded from Android cloud backup and device transfer), with round-robin failover and live key verification.
  - Calls the modern Google Gemini **Interactions API** (`POST /v1/interactions`) with `"store": false` using current models (`gemini-helium`, `gemini-4-neon`, `gemini-4-carbon`, `gemini-3.5-flash-lite`, `gemma-4-31b-it`) and configurable thinking levels.
  - Or route cloud calls through **System Intelligence**'s central key vault without storing raw keys in Jarvis.
- **Linked With All Your Ecosystem Apps**:
  - **System Intelligence** (`com.nessuno6.systemintelligence`): Zero-Trust `ACCESS_INDEXED_FILES` bridge for hybrid semantic search, on-device AI (`Gemini Nano` / `Qwen 3.5`), BES charging peer offload, Whisper transcription, Actions queue, and connected Spotify/YouTube media picks.
  - **Better Ecosystem Services** (`com.deangelis.betterecosystemservices`): Live paired device battery levels & charging status across your Galaxy devices and Windows PC.
  - **My Collection** (`com.nessuno6.mycollection`) & **Save to Collection**: One-tap Save to My Collection from any Jarvis response, plus direct launch and Voice Overlay shortcut.
  - **NowBrief** (`com.kakao.taxi`): Direct deep-link (`com.kakao.taxi.OPEN_BRIEF`) to Today's Brief.
  - **Spotlight**, **Photo Guesser**, **OpenNudge**, **ChromaRef**, plus safe confirmation-first Android/Samsung action chips (Open App, Calendar Event, Alarm/Timer, Samsung Notes, Maps, Spotify, Call, Email, Copy).
- **One UI 9 Adaptive Design (Android 17 / API 37 Resizable)**:
  - Full-bleed edge-to-edge UI, Haze frosted glass floating bottom pill (phone) transforming into a left navigation drawer/rail and split panes on landscape, foldables, tablets, and DeX, true-black dark mode, 120Hz high refresh rate, and One UI icons.

## Build & Test

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

## License

This project is licensed under the **MIT License** — Copyright (c) 2026 IlDea (github.com/Nessuno6). See [LICENSE](LICENSE) for full terms.

Third-party licenses (`oneui-icons`, Haze, AndroidX) are listed in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
