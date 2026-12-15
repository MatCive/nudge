import type { Settings } from "./settings";

/** Spend and request counts used to decide whether a device may ask now. */
export interface UsageSnapshot {
  monthCostUsdAll: number;
  monthCostUsdDevice: number;
  requestsToday: number;
  requestsLastMinute: number;
}

export type LimitDecision =
  | { ok: true }
  | { ok: false; code: "budget_exceeded" | "device_budget_exceeded" | "daily_limit" | "rate_limited"; status: number };

/** Pure rule: may this device send one more request? */
export function checkLimits(settings: Settings, usage: UsageSnapshot): LimitDecision {
  const toEur = (usd: number) => usd * settings.eurPerUsd;
  if (toEur(usage.monthCostUsdAll) >= settings.monthlyBudgetEur) {
    return { ok: false, code: "budget_exceeded", status: 402 };
  }
  if (settings.deviceMonthlyBudgetEur > 0 && toEur(usage.monthCostUsdDevice) >= settings.deviceMonthlyBudgetEur) {
    return { ok: false, code: "device_budget_exceeded", status: 402 };
  }
  if (usage.requestsToday >= settings.deviceDailyRequests) {
    return { ok: false, code: "daily_limit", status: 429 };
  }
  if (usage.requestsLastMinute >= settings.deviceRequestsPerMinute) {
    return { ok: false, code: "rate_limited", status: 429 };
  }
  return { ok: true };
}

/** "2026-12" for a time in milliseconds, UTC. */
export function monthKey(ms: number): string {
  return new Date(ms).toISOString().slice(0, 7);
}

/** Start of the UTC day containing ms. */
export function dayStart(ms: number): number {
  const d = new Date(ms);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate());
}
