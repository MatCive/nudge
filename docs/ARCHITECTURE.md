# Architecture

High-level view of Ipazia. This document grows phase by phase.

## Pieces

```
┌──────────────────────── Android device ────────────────────────┐
│  Ipazia app (Kotlin, Jetpack Compose)                           │
│   ├─ Floating bubble over other apps            (phase 1)       │
│   ├─ Screen capture and crop                    (phase 2)       │
│   ├─ Chat with the tutor, Markdown + formulas   (phase 3)       │
│   ├─ Voice (speech-to-text, text-to-speech)                     │
│   ├─ Parent setup protected by PIN (age, school, rules)         │
│   └─ Local history                                              │
└───────────────────────────────┬─────────────────────────────────┘
                                │ HTTPS
                     ┌──────────▼──────────┐
                     │  proxy/ (Cloudflare │   holds the API key,
                     │  Worker, TypeScript)│   limits, provider choice
                     └──────────┬──────────┘
                                │
                     ┌──────────▼──────────┐
                     │  AI provider        │   Claude first,
                     │  (Anthropic API…)   │   others pluggable
                     └─────────────────────┘
```

## Repository layout

| Path | What it holds |
| --- | --- |
| `app/` | Android app module |
| `proxy/` | Backend proxy (Cloudflare Worker) |
| `docs/` | Architecture notes and the testing guide |
| `.github/workflows/` | CI: lint, unit tests, debug APK; publishing releases |

## Floating button (phase 1)

| Class | Role |
| --- | --- |
| `overlay/OverlayService` | Foreground service (type `specialUse`) that owns the overlay windows: the bubble and its panel. Notification with Show/Stop actions. |
| `overlay/StudySession` | Starts/stops the service and exposes its state (`STOPPED`, `VISIBLE`, `HIDDEN`) as a `StateFlow` for the UI. |
| `overlay/BubbleGeometry` | Pure maths for snapping to the nearest edge; unit-tested. |
| `overlay/BubblePrefs` | Remembers the bubble's side and vertical fraction, so its place survives rotation and restarts. |
| `overlay/OverlayPermission` | "Display over other apps" check and settings intent. |

The overlay uses classic Android views (not Compose), which need no lifecycle owner inside a
service. On Android 12+ it draws through a window context, which reports the right screen size
after rotation.

## Screen capture (phase 2)

| Class | Role |
| --- | --- |
| `capture/ScreenCapturer` | One `MediaProjection` per study session: a virtual display mirrors the screen (or the single app the student chose) into an `ImageReader` that always holds the latest frame. Handles rotation (resize, never a second virtual display) and the end of sharing (status bar chip, screen lock). |
| `capture/ProjectionConsentActivity` | Invisible activity in its own task that shows Android's screen-sharing dialog and passes the answer to `OverlayService`. |
| `capture/CapturePreviewActivity` + `ui/CapturePreviewScreen` | Preview with a crop rectangle; "Use this" shows exactly the image the tutor will get. |
| `capture/CaptureStore` | In-memory state shared by the service and the preview (capture, crop, stage, preview open); prepares the JPEG in `cache/captures/capture.jpg`. |
| `capture/CropRect`, `ImageSizing`, `BlankDetector` | Pure, unit-tested logic: crop maths, scaling to max 1568 px (JPEG 85), recognising black captures from apps that block screenshots. |

Flow: *Start studying* → consent dialog (once) → tap the button → button turns invisible →
latest frame copied → black? message : preview → crop → final image. `OverlayService` adds the
`mediaProjection` foreground type only while a capture session exists. If the student refused
or sharing stopped, the next tap asks again.

## Chat tutor (phase 3)

```
bubble tap → capture → preview → "Ask the tutor"
   → ChatActivity (ChatStore) ──POST /v1/tutor (JSON: turns, base64 JPEGs)──▶ proxy
                               ◀── Server-Sent Events: meta, delta…, done | error ──
```

| Class | Role |
| --- | --- |
| `tutor/ChatStore` | The conversation in memory (messages, attached images, streaming state). Sends questions and appends streamed text. |
| `tutor/ConversationRules` | Pure rules for what is sent: skips failed answers, merges consecutive student messages, keeps only the newest 8 images. Unit-tested. |
| `tutor/TutorApi` | HTTP to the proxy: pairing, status, streaming (`HttpURLConnection` + `SseParser`). Cancelling closes the connection, which stops generation on the proxy. |
| `tutor/TutorConfig` | Proxy address and device token in private preferences. Only https addresses. |
| `tutor/ChatActivity` + `ui/ChatScreen` | The chat, in its own task over the app being studied. The conversation is drawn in a WebView (`assets/chat/`) with markdown-it and KaTeX for formulas; streaming updates only the last message. |
| `tutor/ConnectActivity` + `ui/ConnectScreen` | Connects the device with a one-time code. Also opened by `nudge://pair?server=…&code=…` from the admin page; the link only fills in the form. |

The proxy (`proxy/`, see its README) holds the API key, the tutor prompt, the model choice
and the limits, and records token usage per device without storing content.

## Parent area and student profile (phase 4)

