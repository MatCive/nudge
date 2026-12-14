# Architecture

High-level view of Nudge. This document grows phase by phase.

## Pieces

```
┌──────────────────────── Android device ────────────────────────┐
│  Nudge app (Kotlin, Jetpack Compose)                            │
│   ├─ Floating bubble over other apps            (phase 1)       │
│   ├─ Screen capture / crop / camera             (later phases)  │
│   ├─ Chat + voice (speech-to-text, text-to-speech)              │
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

## Conventions

- All code, comments, identifiers, commits and issues are in **English**.
- Every user-facing text lives in Android string resources:
  `values/strings.xml` is English (the default) and `values-it/strings.xml` is Italian.
  The app follows the device language; Android 13+ also lets you choose it per app.
- Package / application id: `app.nudge.tutor`.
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
