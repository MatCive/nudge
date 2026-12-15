import { ADMIN_PAGE } from "./adminPage";
import { handleAdminApi, type AdminEnv } from "./admin";
import { newDeviceToken, newId, normalisePairingCode, sha256Hex } from "./crypto";
import {
  consumePairingCode,
  createDevice,
  ensureSchema,
  findActiveDeviceByTokenHash,
  loadSettings,
  touchDevice,
  usageSnapshot,
  type Device,
} from "./db";
import { bearerToken, errorResponse, json, readJson } from "./http";
import { handleTutor, type TutorEnv } from "./tutor";

export interface Env extends TutorEnv, AdminEnv {}

async function authenticateDevice(request: Request, env: Env): Promise<Device | null> {
  const token = bearerToken(request);
  if (!token || !token.startsWith("ndg_")) return null;
  return findActiveDeviceByTokenHash(env.DB, await sha256Hex(token));
}

/** POST /v1/pair {code, deviceName?}: trades a one-time pairing code for a device token. */
async function handlePair(request: Request, env: Env): Promise<Response> {
  const body = (await readJson(request, 10_000).catch(() => ({}))) as { code?: unknown; deviceName?: unknown };
  const code = typeof body.code === "string" ? normalisePairingCode(body.code) : "";
  if (code.length !== 8) return errorResponse(400, "bad_code", "The code has 8 characters");
  const now = Date.now();
  const name = await consumePairingCode(env.DB, await sha256Hex(code), now);
  if (!name) {
    await new Promise((r) => setTimeout(r, 500));
    return errorResponse(403, "bad_code", "Unknown or expired code");
  }
  const deviceName =
    typeof body.deviceName === "string" && body.deviceName.trim() && name === "Tablet" ? body.deviceName.trim().slice(0, 60) : name;
  const token = newDeviceToken();
  const id = newId();
  await createDevice(env.DB, id, deviceName, await sha256Hex(token), now);
  return json(200, { token, deviceId: id, deviceName });
}

/** GET /v1/status: lets the app check its token and show the month's spend. */
async function handleStatus(env: Env, device: Device): Promise<Response> {
  const settings = await loadSettings(env.DB);
  const usage = await usageSnapshot(env.DB, device.id, Date.now());
  return json(200, {
    deviceName: device.name,
    model: settings.model,
    monthSpentEur: Math.round(usage.monthCostUsdAll * settings.eurPerUsd * 100) / 100,
    monthBudgetEur: settings.monthlyBudgetEur,
  });
}

async function route(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";

  if (path === "/" || path === "/health") return json(200, { service: "nudge-proxy", ok: true });

  if (path === "/admin" && request.method === "GET") {
    return new Response(ADMIN_PAGE, {
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "no-store",
        "content-security-policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'",
        "referrer-policy": "no-referrer",
      },
    });
  }

  await ensureSchema(env.DB);

  if (path.startsWith("/admin/api/")) return handleAdminApi(request, env, path);
  if (path === "/v1/pair" && request.method === "POST") return handlePair(request, env);

  if (path === "/v1/status" || path === "/v1/tutor") {
    const device = await authenticateDevice(request, env);
    if (!device) return errorResponse(401, "unauthorized", "Unknown or revoked device");
    ctx.waitUntil(touchDevice(env.DB, device.id, Date.now()).catch(() => undefined));
    if (path === "/v1/status" && request.method === "GET") return handleStatus(env, device);
    if (path === "/v1/tutor" && request.method === "POST") return handleTutor(request, env, ctx, device);
  }

  return errorResponse(404, "not_found", "Not found");
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const started = Date.now();
    let response: Response;
    try {
      response = await route(request, env, ctx);
    } catch (e) {
      console.log(`unhandled: ${e instanceof Error ? e.message : "unknown"}`);
      response = errorResponse(500, "server_error", "Something went wrong");
    }
    // Only method, path, status and time: never bodies, tokens or content.
    console.log(`${request.method} ${new URL(request.url).pathname} ${response.status} ${Date.now() - started}ms`);
    return response;
  },
} satisfies ExportedHandler<Env>;