| Class | Role |
| --- | --- |
| `parent/ParentPin` + `PinHasher` | Parent PIN (4–8 digits) stored as PBKDF2-SHA256 hash; growing lockout after 5 wrong attempts; unlocked for 5 minutes of activity. |
| `parent/ParentActivity` + `ui/ParentScreen` | Behind the PIN: consent, student profile, tutor style, support options, daily limit, proxy connection, PIN change. Changes save immediately. |
| `profile/StudentProfile` + `ProfileStore` | The profile (nickname, age, school, subjects, language, tone, help level, notes…). Only `toProxyJson()` leaves the tablet: no real name, no birth date. |

The proxy turns the profile into the student section of the system prompt (`proxy/src/prompt.ts`).

## Voice (phase 5)

| Class | Role |
| --- | --- |
| `voice/Dictation` | Speech to text with Android's `SpeechRecognizer`, on-device when available. Needs `RECORD_AUDIO`, asked the first time the student taps Speak. |
| `voice/Speaker` | Reads answers with the tablet's text-to-speech engine, at the speed chosen by the parent. |
| `voice/SpeechText` | Pure, unit-tested: turns Markdown and LaTeX into speakable Italian or English ("x al quadrato", "a fratto b"). |
| `voice/VoiceController` | "Listen" buttons, automatic reading, and hands-free conversation: listen → send → read the answer → listen again; pauses after silence. |

Leaving the chat stops the microphone and the voice.

## Camera and imported pictures (phase 6)

The chat's **➕ Add** menu offers a photo (the tablet's camera app, through `TakePicture`; no
camera permission needed), an image (Android's photo picker, no storage permission) or one page
of a PDF (file picker). All three end in the same crop preview as a screen capture
(`CaptureStore.newCapture(bitmap, source)`).

| Class | Role |
| --- | --- |
| `importing/ImageImport` | Decodes photos and images upright at most 3200 px (`ImageDecoder`); copies a PDF into the cache (max 60 MB) because `PdfRenderer` needs a seekable file. |
| `importing/PdfDocument` | Wraps `PdfRenderer`: renders one page on white. |
| `importing/PdfPageActivity` + `ui/PdfPageScreen` | Page chooser (previous/next), then the page goes to the crop preview at 2800 px. |
| `importing/ImportSizing` | Pure, unit-tested sizes. |

Files stay in the app's cache (`cache/camera`, `cache/import`) and are overwritten by the next one.

## History (phase 7)

| Class | Role |
| --- | --- |
| `history/HistoryStore` | Saves each conversation after every question and answer in `files/history/<id>/` (text and thumbnails in `session.bin`, pictures as sent in `img-….bin`) plus an index. One background thread, atomic writes. Deletes conversations older than the parent's retention. |
| `history/AesGcm` + `HistoryKey` | AES-256-GCM; the key is created in the Android Keystore and never leaves it. App backups are off. |
| `history/HistoryCodec` | Pure, unit-tested: JSON format, titles, search without accents, retention, text export. |
| `history/HistoryActivity` + `ui/HistoryScreen` | Student: list, tap to reopen in the chat and keep asking. Parent (PIN): search, read, share as text, delete one or all. |

Online backup is not built; options are compared in [BACKUP_OPTIONS.md](BACKUP_OPTIONS.md).

## Providers (phase 8)

The proxy has two adapters behind `TutorProvider`: `providers/claude.ts` (Anthropic SDK) and
`providers/openaiCompat.ts` (OpenAI chat-completions format over `fetch`: Gemini, OpenAI,
Ollama/LM Studio at home through a Cloudflare Tunnel). The admin page chooses one; the app is
unchanged. Setup and the two local-model spikes: [LOCAL_MODELS.md](LOCAL_MODELS.md).

## Conventions

- All code, comments, identifiers, commits and issues are in **English**.
- Every user-facing text lives in Android string resources:
  `values/strings.xml` is English (the default) and `values-it/strings.xml` is Italian.
  The app follows the device language; Android 13+ also lets you choose it per app.
- Application id: `app.nudge.tutor` for test builds (debug, in-app updates), `app.ipazia.tutor`
  for the Play Store build (release). Code package / namespace stays `app.nudge.tutor`.
- minSdk 29 (Android 10), targetSdk 36 (Android 16), compileSdk 37.2 (required by current Compose libraries).
- Build: Gradle wrapper, version catalog in `gradle/libs.versions.toml`,
  Android Gradle plugin 9 with built-in Kotlin.
- Debug builds are signed with the shared `app/debug.keystore` so each CI build
  installs as an update of the previous one. The release key will never be committed.
- Work is split into small GitHub issues grouped by milestone (one per phase).
  Each issue has a "How Matteo tests it" section.

## In-app updates

| Class | Role |
| --- | --- |
| `update/Updater` | Reads `latest.json` from the latest GitHub Release, downloads and verifies the APK (SHA-256, package, versionCode) and installs it with `PackageInstaller` (system prompt). Exposes an `UpdateState` `StateFlow`. |
| `update/UpdateRules` | Pure rules (is it newer, when to check, URL resolution, notes language); unit-tested. |
| `update/UpdateInstallReceiver` | Receives the installer's result and shows the system prompt. |
| `ui/UpdateSection` | Update status and card under the version number on the main screen. |

Publishing is described in [RELEASES.md](RELEASES.md).
