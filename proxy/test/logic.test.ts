import { describe, expect, it } from "vitest";
import { pairingLink, previousMonth } from "../src/admin";
import { newDeviceToken, newPairingCode, normalisePairingCode, secretEquals } from "../src/crypto";
import { checkLimits, dayStart, monthKey } from "../src/limits";
import { costUsd, priceFor } from "../src/pricing";
import { buildSystemPrompt, languageName } from "../src/prompt";
import { toClaudeMessages, toStopReason } from "../src/providers/claude";
import { DEFAULT_SETTINGS, normaliseSettings } from "../src/settings";
import { parseTutorRequest, ValidationError } from "../src/validate";

const IMG = "/9j/4AAQSkZJRgABAQ==";

describe("parseTutorRequest", () => {
  it("accepts a first question with an image", () => {
    const r = parseTutorRequest({ messages: [{ role: "user", text: "Help", images: [IMG] }], locale: "it-IT" });
    expect(r.messages[0]?.images).toEqual([IMG]);
    expect(r.locale).toBe("it-IT");
  });

  it("rejects conversations that do not end with the student", () => {
    expect(() =>
      parseTutorRequest({ messages: [{ role: "user", text: "a" }, { role: "assistant", text: "b" }] }),
    ).toThrow(ValidationError);
  });

  it("rejects roles that do not alternate", () => {
    expect(() => parseTutorRequest({ messages: [{ role: "user", text: "a" }, { role: "user", text: "b" }] })).toThrow(
      ValidationError,
    );
  });

  it("rejects images from the assistant, non-base64 images and empty messages", () => {
    expect(() =>
      parseTutorRequest({ messages: [{ role: "user", text: "a" }, { role: "assistant", text: "b", images: [IMG] }, { role: "user", text: "c" }] }),
    ).toThrow(ValidationError);
    expect(() => parseTutorRequest({ messages: [{ role: "user", text: "a", images: ["not base64!"] }] })).toThrow(ValidationError);
    expect(() => parseTutorRequest({ messages: [{ role: "user", text: "  " }] })).toThrow(ValidationError);
  });

  it("limits the number of images", () => {
    const many = Array.from({ length: 5 }, () => IMG);
    expect(() => parseTutorRequest({ messages: [{ role: "user", text: "a", images: many }] })).toThrow(ValidationError);
  });

  it("keeps valid profile fields and drops empty ones", () => {
    const r = parseTutorRequest({
      messages: [{ role: "user", text: "a" }],
      profile: { age: 15, schoolYear: 2, subjects: ["Matematica", ""], notes: "", helpLevel: "explain", tone: "weird", schoolLevel: "upper_secondary" },
    });
    expect(r.profile).toEqual({ age: 15, schoolYear: 2, subjects: ["Matematica"], helpLevel: "explain", schoolLevel: "upper_secondary" });
  });
});

describe("limits", () => {
  const usage = { monthCostUsdAll: 0, monthCostUsdDevice: 0, requestsToday: 0, requestsLastMinute: 0 };

  it("allows a request under every limit", () => {
    expect(checkLimits(DEFAULT_SETTINGS, usage)).toEqual({ ok: true });
  });

  it("stops at the monthly budget, converted to euro", () => {
    const atBudget = DEFAULT_SETTINGS.monthlyBudgetEur / DEFAULT_SETTINGS.eurPerUsd;
    expect(checkLimits(DEFAULT_SETTINGS, { ...usage, monthCostUsdAll: atBudget * 1.0001 })).toMatchObject({ code: "budget_exceeded" });
    expect(checkLimits(DEFAULT_SETTINGS, { ...usage, monthCostUsdAll: atBudget * 0.99 })).toEqual({ ok: true });
  });

  it("applies the per-device budget only when set", () => {
    const s = { ...DEFAULT_SETTINGS, deviceMonthlyBudgetEur: 5 };
    expect(checkLimits(s, { ...usage, monthCostUsdDevice: 10 })).toMatchObject({ code: "device_budget_exceeded" });
    expect(checkLimits(DEFAULT_SETTINGS, { ...usage, monthCostUsdDevice: 10 })).toEqual({ ok: true });
  });

  it("rate limits per day and per minute", () => {
    expect(checkLimits(DEFAULT_SETTINGS, { ...usage, requestsToday: 200 })).toMatchObject({ code: "daily_limit" });
    expect(checkLimits(DEFAULT_SETTINGS, { ...usage, requestsLastMinute: 8 })).toMatchObject({ code: "rate_limited" });
  });

  it("computes UTC month and day", () => {
    const t = Date.UTC(2026, 11, 14, 23, 30);
    expect(monthKey(t)).toBe("2026-12");
    expect(dayStart(t)).toBe(Date.UTC(2026, 11, 14));
    expect(previousMonth("2026-01")).toBe("2025-12");
  });
});

