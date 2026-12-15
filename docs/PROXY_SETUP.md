# Setting up the tutor proxy

The tutor needs a small server, the **proxy**, that holds the AI key and passes questions to
Claude. It runs for free on Cloudflare Workers. You do this setup once; afterwards GitHub
deploys every change by itself.

Time needed: about 20 minutes. Do it on a computer (easier than on the tablet).

---

## 1. Anthropic API key

1. Open <https://console.anthropic.com> and sign in.
2. **Settings → Limits**: set a **monthly spend limit** (for example 35 USD). This is a hard
   safety net on top of Ipazia's own budget.
3. **Settings → API keys → Create key**. Name it `nudge-proxy`. Copy the key (it starts with
   `sk-ant-`) somewhere safe for a few minutes: you need it in step 3 and it is shown only once.

## 2. Cloudflare

1. Open <https://dash.cloudflare.com> and sign in.
2. If you have never used Workers: in the left menu open **Compute (Workers) → Workers & Pages**
   once. Cloudflare asks you to choose a `workers.dev` subdomain; pick any name (it becomes part
   of the tutor address, e.g. `https://nudge-proxy.<name>.workers.dev`).
3. **Account ID**: on the Workers & Pages page it is shown on the right (*Account details*), or
   in the address bar: `dash.cloudflare.com/<ACCOUNT ID>/…`. Copy it.
4. **API token**: top right, your profile → **My Profile → API Tokens → Create Token**.
   - Use the template **Edit Cloudflare Workers**.
   - Under *Permissions* add one row: **Account → D1 → Edit**.
   - *Account Resources*: your account. *Zone Resources*: **All zones** is fine.
   - **Continue to summary → Create Token**, then copy the token (shown once).

## 3. GitHub secrets

In the repository: **Settings → Secrets and variables → Actions → New repository secret**.
Create these four (name exactly as written):

| Name | Value |
| --- | --- |
| `CLOUDFLARE_API_TOKEN` | the token from step 2.4 |
| `CLOUDFLARE_ACCOUNT_ID` | the account ID from step 2.3 |
| `ANTHROPIC_API_KEY` | the key from step 1.3 |
| `NUDGE_ADMIN_PASSWORD` | a long password you choose for the admin page (write it down) |

Secrets are never shown in logs and are not visible to anyone else, even though the
repository is public.

## 4. Deploy

1. Repository → **Actions → Proxy → Run workflow**, choose the branch (`main`, or the pull request's branch to test it before merging) → **Run workflow**.
2. When it is green, open the run: the summary shows the **address** of the tutor and of the
   admin page, e.g. `https://nudge-proxy.<name>.workers.dev/admin`.
3. Send the address to Claude in the project chat: the next app build will have it pre-filled.

From now on, every change to `proxy/` merged into `main` is deployed automatically.

## 5. Connect the tablet

1. On the **tablet**, open the admin page in Chrome and sign in with the admin password.
2. Under **Collega un tablet**, give it a name (for example *Tablet studio*) and tap
   **Genera codice**.
3. Tap **Collega Ipazia su questo tablet**: Ipazia opens with the address and code filled in.
   Check the address and tap **Collega**.
   - Alternatively, in Ipazia tap **Collega al tutor** and type the address and the code.
4. The code works once, for 15 minutes.

To disconnect a tablet (lost, or sold), tap **Scollega** next to it on the admin page.

## Admin page

- **Spesa**: estimated spend this month and last month, against the budget. Estimates come
  from token counts; the Anthropic invoice is the real figure.
- **Tablet collegati**: last use and spend per tablet; rename or disconnect.
- **Impostazioni**: model (Opus 5.5 is the default; Sonnet costs about half, Haiku much less),
  reasoning effort, monthly budget (default 30 €), optional budget per tablet, questions per day
  and per minute, euro/dollar rate. Changes apply immediately, without an app update.

When the monthly budget is reached the tutor stops answering until the next month (or until
you raise the budget) and the student sees a message asking to talk to a parent.

## Privacy

- The proxy stores: tablets (name, token fingerprint, dates), pairing codes for 15 minutes,
  settings, and for every question the token counts and the cost. Nothing else.
- It never stores or logs questions, answers or images. They pass through to Anthropic, which
  processes them under its API terms (API data is not used for training by default).
- The database is created in Cloudflare's **EU jurisdiction**.
