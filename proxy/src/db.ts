import { dayStart, monthKey, type UsageSnapshot } from "./limits";
import { DEFAULT_SETTINGS, normaliseSettings, type Settings } from "./settings";
import type { Usage } from "./types";

/**
 * D1 storage. Holds devices, pairing codes, settings and token usage. It never holds
 * conversation content: no text, no images.
 */

const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS devices (
     id TEXT PRIMARY KEY,
     name TEXT NOT NULL,
     token_hash TEXT NOT NULL UNIQUE,
     created_at INTEGER NOT NULL,
     last_seen_at INTEGER,
     revoked_at INTEGER
   )`,
  `CREATE TABLE IF NOT EXISTS pairing_codes (
     code_hash TEXT PRIMARY KEY,
     name TEXT NOT NULL,
     expires_at INTEGER NOT NULL
   )`,
  `CREATE TABLE IF NOT EXISTS usage (
     id INTEGER PRIMARY KEY AUTOINCREMENT,
     device_id TEXT NOT NULL,
     at INTEGER NOT NULL,
     month TEXT NOT NULL,
     model TEXT NOT NULL,
     input_tokens INTEGER NOT NULL DEFAULT 0,
     output_tokens INTEGER NOT NULL DEFAULT 0,
     cache_read_tokens INTEGER NOT NULL DEFAULT 0,
     cache_write_tokens INTEGER NOT NULL DEFAULT 0,
     cost_usd REAL NOT NULL DEFAULT 0,
     status TEXT NOT NULL
   )`,
  `CREATE INDEX IF NOT EXISTS usage_month_device ON usage (month, device_id)`,
  `CREATE INDEX IF NOT EXISTS usage_device_at ON usage (device_id, at)`,
  `CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)`,
];

let schemaReady: Promise<void> | null = null;

/** Creates the tables on first use in this isolate. Cheap afterwards. */
export function ensureSchema(db: D1Database): Promise<void> {
  schemaReady ??= db
    .batch(SCHEMA.map((sql) => db.prepare(sql)))
    .then(() => undefined)
    .catch((e) => {
      schemaReady = null;
      throw e;
    });
  return schemaReady;
}

export interface Device {
  id: string;
  name: string;
  createdAt: number;
  lastSeenAt: number | null;
  revokedAt: number | null;
}

interface DeviceRow {
  id: string;
  name: string;
  created_at: number;
  last_seen_at: number | null;
  revoked_at: number | null;
}

const toDevice = (r: DeviceRow): Device => ({
  id: r.id,
  name: r.name,
  createdAt: r.created_at,
  lastSeenAt: r.last_seen_at,
  revokedAt: r.revoked_at,
});

export async function findActiveDeviceByTokenHash(db: D1Database, tokenHash: string): Promise<Device | null> {
  const row = await db
    .prepare("SELECT * FROM devices WHERE token_hash = ? AND revoked_at IS NULL")
    .bind(tokenHash)
    .first<DeviceRow>();
  return row ? toDevice(row) : null;
}

export async function touchDevice(db: D1Database, id: string, now: number): Promise<void> {
  await db.prepare("UPDATE devices SET last_seen_at = ? WHERE id = ?").bind(now, id).run();
}

export async function listDevices(db: D1Database): Promise<Device[]> {
  const { results } = await db.prepare("SELECT * FROM devices ORDER BY created_at DESC").all<DeviceRow>();
  return results.map(toDevice);
}

export async function createDevice(db: D1Database, id: string, name: string, tokenHash: string, now: number) {
  await db
    .prepare("INSERT INTO devices (id, name, token_hash, created_at) VALUES (?, ?, ?, ?)")
    .bind(id, name, tokenHash, now)
    .run();
}

export async function revokeDevice(db: D1Database, id: string, now: number): Promise<boolean> {
  const r = await db.prepare("UPDATE devices SET revoked_at = ? WHERE id = ? AND revoked_at IS NULL").bind(now, id).run();
  return (r.meta.changes ?? 0) > 0;
}

export async function renameDevice(db: D1Database, id: string, name: string): Promise<boolean> {
  const r = await db.prepare("UPDATE devices SET name = ? WHERE id = ?").bind(name, id).run();
  return (r.meta.changes ?? 0) > 0;
}

export async function savePairingCode(db: D1Database, codeHash: string, name: string, expiresAt: number, now: number) {
  await db.batch([
    db.prepare("DELETE FROM pairing_codes WHERE expires_at < ?").bind(now),
    db.prepare("INSERT INTO pairing_codes (code_hash, name, expires_at) VALUES (?, ?, ?)").bind(codeHash, name, expiresAt),
  ]);
}

/** Uses up a pairing code: returns the device name it was made for, or null if invalid/expired. */
export async function consumePairingCode(db: D1Database, codeHash: string, now: number): Promise<string | null> {
  const row = await db
    .prepare("DELETE FROM pairing_codes WHERE code_hash = ? RETURNING name, expires_at")
    .bind(codeHash)
    .first<{ name: string; expires_at: number }>();
  if (!row || row.expires_at < now) return null;
  return row.name;
}

export async function loadSettings(db: D1Database): Promise<Settings> {
  const { results } = await db.prepare("SELECT key, value FROM settings").all<{ key: string; value: string }>();
  const raw: Record<string, unknown> = {};
  for (const r of results) raw[r.key] = r.value;
  return normaliseSettings(raw, DEFAULT_SETTINGS);
}

export async function saveSettings(db: D1Database, settings: Settings): Promise<void> {
  await db.batch(
    Object.entries(settings).map(([key, value]) =>
      db
        .prepare("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")
        .bind(key, String(value)),
    ),
  );
}

export async function usageSnapshot(db: D1Database, deviceId: string, now: number): Promise<UsageSnapshot> {
  const month = monthKey(now);
  const [all, device, today, minute] = await db.batch<{ v: number | null }>([
    db.prepare("SELECT SUM(cost_usd) AS v FROM usage WHERE month = ?").bind(month),
    db.prepare("SELECT SUM(cost_usd) AS v FROM usage WHERE month = ? AND device_id = ?").bind(month, deviceId),
    db.prepare("SELECT COUNT(*) AS v FROM usage WHERE device_id = ? AND at >= ?").bind(deviceId, dayStart(now)),
    db.prepare("SELECT COUNT(*) AS v FROM usage WHERE device_id = ? AND at >= ?").bind(deviceId, now - 60_000),
  ]);
  const value = (r: D1Result<{ v: number | null }> | undefined) => r?.results[0]?.v ?? 0;
  return {
    monthCostUsdAll: value(all),
    monthCostUsdDevice: value(device),
    requestsToday: value(today),
    requestsLastMinute: value(minute),
  };
}

/** Records a request as started (counts towards rate limits straight away). Returns its id. */
export async function startUsage(db: D1Database, deviceId: string, model: string, now: number): Promise<number> {
  const row = await db
    .prepare("INSERT INTO usage (device_id, at, month, model, status) VALUES (?, ?, ?, ?, 'started') RETURNING id")
    .bind(deviceId, now, monthKey(now), model)
    .first<{ id: number }>();
  return row?.id ?? 0;
}

export async function finishUsage(db: D1Database, id: number, usage: Usage, costUsd: number, status: string) {
  await db
    .prepare(
      `UPDATE usage SET model = ?, input_tokens = ?, output_tokens = ?, cache_read_tokens = ?,
         cache_write_tokens = ?, cost_usd = ?, status = ? WHERE id = ?`,
    )
    .bind(usage.model, usage.inputTokens, usage.outputTokens, usage.cacheReadTokens, usage.cacheWriteTokens, costUsd, status, id)
    .run();
}

export interface MonthReport {
  month: string;
  totalCostUsd: number;
  requests: number;
  perDevice: { deviceId: string; requests: number; costUsd: number; inputTokens: number; outputTokens: number }[];
}

export async function monthReport(db: D1Database, month: string): Promise<MonthReport> {
  const { results } = await db
    .prepare(
      `SELECT device_id, COUNT(*) AS requests, SUM(cost_usd) AS cost, SUM(input_tokens + cache_read_tokens + cache_write_tokens) AS input,
         SUM(output_tokens) AS output
       FROM usage WHERE month = ? GROUP BY device_id`,
    )
    .bind(month)
    .all<{ device_id: string; requests: number; cost: number | null; input: number | null; output: number | null }>();
  const perDevice = results.map((r) => ({
    deviceId: r.device_id,
    requests: r.requests,
    costUsd: r.cost ?? 0,
    inputTokens: r.input ?? 0,
    outputTokens: r.output ?? 0,
  }));
  return {
    month,
    totalCostUsd: perDevice.reduce((s, d) => s + d.costUsd, 0),
    requests: perDevice.reduce((s, d) => s + d.requests, 0),
    perDevice,
  };
}
