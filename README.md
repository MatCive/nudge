# Ipazia

Ipazia is an Android app (phones and tablets) that gives students AI study support.
A floating button stays on top of any app; tap it and Ipazia captures the screen and
acts as a tutor: it explains how to move forward with an exercise or goes deeper
into the topic, by chat or by voice. It helps you understand and gives the solution
only when asked.

A parent sets up the app (student age, school type, rules) behind a PIN.
The AI provider is pluggable; Claude is used first.

> Status: **Phase 1 – Floating button**. A study session shows Ipazia's floating button
> over other apps; tapping it opens a placeholder panel (the tutor comes in later phases).

## Try it

See [docs/TESTING.md](docs/TESTING.md) for how to download and install the latest
build on an Android tablet, no developer tools needed.

## Repository layout

- `app/` – Android app (Kotlin, Jetpack Compose)
- `proxy/` – backend proxy that keeps the AI key off the device (Cloudflare Worker, later phase)
- `docs/` – [architecture](docs/ARCHITECTURE.md), [testing guide](docs/TESTING.md) and
  [releases and in-app updates](docs/RELEASES.md)

## Build locally (developers)

Requirements: JDK 17+ and the Android SDK (Android Studio installs both).

```
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/
./gradlew lintDebug testDebugUnitTest
```

CI builds the debug APK on every push (see the **Actions** tab).

## License

Copyright (c) 2026 MatCive. All rights reserved.
This is proprietary software; no license is granted to use, copy or distribute it.
