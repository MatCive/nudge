import Anthropic from "@anthropic-ai/sdk";
import { finishUsage, loadSettings, startUsage, usageSnapshot, type Device } from "./db";
import { errorResponse, readJson, sseEvent } from "./http";
import { checkLimits } from "./limits";
import { costUsd } from "./pricing";
import { buildSystemPrompt } from "./prompt";
import { providerFor, type ProviderEnv } from "./providers";
import type { Usage } from "./types";
import { parseTutorRequest, ValidationError } from "./validate";

/** Room for adaptive thinking plus a full answer. */
const MAX_OUTPUT_TOKENS = 16_000;
/** 8 images of ~0.5 MB in base64 plus text, with margin. */
const MAX_BODY_BYTES = 12 * 1024 * 1024;

export interface TutorEnv extends ProviderEnv {
  DB: D1Database;
}

/** Maps a provider failure to a stable code the app can translate. */
export function errorCode(error: unknown): string {
  if (error instanceof Anthropic.APIError) {
    if (error.status === 401 || error.status === 403) return "provider_auth";
    if (error.status === 429 || error.status === 529) return "provider_busy";
    if (error.status === 400) return "provider_rejected";
    return "provider_error";
  }
  return "provider_error";
}

/**
 * POST /v1/tutor: checks the request and the limits, then streams the tutor's answer as
 * Server-Sent Events:
 *   meta  {model}
 *   delta {text}                 (many)
 *   done  {stopReason, costEur, monthSpentEur, monthBudgetEur}
 *   error {code, message}        (instead of done)
 * Nothing of the conversation is stored or logged; only token counts and cost.
 */
export async function handleTutor(request: Request, env: TutorEnv, ctx: ExecutionContext, device: Device): Promise<Response> {
  let tutorRequest;
  try {
    tutorRequest = parseTutorRequest(await readJson(request, MAX_BODY_BYTES));
  } catch (e) {
    if (e instanceof ValidationError) return errorResponse(400, "bad_request", e.message);
    if (e instanceof RangeError) return errorResponse(413, "too_large", "The request is too large");
    return errorResponse(400, "bad_request", "The body is not valid JSON");
  }

  const settings = await loadSettings(env.DB);
  const now = Date.now();
  const snapshot = await usageSnapshot(env.DB, device.id, now);
  const decision = checkLimits(settings, snapshot);
  if (!decision.ok) return errorResponse(decision.status, decision.code, "Limit reached");

  const provider = providerFor(settings.model, env);
  const usageId = await startUsage(env.DB, device.id, settings.model, now);
  const toEur = (usd: number) => Math.round(usd * settings.eurPerUsd * 10_000) / 10_000;

  const { readable, writable } = new TransformStream<Uint8Array, Uint8Array>();
  const writer = writable.getWriter();
  const abort = new AbortController();
  // If the app goes away, stop generating (and paying for) the answer.
  const send = (event: string, data: unknown): Promise<void> =>
    writer.write(sseEvent(event, data)).catch(() => abort.abort());

  const work = (async () => {
    let usage: Usage = { model: settings.model, inputTokens: 0, outputTokens: 0, cacheReadTokens: 0, cacheWriteTokens: 0 };
    try {
      await send("meta", { model: settings.model });
      const result = await provider.stream(
        {
          model: settings.model,
          system: buildSystemPrompt(tutorRequest.profile, tutorRequest.locale),
          messages: tutorRequest.messages,
          effort: settings.effort,
          maxTokens: MAX_OUTPUT_TOKENS,
        },
        (text) => void send("delta", { text }),
        abort.signal,
      );
      usage = result.usage;
      const cost = costUsd(usage.model, usage);
      await finishUsage(env.DB, usageId, usage, cost, result.stopReason === "end" ? "ok" : result.stopReason);
      await send("done", {
        stopReason: result.stopReason,
        costEur: toEur(cost),
        monthSpentEur: toEur(snapshot.monthCostUsdAll + cost),
        monthBudgetEur: settings.monthlyBudgetEur,
      });
    } catch (e) {
      const cancelled = abort.signal.aborted;
      console.log(`tutor ${cancelled ? "cancelled" : "failed"}: ${e instanceof Error ? e.name : "unknown"}`);
      await finishUsage(env.DB, usageId, usage, 0, cancelled ? "cancelled" : "error").catch(() => undefined);
      if (!cancelled) await send("error", { code: errorCode(e), message: "The tutor could not answer" });
    } finally {
      await writer.close().catch(() => undefined);
    }
  })();
  ctx.waitUntil(work);

  return new Response(readable, {
    headers: {
      "content-type": "text/event-stream; charset=utf-8",
      "cache-control": "no-cache, no-store",
      "x-accel-buffering": "no",
    },
  });
}
