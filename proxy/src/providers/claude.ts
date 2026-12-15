import Anthropic from "@anthropic-ai/sdk";
import type { BetaContentBlockParam, BetaMessageParam } from "@anthropic-ai/sdk/resources/beta/messages/messages";
import type { ProviderRequest, ProviderResult, StopReason, TutorMessage, TutorProvider } from "../types";

/** Converts the app's conversation to Claude messages: images first, then the text. */
export function toClaudeMessages(messages: TutorMessage[]): BetaMessageParam[] {
  return messages.map((m) => {
    if (m.role === "assistant") return { role: "assistant", content: m.text };
    const content: BetaContentBlockParam[] = (m.images ?? []).map((data) => ({
      type: "image",
      source: { type: "base64", media_type: "image/jpeg", data },
    }));
    if (m.text.trim() !== "") content.push({ type: "text", text: m.text });
    return { role: "user", content };
  });
}

export function toStopReason(reason: string | null | undefined): StopReason {
  switch (reason) {
    case "end_turn":
    case "stop_sequence":
      return "end";
    case "max_tokens":
      return "max_tokens";
    case "refusal":
      return "refusal";
    default:
      return "other";
  }
}

/**
 * Claude adapter, with the official Anthropic SDK.
 *
 * - Adaptive thinking (always on for current models), depth set by `effort`. Thinking is not
 *   shown to the student and not kept in the conversation the app sends back: the app keeps
 *   only text, so the history is plain and stable.
 * - Prompt caching on: the conversation prefix (system prompt, images, earlier turns) is
 *   re-read at a fraction of the price on every follow-up question.
 * - Server-side fallback: if the model declines for policy reasons, the API retries on its
 *   default fallback model inside the same call.
 */
export class ClaudeProvider implements TutorProvider {
  readonly id = "claude";
  private readonly client: Anthropic;

  constructor(apiKey: string) {
    this.client = new Anthropic({ apiKey, maxRetries: 1 });
  }

  async stream(request: ProviderRequest, onText: (text: string) => void, signal: AbortSignal): Promise<ProviderResult> {
    const stream = this.client.beta.messages.stream(
      {
        model: request.model,
        max_tokens: request.maxTokens,
        system: request.system,
        messages: toClaudeMessages(request.messages),
        thinking: { type: "adaptive" },
        output_config: { effort: request.effort },
        cache_control: { type: "ephemeral" },
        betas: ["server-side-fallback-2026-07-01"],
        fallbacks: "default",
      },
      { signal },
    );
    stream.on("text", (delta) => onText(delta));
    const message = await stream.finalMessage();
    const u = message.usage;
    return {
      usage: {
        model: message.model,
        inputTokens: u.input_tokens,
        outputTokens: u.output_tokens,
        cacheReadTokens: u.cache_read_input_tokens ?? 0,
        cacheWriteTokens: u.cache_creation_input_tokens ?? 0,
      },
      stopReason: toStopReason(message.stop_reason),
    };
  }
}
