# Releases and in-app updates

Ipazia updates itself from inside the app: no need to download zip files from GitHub
Actions for every new build.

```
push to main ──► "Android build" ──► APK (tested)
                                       │
Actions ► "Publish release" ───────────┴──► Release "v0.0.1-build.12"
                                              ├── nudge-12.apk
                                              └── latest.json   ◄── the app reads this
```

- The **"Android build"** workflow builds and tests an APK for every push, as before.
- The **"Publish release"** workflow (run by hand) takes the latest successful build of
  `main` and publishes it on this repository's
  [Releases page](https://github.com/MatCive/nudge/releases).
- When Ipazia opens (at most every 15 minutes) or when you tap **Check for updates**, it
  reads `latest.json` from the latest release. If the build number there is higher than
  the installed one, it shows **Download and install**.

The repository is public, so the app downloads without signing in to GitHub.

## Safety checks

The app installs an update only if:

1. `latest.json` and the APK are downloaded over **HTTPS**;
2. the APK's **SHA-256** matches the one in `latest.json`;
3. the APK's **package name** is `app.nudge.tutor` and its **build number** is the one
   announced (and higher than the installed one);
4. Android accepts it: Android refuses any update **signed with a different key**.

There is no root or device-owner mode: Android always asks for a tap on **Update**
(it may stop asking after the first update installed by Ipazia itself).

### Signing key

For now releases are signed with the **shared debug key** committed in `app/debug.keystore`
(the same key as the CI test builds). This means you can mix freely: install a test
build from a pull request, then go back to a release, without uninstalling.

Because the repository is public, anyone can sign an APK with this key. The in-app updater
is still safe (it only installs what is published on this repository's Releases page,
which only the owner and the workflow can write), but a fake APK installed **by hand**
could replace Ipazia. Fine for a family prototype; before giving Ipazia to other people
(phase 9) it switches to a private release key kept only in GitHub secrets. That switch
needs **one** manual uninstall and reinstall. The signed Play Store build is ready: see
[PLAY_STORE.md](PLAY_STORE.md).

## Publishing a release

No setup is needed: the workflow uses the repository's own token.

1. Merge the pull request into `main` and wait for the **Android build** run on `main` to
   finish with a green tick.
2. Open **Actions → Publish release → Run workflow**.
3. Leave the branch on `main`, optionally write **What's new** (shown in the app; if empty,
   the title of the last merged pull request is used) and tap **Run workflow**.
4. After about a minute the release appears on <https://github.com/MatCive/nudge/releases>.

Running it twice for the same build fails on purpose ("already published").

Optional variable (**Settings → Secrets and variables → Actions → Variables**):
`SIGNING_CERT_SHA256`, the SHA-256 of the signing certificate printed in the "Check the APK"
step. If set, a release signed with another key is stopped.

## Notes

- The update address is set at build time in `gradle.properties` (`nudge.updateUrl`) and
  can be overridden with the `NUDGE_UPDATE_URL` environment variable. An empty address
  hides the updater.
- Test builds from pull requests also check for updates, but they are only offered a
  release with a **higher** build number.
