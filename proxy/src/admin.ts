import { newPairingCode, normalisePairingCode, secretEquals, sha256Hex } from "./crypto";
import {
  listDevices,
  loadSettings,
  monthReport,
  renameDevice,
  revokeDevice,
  saveSettings,
  savePairingCode,
} from "./db";
import { bearerToken, errorResponse, json, readJson } from "./http";
import { monthKey } from "./limits";
import { SELECTABLE_MODELS } from "./pricing";
import { normaliseSettings } from "./settings";

export interface AdminEnv {
  DB: D1Database;
  ADMIN_PASSWORD?: string;
  COMPAT_BASE_URL?: string;
}

const PAIRING_MINUTES = 15;

/** The month before "2026-12" is "2026-11". */
export function previousMonth(month: string): string {
  const [y, m] = month.split("-").map(Number) as [number, number];
  const d = new Date(Date.UTC(y, m - 2, 1));
  return d.toISOString().slice(0, 7);
}

/**
 * Link that opens Ipazia on the tablet and pairs it (Chrome and Samsung Internet).
 * No package in the link: both the test build (app.nudge.tutor) and the Play build
 * (app.ipazia.tutor) handle nudge://pair, and Android lets the user pick if both are installed.
 */
export function pairingLink(origin: string, code: string): string {
  const query = `server=${encodeURIComponent(origin)}&code=${encodeURIComponent(code)}`;
  return `intent://pair?${query}#Intent;scheme=nudge;end`;
}

async function isAdmin(request: Request, env: AdminEnv): Promise<boolean> {
  const given = bearerToken(request);
  if (!given || !env.ADMIN_PASSWORD) return false;
  return secretEquals(given, env.ADMIN_PASSWORD);
}

/** JSON API behind the admin page. All routes need the admin password as a Bearer token. */
export async function handleAdminApi(request: Request, env: AdminEnv, path: string): Promise<Response> {
  if (!env.ADMIN_PASSWORD) return errorResponse(503, "not_configured", "ADMIN_PASSWORD is not set");
  if (!(await isAdmin(request, env))) {
    // Slow down password guessing.
    await new Promise((r) => setTimeout(r, 800));
    return errorResponse(401, "unauthorized", "Wrong password");
  }
  const now = Date.now();

  if (request.method === "GET" && path === "/admin/api/overview") {
    const month = monthKey(now);
    const [settings, devices, current, previous] = await Promise.all([
      loadSettings(env.DB),
      listDevices(env.DB),
      monthReport(env.DB, month),
      monthReport(env.DB, previousMonth(month)),
    ]);
    // Only whether the second provider is set up, never its address or keys.
    const compatConfigured = !!env.COMPAT_BASE_URL;
    return json(200, { settings, models: SELECTABLE_MODELS, compatConfigured, devices, current, previous });
  }

  if (request.method === "POST" && path === "/admin/api/pairing") {
    const body = (await readJson(request, 10_000).catch(() => ({}))) as { name?: unknown };
    const name = typeof body.name === "string" && body.name.trim() ? body.name.trim().slice(0, 60) : "Tablet";
    const code = newPairingCode();
    const expiresAt = now + PAIRING_MINUTES * 60_000;
    await savePairingCode(env.DB, await sha256Hex(normalisePairingCode(code)), name, expiresAt, now);
    const origin = new URL(request.url).origin;
    return json(200, { code, name, expiresAt, server: origin, link: pairingLink(origin, code) });
  }

  if (request.method === "POST" && path === "/admin/api/settings") {
    const body = await readJson(request, 10_000).catch(() => null);
    if (typeof body !== "object" || body === null) return errorResponse(400, "bad_request", "Invalid settings");
    const settings = normaliseSettings(body as Record<string, unknown>, await loadSettings(env.DB));
    await saveSettings(env.DB, settings);
    return json(200, { settings });
  }

  const deviceMatch = /^\/admin\/api\/devices\/([0-9a-f-]{36})\/(revoke|rename)$/.exec(path);
  if (request.method === "POST" && deviceMatch) {
    const [, id, action] = deviceMatch as unknown as [string, string, string];
    if (action === "revoke") {
      return (await revokeDevice(env.DB, id, now)) ? json(200, { ok: true }) : errorResponse(404, "not_found", "No such device");
    }
    const body = (await readJson(request, 10_000).catch(() => ({}))) as { name?: unknown };
    const name = typeof body.name === "string" ? body.name.trim().slice(0, 60) : "";
    if (!name) return errorResponse(400, "bad_request", "Name required");
    return (await renameDevice(env.DB, id, name)) ? json(200, { ok: true }) : errorResponse(404, "not_found", "No such device");
  }

  return errorResponse(404, "not_found", "Unknown admin route");
}
