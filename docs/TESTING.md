# Installing and testing Ipazia

A step-by-step guide for testers. No developer tools needed: just the tablet and a
GitHub account with access to this repository.

Written for a **Samsung Galaxy Tab S9 FE with Android 16 (One UI 8)**. Other Android
devices work the same way, but menu names may differ. Samsung menu names are given
in English with the Italian label in brackets.

---

## 1. One-time setup on the tablet

You do this only once.

### 1a. Sign in to GitHub in the browser

1. Open **Chrome** (or Samsung Internet) on the tablet.
2. Go to <https://github.com> and sign in with the account that owns the repository.
   GitHub only lets signed-in users download test builds from Actions.

### 1b. Turn off Auto Blocker (Blocco automatico)

Recent Samsung devices block apps that don't come from an app store.

1. Open **Settings (Impostazioni)** → **Security and privacy (Sicurezza e privacy)**
   → **Auto Blocker (Blocco automatico)**.
2. Turn it **off**. Samsung asks you to confirm.

You can turn it back on when testing is over, but then new test builds won't install.

### 1c. Allow your browser and "My Files" to install apps

Android asks for this the first time you open an APK. If it does, tap **Settings
(Impostazioni)** in the message and turn on **Allow from this source (Consenti da
questa fonte)**, then go back.

To set it up in advance: **Settings (Impostazioni)** → **Security and privacy
(Sicurezza e privacy)** → **More security settings (Altre impostazioni di sicurezza)**
→ **Install unknown apps (Installa app sconosciute)**, then turn it on for **Chrome**
and **My Files (Archivio)**.

---

## 2. Download the latest build

Every time code is pushed, GitHub builds a new APK (the Android install file).

1. In the browser, open <https://github.com/MatCive/nudge/actions>.
2. Tap the most recent run with a **green tick ✓**. Runs with a red ✗ failed and
   have nothing to install.
   - To test a specific change before it is merged, pick the run whose branch name
     matches the pull request.
3. Scroll down to **Artifacts** and tap **nudge-debug-NN** (NN is the build number).
4. A `.zip` file downloads.

> Tip: on GitHub's mobile site the Artifacts section is at the bottom of the run's
> **Summary** page. If you don't see it, switch the browser to **Desktop site**
> (menu ⋮ → Desktop site / Versione desktop).

## 3. Install it

1. Open **My Files (Archivio)** → **Downloads (Download)**.
2. Tap the `nudge-debug-NN.zip` file and choose **Extract (Estrai)**.
3. Open the extracted folder and tap **nudge-debug-NN.apk**.
4. Tap **Install (Installa)**.
5. Google Play Protect may warn that the app is unknown. Tap **More details (Altri
   dettagli)** → **Install anyway (Installa comunque)**. This is expected for test
   builds that don't come from the Play Store.
6. Tap **Open (Apri)**, or find **Ipazia** among the apps.

## 4. Update to a newer build

### From inside the app (published releases)

Builds published with the **Publish release** workflow (see [RELEASES.md](RELEASES.md))
can be installed without leaving Ipazia:

1. Open Ipazia. At the bottom, under the version, it says **Checking for updates…
   (Cerco aggiornamenti…)** and then either **Ipazia is up to date (Ipazia è aggiornata)**
   or a card **New version available (Nuova versione disponibile)**.
   You can check again at any time with **Check for updates (Cerca aggiornamenti)**.
2. Tap **Download and install (Scarica e installa)**.
3. **Only the first time:** Ipazia asks to **Allow updates (Consenti gli aggiornamenti)**.
   Tap it, turn on **Allow from this source (Consenti da questa fonte)** and go back with
   the Back button. The download starts by itself.
4. Android asks **Do you want to update this app? (Vuoi aggiornare questa app?)**:
   tap **Update (Aggiorna)**.
5. Ipazia closes while it is updated. Open it again: the version at the bottom shows the
   new build number.

### By hand (any build, including pull requests)

Repeat steps 2 and 3 with the newer build. Android shows **Update (Aggiorna)** instead
of Install, and anything the app has saved is kept.

You can check which build is installed at the bottom of the welcome screen:
*Versione 0.0.1 (NN)* where NN is the build number from step 2.

If Android says **"App not installed" (App non installata)** while updating:

- You probably tried to install an **older** build over a newer one. Pick the newest run.
- Otherwise uninstall Ipazia (long-press the icon → **Uninstall (Disinstalla)**) and
  install again. This deletes the app's saved data.

To free space, delete old `.zip` and `.apk` files from **Downloads** from time to time.

## 5. If something goes wrong

Please collect as much of this as you can and add it to the GitHub issue you were
testing (or open a new one):

1. **What you did**, step by step, and **what you expected** to happen.
2. **What happened instead.**
3. The **build number** (welcome screen, or the run number on GitHub).
4. A **screenshot** (press Power + Volume down together) or a **screen recording**
   (swipe down twice from the top → **Screen recorder (Registra schermo)**).
5. If the app **closes by itself**, Android may show *"Ipazia keeps stopping"
   (Ipazia continua ad arrestarsi)*. Note the time it happened.

Detailed crash logs need a computer with developer tools. If one is needed, the issue
will explain how to get it; later versions of Ipazia will also have a built-in
"send report" option.

---

## Notes

- Downloads from GitHub Actions are kept for **30 days**, then deleted. Newer builds
  are always available after each push.
- Google is introducing *developer verification* for apps installed outside app
  stores. It doesn't apply in Italy yet (planned for 2027); when it does, this guide
  will be updated.
