import { SELECTABLE_MODELS } from "./pricing";
import type { ProviderId } from "./providers";
import type { Effort } from "./types";

/** Settings the parent can change on the admin page, stored in D1. */
export interface Settings {
  /** Which adapter answers: Claude, or the OpenAI-compatible second provider (phase 8). */
  provider: ProviderId;
  /** Claude model. */
  model: string;
  /** Model name for the second provider, e.g. a Gemini model or a model on the home PC. */
  compatModel: string;
  /** Its price in US dollars per million input / output tokens (0 for a model at home). */
  compatInputUsd: number;
  compatOutputUsd: number;
  effort: Effort;
  /** Spending cap for all devices together, in euro per calendar month (UTC). */
  monthlyBudgetEur: number;
  /** Optional cap per device in euro per month; 0 = no per-device cap. */
  deviceMonthlyBudgetEur: number;
  /** Requests per device per day (UTC). */
  deviceDailyRequests: number;
  /** Requests per device per minute. */
  deviceRequestsPerMinute: number;
  /** Euro per US dollar, to show prices in euro. Approximate. */
  eurPerUsd: number;
}

export const DEFAULT_SETTINGS: Settings = {
  provider: "claude",
  model: "claude-opus-5-5",
  compatModel: "",
  compatInputUsd: 0,
  compatOutputUsd: 0,
  effort: "medium",
  monthlyBudgetEur: 30,
  deviceMonthlyBudgetEur: 0,
  deviceDailyRequests: 200,
  deviceRequestsPerMinute: 8,
  eurPerUsd: 0.86,
};

const EFFORTS: readonly Effort[] = ["low", "medium", "high"];

function num(value: unknown, fallback: number, min: number, max: number): number {
  const n = typeof value === "number" ? value : typeof value === "string" ? Number(value) : NaN;
  return Number.isFinite(n) && n >= min && n <= max ? n : fallback;
}

/** Merges stored or submitted values over the defaults, ignoring anything invalid. */
export function normaliseSettings(raw: Record<string, unknown>, base: Settings = DEFAULT_SETTINGS): Settings {
  const model =
    typeof raw.model === "string" && (SELECTABLE_MODELS as readonly string[]).includes(raw.model) ? raw.model : base.model;
  const effort = EFFORTS.includes(raw.effort as Effort) ? (raw.effort as Effort) : base.effort;
  const provider: ProviderId = raw.provider === "compat" || raw.provider === "claude" ? raw.provider : base.provider;
  const compatModel =
    typeof raw.compatModel === "string" && /^[\w.:/@-]{0,100}$/.test(raw.compatModel.trim()) ? raw.compatModel.trim() : base.compatModel;
  return {
    provider,
    model,
    compatModel,
    compatInputUsd: num(raw.compatInputUsd, base.compatInputUsd, 0, 1_000),
    compatOutputUsd: num(raw.compatOutputUsd, base.compatOutputUsd, 0, 1_000),
    effort,
    monthlyBudgetEur: num(raw.monthlyBudgetEur, base.monthlyBudgetEur, 0, 10_000),
    deviceMonthlyBudgetEur: num(raw.deviceMonthlyBudgetEur, base.deviceMonthlyBudgetEur, 0, 10_000),
    deviceDailyRequests: Math.round(num(raw.deviceDailyRequests, base.deviceDailyRequests, 1, 100_000)),
    deviceRequestsPerMinute: Math.round(num(raw.deviceRequestsPerMinute, base.deviceRequestsPerMinute, 1, 1_000)),
    eurPerUsd: num(raw.eurPerUsd, base.eurPerUsd, 0.1, 10),
  };
}

/** The model that answers with these settings. */
export function activeModel(settings: Settings): string {
  return settings.provider === "compat" ? settings.compatModel : settings.model;
}
