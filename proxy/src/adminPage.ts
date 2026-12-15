/**
 * The parent's admin page, served at /admin. One self-contained HTML file: spending this
 * month, connected tablets (pair, rename, revoke) and settings (model, budget, limits).
 * Italian when the browser is Italian, English otherwise.
 */
export const ADMIN_PAGE = /* html */ `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>Ipazia admin</title>
<style>
  :root { color-scheme: light dark; --accent: #3b6ea5; --bg2: rgba(127,127,127,.12); }
  body { font: 16px/1.5 system-ui, sans-serif; margin: 0 auto; max-width: 760px; padding: 16px; }
  h1 { color: var(--accent); margin: .2em 0 .6em; }
  section { background: var(--bg2); border-radius: 14px; padding: 16px 18px; margin: 14px 0; }
  h2 { margin: 0 0 .6em; font-size: 1.15em; }
  button { font: inherit; padding: 10px 16px; border-radius: 10px; border: 0; background: var(--accent); color: #fff; cursor: pointer; }
  button.secondary { background: transparent; color: var(--accent); border: 1px solid var(--accent); }
  button.danger { background: #b3261e; }
  input, select { font: inherit; padding: 8px 10px; border-radius: 8px; border: 1px solid #999; max-width: 100%; box-sizing: border-box; }
  label { display: block; margin: 10px 0 4px; font-weight: 600; }
  .hint { color: #888; font-size: .9em; margin: 2px 0 0; }
  .row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
  .bar { height: 14px; background: rgba(127,127,127,.25); border-radius: 7px; overflow: hidden; margin: 8px 0; }
  .bar > div { height: 100%; background: var(--accent); }
  .bar.over > div { background: #b3261e; }
  .device { border-top: 1px solid rgba(127,127,127,.3); padding: 10px 0; }
  .device:first-of-type { border-top: 0; }
  .revoked { opacity: .5; }
  .code { font: 700 2.2em ui-monospace, monospace; letter-spacing: .08em; margin: 8px 0; }
  .error { color: #b3261e; }
  .hidden { display: none; }
  table { border-collapse: collapse; width: 100%; }
  td { padding: 4px 6px 4px 0; vertical-align: top; }
</style>
</head>
<body>
<h1>Ipazia</h1>

<section id="login">
  <h2 data-t="login.title"></h2>
  <label for="password" data-t="login.password"></label>
  <div class="row">
    <input id="password" type="password" autocomplete="current-password" size="28">
    <button id="loginButton" data-t="login.button"></button>
  </div>
  <p id="loginError" class="error"></p>
</section>

<div id="app" class="hidden">
  <section>
    <h2 data-t="spend.title"></h2>
    <div id="spend"></div>
  </section>

  <section>
    <h2 data-t="devices.title"></h2>
    <div id="devices"></div>
  </section>

  <section>
    <h2 data-t="pair.title"></h2>
    <p class="hint" data-t="pair.hint"></p>
    <label for="pairName" data-t="pair.name"></label>
    <div class="row">
      <input id="pairName" maxlength="60">
      <button id="pairButton" data-t="pair.button"></button>
    </div>
    <div id="pairResult" class="hidden">
      <div class="code" id="pairCode"></div>
      <p id="pairExpiry" class="hint"></p>
      <p data-t="pair.onTablet"></p>
      <p><a id="pairLink"><button type="button" data-t="pair.open"></button></a></p>
      <p class="hint" data-t="pair.manual"></p>
      <p><code id="pairServer"></code></p>
    </div>
  </section>

  <section>
    <h2 data-t="settings.title"></h2>
    <label for="provider" data-t="settings.provider"></label>
    <select id="provider">
      <option value="claude" data-t="provider.claude"></option>
      <option value="compat" data-t="provider.compat"></option>
    </select>
    <p class="hint" id="compatState"></p>
    <div id="compatFields">
      <label for="compatModel" data-t="settings.compatModel"></label>
      <input id="compatModel" type="text" maxlength="100" autocomplete="off">
      <p class="hint" data-t="settings.compatModelHint"></p>
      <label for="compatInputUsd" data-t="settings.compatInput"></label>
      <input id="compatInputUsd" type="number" min="0" step="0.01">
      <label for="compatOutputUsd" data-t="settings.compatOutput"></label>
      <input id="compatOutputUsd" type="number" min="0" step="0.01">
    </div>
    <label for="model" data-t="settings.model"></label>
    <select id="model"></select>
    <p class="hint" data-t="settings.modelHint"></p>
    <label for="effort" data-t="settings.effort"></label>
    <select id="effort">
      <option value="low" data-t="effort.low"></option>
      <option value="medium" data-t="effort.medium"></option>
      <option value="high" data-t="effort.high"></option>
    </select>
    <label for="monthlyBudgetEur" data-t="settings.budget"></label>
    <input id="monthlyBudgetEur" type="number" min="0" step="1">
    <label for="deviceMonthlyBudgetEur" data-t="settings.deviceBudget"></label>
    <input id="deviceMonthlyBudgetEur" type="number" min="0" step="1">
    <p class="hint" data-t="settings.deviceBudgetHint"></p>
    <label for="deviceDailyRequests" data-t="settings.daily"></label>
    <input id="deviceDailyRequests" type="number" min="1" step="1">
    <label for="deviceRequestsPerMinute" data-t="settings.perMinute"></label>
    <input id="deviceRequestsPerMinute" type="number" min="1" step="1">
    <label for="eurPerUsd" data-t="settings.rate"></label>
    <input id="eurPerUsd" type="number" min="0.1" step="0.01">
    <p class="row" style="margin-top:14px"><button id="saveSettings" data-t="settings.save"></button><span id="saved"></span></p>
  </section>

  <p><button class="secondary" id="logout" data-t="logout"></button></p>
</div>

<script>
"use strict";
const IT = (navigator.language || "").toLowerCase().startsWith("it");
const T = {
  "login.title": ["Accesso genitore", "Parent sign-in"],
  "login.password": ["Password di amministrazione", "Admin password"],
  "login.button": ["Entra", "Sign in"],
  "login.wrong": ["Password sbagliata.", "Wrong password."],
  "spend.title": ["Spesa", "Spending"],
  "spend.month": ["Questo mese", "This month"],
  "spend.previous": ["Mese scorso", "Last month"],
  "spend.of": ["di", "of"],
  "spend.requests": ["richieste", "requests"],
  "spend.note": ["Stima calcolata dai token; la fattura del fornitore fa fede.", "Estimate from token counts; the provider's invoice is what counts."],
  "devices.title": ["Tablet collegati", "Connected tablets"],
  "devices.none": ["Nessun tablet collegato.", "No tablets connected yet."],
  "devices.lastSeen": ["Ultimo uso", "Last used"],
  "devices.never": ["mai", "never"],
  "devices.month": ["Questo mese", "This month"],
  "devices.revoke": ["Scollega", "Disconnect"],
  "devices.rename": ["Rinomina", "Rename"],
  "devices.revoked": ["Scollegato", "Disconnected"],
  "devices.confirmRevoke": ["Scollegare questo tablet? Dovrai collegarlo di nuovo con un codice.", "Disconnect this tablet? It will need a new code."],
  "devices.newName": ["Nuovo nome", "New name"],
  "pair.title": ["Collega un tablet", "Connect a tablet"],
  "pair.hint": ["Genera un codice valido 15 minuti e usalo una volta sola.", "Creates a code that works once, for 15 minutes."],
  "pair.name": ["Nome del tablet", "Tablet name"],
  "pair.button": ["Genera codice", "Create code"],
  "pair.expires": ["Scade alle", "Expires at"],
  "pair.onTablet": ["Se stai guardando questa pagina sul tablet da collegare, tocca:", "If you are on the tablet to connect, tap:"],
  "pair.open": ["Collega Ipazia su questo tablet", "Connect Ipazia on this tablet"],
  "pair.manual": ["Altrimenti, in Ipazia apri «Collega al tutor» e inserisci questo indirizzo e il codice:", "Otherwise, in Ipazia open “Connect to the tutor” and enter this address and the code:"],
  "settings.title": ["Impostazioni", "Settings"],
  "settings.provider": ["Chi risponde", "Who answers"],
  "provider.claude": ["Claude (Anthropic)", "Claude (Anthropic)"],
  "provider.compat": ["Secondo provider (compatibile OpenAI: Gemini, OpenAI, PC di casa)", "Second provider (OpenAI-compatible: Gemini, OpenAI, home PC)"],
  "compat.ready": ["Secondo provider configurato.", "Second provider is set up."],
  "compat.missing": ["Secondo provider non configurato: aggiungi il secret COMPAT_BASE_URL (vedi docs/LOCAL_MODELS.md).", "Second provider not set up: add the COMPAT_BASE_URL secret (see docs/LOCAL_MODELS.md)."],
  "settings.compatModel": ["Modello del secondo provider", "Second provider model"],
  "settings.compatModelHint": ["Il nome esatto del modello, come lo scrive il provider (deve leggere le immagini).", "The exact model name as the provider writes it (it must read images)."],
  "settings.compatInput": ["Prezzo input ($ per milione di token, 0 se gratis)", "Input price ($ per million tokens, 0 if free)"],
  "settings.compatOutput": ["Prezzo output ($ per milione di token)", "Output price ($ per million tokens)"],
  "settings.model": ["Modello Claude", "Claude model"],
  "settings.modelHint": ["Vale da subito, senza aggiornare l'app. Opus: il migliore. Sonnet: circa metà prezzo. Haiku: molto economico, meno bravo.", "Applies at once, no app update. Opus: best. Sonnet: about half the price. Haiku: very cheap, less capable."],
  "settings.effort": ["Ragionamento", "Reasoning effort"],
  "effort.low": ["Basso (più veloce ed economico)", "Low (faster, cheaper)"],
  "effort.medium": ["Medio (consigliato)", "Medium (recommended)"],
  "effort.high": ["Alto (più lento e costoso)", "High (slower, more expensive)"],
  "settings.budget": ["Budget mensile totale (€)", "Total monthly budget (€)"],
  "settings.deviceBudget": ["Budget mensile per tablet (€)", "Monthly budget per tablet (€)"],
  "settings.deviceBudgetHint": ["0 = nessun limite per singolo tablet (vale solo il totale).", "0 = no per-tablet cap (only the total applies)."],
  "settings.daily": ["Domande al giorno per tablet", "Questions per day per tablet"],
  "settings.perMinute": ["Domande al minuto per tablet", "Questions per minute per tablet"],
  "settings.rate": ["Cambio: euro per 1 dollaro", "Exchange rate: euro per 1 dollar"],
  "settings.save": ["Salva", "Save"],
  "settings.saved": ["Salvato.", "Saved."],
  "logout": ["Esci", "Sign out"],
  "error": ["Qualcosa è andato storto. Riprova.", "Something went wrong. Try again."],
};
const t = (k) => (T[k] || [k, k])[IT ? 0 : 1];
document.documentElement.lang = IT ? "it" : "en";
document.querySelectorAll("[data-t]").forEach((el) => { el.textContent = t(el.dataset.t); });
const $ = (id) => document.getElementById(id);
const eur = (n) => new Intl.NumberFormat(IT ? "it-IT" : "en-GB", { style: "currency", currency: "EUR" }).format(n);
const when = (ms) => ms ? new Date(ms).toLocaleString(IT ? "it-IT" : "en-GB", { dateStyle: "medium", timeStyle: "short" }) : t("devices.never");
let password = sessionStorage.getItem("nudgeAdmin") || "";
let state = null;

async function api(path, body) {
  const res = await fetch(path, {
    method: body === undefined ? "GET" : "POST",
    headers: { authorization: "Bearer " + password, "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (res.status === 401) { showLogin(t("login.wrong")); throw new Error("unauthorized"); }
  if (!res.ok) throw new Error("http " + res.status);
  return res.json();
}

function showLogin(message) {
  sessionStorage.removeItem("nudgeAdmin");
  $("login").classList.remove("hidden");
  $("app").classList.add("hidden");
  $("loginError").textContent = message || "";
}

function el(tag, attrs, ...children) {
  const node = document.createElement(tag);
  Object.entries(attrs || {}).forEach(([k, v]) => { if (k === "onclick") node.onclick = v; else node.setAttribute(k, v); });
  children.flat().forEach((c) => node.append(c instanceof Node ? c : document.createTextNode(String(c))));
  return node;
}

function spendBlock(label, report, s) {
  const spent = report.totalCostUsd * s.eurPerUsd;
  const pct = s.monthlyBudgetEur > 0 ? Math.min(100, (spent / s.monthlyBudgetEur) * 100) : 0;
  const bar = el("div", { class: "bar" + (spent >= s.monthlyBudgetEur ? " over" : "") }, el("div", { style: "width:" + pct + "%" }));
  return el("div", {}, el("strong", {}, label + ": "), eur(spent) + " " + t("spend.of") + " " + eur(s.monthlyBudgetEur) +
    " · " + report.requests + " " + t("spend.requests"), bar);
}

function render() {
  const s = state.settings;
  $("spend").replaceChildren(
    spendBlock(t("spend.month"), state.current, s),
    el("p", { class: "hint" }, t("spend.previous") + ": " + eur(state.previous.totalCostUsd * s.eurPerUsd) + " · " + state.previous.requests + " " + t("spend.requests")),
    el("p", { class: "hint" }, t("spend.note")),
  );
  const perDevice = Object.fromEntries(state.current.perDevice.map((d) => [d.deviceId, d]));
  const list = state.devices.map((d) => {
    const used = perDevice[d.id];
    const info = el("div", {}, el("strong", {}, d.name), d.revokedAt ? " — " + t("devices.revoked") : "",
      el("div", { class: "hint" }, t("devices.lastSeen") + ": " + when(d.lastSeenAt) + " · " + t("devices.month") + ": " +
        eur((used ? used.costUsd : 0) * s.eurPerUsd) + " (" + (used ? used.requests : 0) + " " + t("spend.requests") + ")"));
    const actions = d.revokedAt ? [] : [
      el("button", { class: "secondary", onclick: () => rename(d) }, t("devices.rename")),
      el("button", { class: "danger", onclick: () => revoke(d) }, t("devices.revoke")),
    ];
    return el("div", { class: "device" + (d.revokedAt ? " revoked" : "") }, info, el("div", { class: "row", style: "margin-top:6px" }, actions));
  });
  $("devices").replaceChildren(...(list.length ? list : [el("p", {}, t("devices.none"))]));
  $("model").replaceChildren(...state.models.map((m) => el("option", { value: m }, m)));
  ["provider", "model", "compatModel", "compatInputUsd", "compatOutputUsd", "effort", "monthlyBudgetEur", "deviceMonthlyBudgetEur", "deviceDailyRequests", "deviceRequestsPerMinute", "eurPerUsd"]
    .forEach((k) => { $(k).value = s[k]; });
  $("compatState").textContent = t(state.compatConfigured ? "compat.ready" : "compat.missing");
  showProvider();
}

async function load() {
  state = await api("/admin/api/overview");
  $("login").classList.add("hidden");
  $("app").classList.remove("hidden");
  render();
}

async function rename(d) {
  const name = prompt(t("devices.newName"), d.name);
  if (!name) return;
  await api("/admin/api/devices/" + d.id + "/rename", { name });
  await load();
}

async function revoke(d) {
  if (!confirm(t("devices.confirmRevoke"))) return;
  await api("/admin/api/devices/" + d.id + "/revoke", {});
  await load();
}

$("loginButton").onclick = async () => {
  password = $("password").value;
  try { await load(); sessionStorage.setItem("nudgeAdmin", password); } catch (e) { if (e.message !== "unauthorized") $("loginError").textContent = t("error"); }
};
$("password").addEventListener("keydown", (e) => { if (e.key === "Enter") $("loginButton").click(); });
$("logout").onclick = () => { password = ""; showLogin(""); };

$("pairButton").onclick = async () => {
  try {
    const r = await api("/admin/api/pairing", { name: $("pairName").value });
    $("pairCode").textContent = r.code;
    $("pairExpiry").textContent = t("pair.expires") + " " + new Date(r.expiresAt).toLocaleTimeString(IT ? "it-IT" : "en-GB", { timeStyle: "short" });
    $("pairLink").href = r.link;
    $("pairServer").textContent = r.server;
    $("pairResult").classList.remove("hidden");
  } catch (e) { alert(t("error")); }
};

function showProvider() {
  $("compatFields").classList.toggle("hidden", $("provider").value !== "compat");
}
$("provider").onchange = showProvider;

$("saveSettings").onclick = async () => {
  const body = {};
  ["provider", "model", "compatModel", "effort"].forEach((k) => { body[k] = $(k).value; });
  ["compatInputUsd", "compatOutputUsd", "monthlyBudgetEur", "deviceMonthlyBudgetEur", "deviceDailyRequests", "deviceRequestsPerMinute", "eurPerUsd"]
    .forEach((k) => { body[k] = Number($(k).value); });
  try {
    await api("/admin/api/settings", body);
    await load();
    $("saved").textContent = t("settings.saved");
    setTimeout(() => { $("saved").textContent = ""; }, 3000);
  } catch (e) { alert(t("error")); }
};

if (password) load().catch(() => showLogin(""));
</script>
</body>
</html>`;
