# Releases and in-app updates

Nudge updates itself from inside the app: no need to download zip files from GitHub
Actions for every new build.

```
MatCive/nudge (private)                     MatCive/nudge-releases (public)
  push to main ──► "Android build" ──► APK      Release "v0.0.1-build.12"
                                        │         ├── nudge-12.apk
  Actions ► "Publish release" ──────────┴──────►  └── latest.json   ◄── the app reads this
```

- The **"Android build"** workflow builds and tests an APK for every push, as before.
- The **"Publish release"** workflow (run by hand) takes the latest successful build of
  `main` and publishes it on the public **nudge-releases** repository.
- When Nudge opens (at most every 15 minutes) or when you tap **Check for updates**, it
  reads `latest.json`. If the build number there is higher than the installed one, it
  shows **Download and install**.

## Why a separate public repository

This repository is private, so its releases can only be downloaded by someone signed in
to GitHub: the app couldn't reach them. `nudge-releases` is public and contains **only**
the published APKs and `latest.json`, no source code.

## Safety checks

The app installs an update only if:

1. `latest.json` and the APK are downloaded over **HTTPS**;
2. the APK's **SHA-256** matches the one in `latest.json`;
3. the APK's **package name** is `app.nudge.tutor` and its **build number** is the one
   announced (and higher than the installed one);
4. Android accepts it: Android refuses any update **signed with a different key**.

There is no root or device-owner mode: Android always asks for a tap on **Update**
(it may stop asking after the first update installed by Nudge itself).

### Signing key

For now releases are signed with the **shared debug key** committed in `app/debug.keystore`
(the same key as the CI test builds). This means you can mix freely: install a test
build from a pull request, then go back to a release, without uninstalling.
Only people with access to this private repository have the key.

Before publishing Nudge to other people (phase 9) it will switch to a private release
key kept only in GitHub secrets. That switch needs **one** manual uninstall and reinstall.

## One-time setup

1. **Create the public releases repository.** On GitHub: **+ → New repository**.
   - Name: `nudge-releases`
   - Visibility: **Public**
   - Tick **Add a README file** (a release needs at least one commit)
   - **Create repository**
2. **Create a token that can publish there.** GitHub → your photo → **Settings →
   Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**.
   - Token name: `nudge-releases publish`
   - Expiration: the longest you are comfortable with (you'll repeat this step when it expires)
   - Repository access: **Only select repositories** → `MatCive/nudge-releases`
   - Permissions → Repository permissions → **Contents: Read and write**
   - **Generate token** and copy it (GitHub shows it only once).
3. **Give the token to this repository.** `MatCive/nudge` → **Settings → Secrets and
   variables → Actions → New repository secret**.
   - Name: `RELEASES_TOKEN`
   - Secret: paste the token → **Add secret**.

Optional variables (same page, **Variables** tab):

| Variable | Meaning |
| --- | --- |
| `RELEASES_REPO` | Releases repository, default `<owner>/nudge-releases`. If you change it, change `nudge.updateUrl` in `gradle.properties` too. |
| `SIGNING_CERT_SHA256` | SHA-256 of the signing certificate (printed in the "Check the APK" step). If set, a release signed with another key is stopped. |

## Publishing a release

1. Merge the pull request into `main` and wait for the **Android build** run on `main` to
   finish with a green tick.
2. Open **Actions → Publish release → Run workflow**.
3. Leave the branch on `main`, optionally write **What's new** (shown in the app; if empty,
   the title of the last merged pull request is used) and tap **Run workflow**.
4. After about a minute the release appears on
   <https://github.com/MatCive/nudge-releases/releases>.

Running it twice for the same build fails on purpose ("already published").

## Notes

- The update address is set at build time in `gradle.properties` (`nudge.updateUrl`) and
  can be overridden with the `NUDGE_UPDATE_URL` environment variable. An empty address
  hides the updater.
- Test builds from pull requests also check for updates, but they are only offered a
  release with a **higher** build number.
