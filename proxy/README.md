# Nudge proxy

Small backend that sits between the Nudge app and the AI provider.
It will be a [Cloudflare Worker](https://developers.cloudflare.com/workers/) written in TypeScript.

Why a proxy:

- The AI provider API key lives only here, never inside the APK.
- One place to enforce limits (requests per day, monthly budget) and study-only rules.
- The app talks to one stable endpoint, so the AI provider can be swapped without updating the app.

Status: empty placeholder. The Worker is built in Phase 3.
