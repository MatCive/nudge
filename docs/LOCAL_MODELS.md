# Other AI providers and local models (phase 8)

The app always talks to our proxy; the proxy decides **who answers**. On the admin page,
*Settings → Who answers* switches between:

- **Claude** (default), and
- a **second provider** that speaks the OpenAI "chat completions" format. One adapter
  (`proxy/src/providers/openaiCompat.ts`) covers Google Gemini, OpenAI, and a model running
  on a PC at home (Ollama, LM Studio).

**Privacy:** the parent's consent in the app says nothing is used to train AI models. Use only
a paid API tier whose terms say so (free tiers of some providers may use the data), or a PC
at home.

The switch is immediate, the app does not change. The tutor prompt, the profile, the limits
and the budget apply to both. The model must be able to read images.

## Setting up the second provider

Add these GitHub secrets (Settings → Secrets and variables → Actions), then run the
*Proxy* workflow again:

| Secret | What |
| --- | --- |
| `COMPAT_BASE_URL` | Address of the service, e.g. `https://generativelanguage.googleapis.com/v1beta/openai/` for Gemini, `https://api.openai.com/v1` for OpenAI, or your tunnel address (below). |
| `COMPAT_API_KEY` | The provider's API key (not needed for a PC at home). |
| `COMPAT_ACCESS_CLIENT_ID`, `COMPAT_ACCESS_CLIENT_SECRET` | Only for a PC at home behind Cloudflare Access (below). |

On the admin page choose *Second provider*, write the exact **model name** (as the provider
lists it) and its **price** in dollars per million tokens (0 for a PC at home), then *Save*.
To go back, choose *Claude* and save.

## Spike #31: a model on a PC at home

The proxy runs on Cloudflare, not in the house, so it reaches the PC through a
**Cloudflare Tunnel** (no ports opened on the router).

1. On the PC install [Ollama](https://ollama.com) and pull a model that reads images
   (Ollama's library marks them "vision"; pick one that fits the PC's graphics memory).
   Ollama then serves an OpenAI-compatible API at `http://localhost:11434/v1`.
2. Install `cloudflared` and create a tunnel to `http://localhost:11434` on a hostname of a
   domain in your Cloudflare account (e.g. `ai.example.it`). Ollama checks the Host header:
   set the tunnel's *HTTP Host Header* to `localhost:11434`.
3. Protect the hostname with **Cloudflare Access** (Zero Trust → Access → Applications) using
   a **service token** policy, so only our proxy can use the PC. Put the token's id and secret in
   `COMPAT_ACCESS_CLIENT_ID` / `COMPAT_ACCESS_CLIENT_SECRET`.
4. `COMPAT_BASE_URL` = `https://ai.example.it/v1`, model = the Ollama model name, price 0.

How to judge it: ask the same 5–10 real homework questions (with photos) with Claude and
with the PC model, and compare correctness, Italian, and whether it guides instead of giving
the solution. Expect it to be slower and weaker on handwriting and maths than Claude, and
it works only while the PC is on.

## Spike #30: a model on the tablet (Gemma 4 E2B with LiteRT-LM)

Not built into the app yet; this is what we know, to decide whether it is worth a prototype.

- Google publishes Gemma 4 E2B for [LiteRT-LM](https://developers.google.com/edge/litert-lm/overview)
  as a 2.58 GB file (`litert-community/gemma-4-E2B-it-litert-lm` on Hugging Face). Google's
  figures on a Galaxy S26 Ultra: about 47–52 tokens/s when writing, first token after
  0.3 s (GPU) to 1.8 s (CPU), peak memory about 0.7 GB (GPU) to 1.7 GB (CPU)
  ([model page](https://developers.google.com/edge/litert-lm/models/gemma-4.md.txt)).
- The Tab S9 FE (Exynos 1380, 6 GB) is much slower than an S26 Ultra: expect a fraction of
  that speed, and the 2.6 GB download must happen once over Wi-Fi.
- Upside: works offline, nothing leaves the tablet, no cost per question.
- Downside: a 2-billion-parameter model is far weaker than Claude at reading handwriting,
  multi-step maths and at the "guide, don't solve" teaching style; safety rules would rely on
  the prompt only.

Suggested next step, if wanted: a separate test build with a "Local model (experimental)"
switch in the parent area that downloads the model, then measure on the tablet time to first
word, words per second and memory on the same 5–10 questions used for spike #31.