describe("pricing", () => {
  it("prices Opus 5.5 tokens", () => {
    const cost = costUsd("claude-opus-5-5", { inputTokens: 1_000_000, outputTokens: 1_000_000, cacheReadTokens: 0, cacheWriteTokens: 0 });
    expect(cost).toBeCloseTo(24);
  });

  it("prices unknown models conservatively", () => {
    expect(priceFor("some-new-model").output).toBeGreaterThanOrEqual(priceFor("claude-opus-5-5").output);
  });
});

describe("settings", () => {
  it("ignores invalid values and unknown models", () => {
    const s = normaliseSettings({ model: "gpt-x", effort: "extreme", monthlyBudgetEur: "-1", deviceDailyRequests: "50" });
    expect(s.model).toBe(DEFAULT_SETTINGS.model);
    expect(s.effort).toBe(DEFAULT_SETTINGS.effort);
    expect(s.monthlyBudgetEur).toBe(DEFAULT_SETTINGS.monthlyBudgetEur);
    expect(s.deviceDailyRequests).toBe(50);
  });

  it("accepts a cheaper model", () => {
    expect(normaliseSettings({ model: "claude-sonnet-5-5" }).model).toBe("claude-sonnet-5-5");
  });
});

describe("pairing and tokens", () => {
  it("makes readable codes that survive loose typing", () => {
    const code = newPairingCode();
    expect(code).toMatch(/^[A-Z2-9]{4}-[A-Z2-9]{4}$/);
    expect(normalisePairingCode(code.toLowerCase().replace("-", " "))).toBe(code.replace("-", ""));
  });

  it("makes long random device tokens", () => {
    const a = newDeviceToken();
    expect(a).toMatch(/^ndg_[A-Za-z0-9_-]{43}$/);
    expect(a).not.toBe(newDeviceToken());
  });

  it("compares secrets", async () => {
    expect(await secretEquals("abc", "abc")).toBe(true);
    expect(await secretEquals("abc", "abd")).toBe(false);
  });

  it("builds an intent link for the app", () => {
    expect(pairingLink("https://x.workers.dev", "AB12-CD34")).toBe(
      "intent://pair?server=https%3A%2F%2Fx.workers.dev&code=AB12-CD34#Intent;scheme=nudge;package=app.nudge.tutor;end",
    );
  });
});

describe("prompt", () => {
  it("answers in Italian by default", () => {
    expect(languageName(undefined)).toBe("Italian");
    expect(languageName("en-GB")).toBe("English");
    expect(buildSystemPrompt(undefined, "it-IT")).toContain("Always answer in Italian");
  });

  it("changes with the profile", () => {
    const hints = buildSystemPrompt({ helpLevel: "hints", age: 14, schoolLevel: "lower_secondary", schoolYear: 3 }, "it");
    const explain = buildSystemPrompt({ helpLevel: "explain", age: 17, schoolLevel: "upper_secondary", schoolTrack: "liceo scientifico" }, "it");
    expect(hints).toContain("hints only");
    expect(hints).toContain("scuola media");
    expect(explain).toContain("full explanations");
    expect(explain).toContain("liceo scientifico");
    expect(buildSystemPrompt(undefined, "it")).toContain("step by step");
  });

  it("includes minors' safety rules and support numbers", () => {
    const p = buildSystemPrompt(undefined, "it");
    expect(p).toContain("Telefono Azzurro 19696");
    expect(p).toContain("You are an AI tutor");
  });

  it("adds learning support and parent notes", () => {
    const p = buildSystemPrompt({ shortSentences: true, notes: "DSA: dislessia", nickname: "Ale" }, "it");
    expect(p).toContain("short sentences");
    expect(p).toContain("DSA: dislessia");
    expect(p).toContain("call the student Ale");
  });

  it("is stable for the same input (prompt caching)", () => {
    expect(buildSystemPrompt({ age: 15 }, "it")).toBe(buildSystemPrompt({ age: 15 }, "it"));
  });
});

describe("Claude adapter", () => {
  it("puts images before the text", () => {
    const [m] = toClaudeMessages([{ role: "user", text: "Q", images: [IMG] }]);
    expect(m).toEqual({
      role: "user",
      content: [
        { type: "image", source: { type: "base64", media_type: "image/jpeg", data: IMG } },
        { type: "text", text: "Q" },
      ],
    });
  });

  it("maps stop reasons", () => {
    expect(toStopReason("end_turn")).toBe("end");
    expect(toStopReason("refusal")).toBe("refusal");
    expect(toStopReason("pause_turn")).toBe("other");
  });
});
