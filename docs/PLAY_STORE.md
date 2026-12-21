# Signed releases and Google Play (issue #34)

Two ways to install Ipazia:

| | Test builds (today) | Play Store |
| --- | --- | --- |
| Built by | *Android build* on every push | *Play Store build* (run by hand) |
| Signed with | shared debug key (public) | **private upload key** (GitHub secrets only) |
| Updates | in-app updater (docs/RELEASES.md) | Google Play |
| Install permissions | yes (updater) | removed (`app/src/release/AndroidManifest.xml`) |
| Package name | `app.nudge.tutor` ("Ipazia test") | `app.ipazia.tutor` ("Ipazia") |

The two are **separate apps** (different package names and keys), so they can be installed side
by side. History, profile and pairing are not shared: set up the Play version from scratch, and
uninstall "Ipazia test" when you no longer need it (export the history first if it matters).
The package name `app.ipazia.tutor` is permanent once the first bundle is uploaded to Play.

## 1. Create the upload key (once, on a computer with Java)

```
keytool -genkeypair -v -keystore nudge-upload.jks -alias nudge -keyalg RSA -keysize 4096 -validity 10000
```

Choose a long password. **Keep `nudge-upload.jks` and the password in a safe place** (a
password manager): without them you can't publish updates (Google can reset an upload key,
but it takes days).

Then turn the file into text for GitHub:

```
base64 -w0 nudge-upload.jks > nudge-upload.txt      # Linux
base64 -i nudge-upload.jks -o nudge-upload.txt      # macOS
```

## 2. Add the secrets in GitHub
Settings → Secrets and variables → Actions → New repository secret:

- `NUDGE_RELEASE_KEYSTORE_BASE64`: content of `nudge-upload.txt`
- `NUDGE_RELEASE_STORE_PASSWORD`, `NUDGE_RELEASE_KEY_PASSWORD`: the password(s)
- `NUDGE_RELEASE_KEY_ALIAS`: `nudge`

Delete `nudge-upload.txt` afterwards. Never paste these values in a chat or an issue.

## 3. Build
Actions → **Play Store build** → Run workflow. The artifact contains
`nudge-play-<version>.aab` (for Play) and an `.apk` signed with the same key.

## 4. Google Play Console (once)
1. Create a developer account (one-time fee) on play.google.com/console.
2. Create the app "Ipazia", default language Italian, app (not game), free.
3. **Play App Signing**: accept; the key above becomes the *upload key*.
4. Testing → **Internal testing** (or Closed testing) → create a release, upload the `.aab`,
   add testers' Google accounts, share the opt-in link.
5. Policy forms: privacy policy URL, Data safety (see docs/legal/COMPLIANCE_CHECKLIST.md),
   content rating, target audience **14+**, and declarations for the floating button
   (`SYSTEM_ALERT_WINDOW`) and the foreground services (`specialUse`, `mediaProjection`)
   with a short screen recording.
6. Store listing: name, descriptions, icon 512 px, feature graphic, tablet screenshots
   (see docs/BRAND_PROPOSAL.md).

Versioning: Play builds use version code `100000 + run number`, always above test builds.
