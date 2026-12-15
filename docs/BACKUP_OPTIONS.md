# Online backup of the history: options (spike, issue #28)

Today (phase 7) conversations are saved **only on the tablet**, encrypted with a key kept in
the Android Keystore. If the tablet is lost, reset or the app is uninstalled, the history is
gone. This note compares two ways to keep a copy online. Nothing is built yet: Matteo chooses.

## Option A: the parent's Google Drive (hidden app folder)

The app signs in with the parent's Google account and writes an encrypted copy into Drive's
*app data folder* (`drive.appdata` scope): a hidden folder only Ipazia can read, which counts
against the parent's Drive space.

- **Privacy**: data stays in the family's Google account; we run no server that stores
  conversations. Easy to explain to other parents later.
- **Encryption**: we would encrypt before upload with a key derived from a backup password
  the parent chooses (the Keystore key can't leave the tablet). Lose the password, lose the backup.
- **Parent view elsewhere**: no. The hidden folder can't be opened from the Drive website,
  so the parent reads the history only in the app (on this or a restored tablet).
- **Work**: Google sign-in on the tablet (Credential Manager + authorization), a Google
  Cloud project with OAuth consent screen. For a product, Google reviews the app's use of
  Drive scopes; `drive.appdata` is among the narrow ones, which keeps that review light.
- **Cost**: nothing for us.

## Option B: our own storage on Cloudflare (EU)

The proxy we already run gets a few more endpoints; the tablet uploads encrypted
conversations to R2 (pictures) and D1 (index), both in the EU jurisdiction.

- **Privacy**: we hold the (encrypted) data of minors. For a product that means a privacy
  policy, retention rules, deletion on request and care with breaches (GDPR). If we encrypt
  end to end with a parent password, we can't read it either, which helps a lot.
- **Parent view elsewhere**: yes, possible: a parent page (phone or computer) protected by a
  login could show the history, decrypting in the browser with the parent password.
- **Work**: more: upload/sync endpoints, a parent login, the web view, deletion and export.
- **Cost**: within Cloudflare's free tiers for one family; small per family as a product.

## Recommendation

For now **option A** (or no online backup at all): it keeps us out of storing minors'
data, costs nothing and fits "parent-managed". Choose **B** only if seeing the history from
the parent's phone, without the tablet, is important; it would come with phase 9's privacy
work.

Whatever the choice, the backup would be off by default and turned on in the parent area.
