# Nudge proxy

Cloudflare Worker (TypeScript) between the Nudge app and the AI provider.

- The AI provider's API key lives only here (a Worker secret), never in the APK.
- Each tablet has its own token, created with a one-time pairing code and revocable.
- Limits: monthly budget (all tablets), optional budget per tablet, questions per day and per minute.
- Token usage and estimated cost are recorded per request and per tablet. **No conversation
  content (text or images) is stored or logged.**
- The tutor's system prompt lives here (`src/prompt.ts`), so it can improve without an app update.
- The model and reasoning effort are settings on the admin page: no app update needed.

Setup and deployment for the parent: [docs/PROXY_SETUP.md](../docs/PROXY_SETUP.md).

## API used by the app

| Route | Auth | What it does |
| --- | --- | --- |
| `POST /v1/pair` `{code, deviceName}` | none (one-time code) | Returns `{token, deviceId, deviceName}` |
| `GET /v1/status` | device token | Device name, model, month spend and budget |
| `POST /v1/tutor` `TutorRequest` | device token | Streams the answer as Server-Sent Events |
| `GET /admin` | password in the page | Parent admin page |
| `/admin/api/*` | admin password | JSON API behind the admin page |

`TutorRequest` (see `src/types.ts`):

```json
{
  "messages": [
    { "role": "user", "text": "Non capisco il passo 2", "images": ["<base64 JPEG>"] },
    { "role": "assistant", "text": "…" },
    { "role": "user", "text": "…" }
  ],
  "profile": { "age": 15, "schoolType": "liceo scientifico" },
  "locale": "it-IT"
}
```

Events of `/v1/tutor`: `meta {model}`, many `delta {text}`, then `done {stopReason, costEur,
monthSpentEur, monthBudgetEur}` or `error {code, message}`. Errors before streaming are JSON
`{error: {code, message}}` with status 400, 401, 402 (`budget_exceeded`), 413 or 429
(`daily_limit`, `rate_limited`).

## Code

| File | Role |
| --- | --- |
| `src/index.ts` | Router, device authentication, pairing |
| `src/tutor.ts` | `/v1/tutor`: validation, limits, streaming, usage recording |
| `src/providers/` | Provider-agnostic interface (`types.ts`) and the Claude adapter (official Anthropic SDK) |
| `src/prompt.ts` | Tutor system prompt |
| `src/validate.ts` | Shape and size checks of requests |
| `src/limits.ts`, `src/pricing.ts`, `src/settings.ts` | Pure rules: limits, prices, settings |
| `src/db.ts` | D1 tables: devices, pairing codes, usage, settings |
| `src/admin.ts`, `src/adminPage.ts` | Admin API and page |

## Development

```sh
cd proxy
npm ci
npm test           # unit tests
npm run typecheck
cp .dev.vars.example .dev.vars   # then put a real key and a password in it
npm run dev        # local Worker on http://localhost:8787 with a local database
```

Deployment is automatic from `main` (`.github/workflows/proxy.yml`).
