import type { ProviderRequest, ProviderResult, StopReason, TutorMessage, TutorProvider } from "../types";

/**
 * Adapter for any service that speaks the OpenAI "chat completions" format with streaming:
 * Google Gemini (its OpenAI-compatible endpoint), OpenAI itself, and model servers at home
 * such as Ollama or LM Studio (reached through a Cloudflare Tunnel, see docs/LOCAL_MODELS.md).
 * Plain fetch, no SDK: the format is small and stable.
 */
export interface CompatConfig {
  /** e.g. https://generativelanguage.googleapis.com/v1beta/openai/ */
  baseUrl: string;
  apiKey?: string;
  /** Cloudflare Access service token, when the home server sits behind Access. */
  accessClientId?: string;
  accessClientSecret?: string;
}

type ContentPart = { type: "text"; text: string } | { type: "image_url"; image_url: { url: string } };

export interface CompatMessage {
  role: "system" | "user" | "assistant";
  content: string | ContentPart[];
}

/** The conversation in chat-completions form: system first, images before the text. */
export function toCompatMessages(system: string, messages: TutorMessage[]): CompatMessage[] {
  const out: CompatMessage[] = [{ role: "system", content: system }];
  for (const m of messages) {
    if (m.role === "assistant") {
      out.push({ role: "assistant", content: m.text });
      continue;
    }
    const parts: ContentPart[] = (m.images ?? []).map((data) => ({
      type: "image_url",
      image_url: { url: `data:image/jpeg;base64,${data}` },
    }));
    if (m.text.trim() !== "") parts.push({ type: "text", text: m.text });
    out.push({ role: "user", content: parts });
  }
  return out;
}

export function compatStopReason(reason: string | null | undefined): StopReason {
  switch (reason) {
    case "stop":
      return "end";
    case "length":
      return "max_tokens";
    case "content_filter":
      return "refusal";
    default:
      return "other";
  }
}

/** Joins the base URL and the endpoint path, with or without a trailing slash. */
export function completionsUrl(baseUrl: string): string {
  return baseUrl.replace(/\/+$/, "") + "/chat/completions";
}

/** Reasoning effort names understood by these services. */
const EFFORT: Record<ProviderRequest["effort"], string> = { low: "low", medium: "medium", high: "high" };

export class HttpError extends Error {
  constructor(readonly status: number) {
    super(`Provider answered ${status}`);
    this.name = "HttpError";
  }
}

interface Chunk {
  model?: string;
  choices?: { delta?: { content?: string | null }; finish_reason?: string | null }[];
  usage?: { prompt_tokens?: number; completion_tokens?: number; prompt_tokens_details?: { cached_tokens?: number } } | null;
}

/** Reads a Server-Sent Events body and calls [onData] with each `data:` payload. */
export async function readSse(body: ReadableStream<Uint8Array>, onData: (data: string) => void): Promise<void> {
  const reader = body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = "";
  let data: string[] = [];
  const flushLine = (line: string) => {
    if (line === "") {
      if (data.length) onData(data.join("\n"));
      data = [];
    } else if (line.startsWith("data:")) {
      data.push(line.slice(5).replace(/^ /, ""));
    }
  };
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += value;
    let index: number;
    while ((index = buffer.search(/\r?\n/)) >= 0) {
      const line = buffer.slice(0, index);
      buffer = buffer.slice(buffer[index] === "\r" ? index + 2 : index + 1);
      flushLine(line);
    }
  }
  if (buffer !== "") flushLine(buffer);
  flushLine("");
}

export class OpenAICompatProvider implements TutorProvider {
  readonly id = "compat";

  constructor(
    private readonly config: CompatConfig,
    private readonly fetcher: typeof fetch = fetch,
  ) {}

  async stream(request: ProviderRequest, onText: (text: string) => void, signal: AbortSignal): Promise<ProviderResult> {
    const headers: Record<string, string> = { "content-type": "application/json" };
    if (this.config.apiKey) headers.authorization = `Bearer ${this.config.apiKey}`;
    if (this.config.accessClientId && this.config.accessClientSecret) {
      headers["cf-access-client-id"] = this.config.accessClientId;
      headers["cf-access-client-secret"] = this.config.accessClientSecret;
    }
    const payload = {
      model: request.model,
      messages: toCompatMessages(request.system, request.messages),
      max_tokens: request.maxTokens,
      reasoning_effort: EFFORT[request.effort] as string | undefined,
      stream: true,
      stream_options: { include_usage: true },
    };
    const post = () =>
      this.fetcher(completionsUrl(this.config.baseUrl), { method: "POST", headers, signal, body: JSON.stringify(payload) });
    let response = await post();
    if (response.status === 400) {
      // Models without reasoning reject `reasoning_effort` on some services: ask again without it.
      payload.reasoning_effort = undefined;
      response = await post();
    }
    if (!response.ok || !response.body) throw new HttpError(response.status);

    let model = request.model;
    let finish: string | null | undefined;
    let input = 0;
    let output = 0;
    let cached = 0;
    await readSse(response.body, (data) => {
      if (data === "[DONE]") return;
      let chunk: Chunk;
      try {
        chunk = JSON.parse(data) as Chunk;
      } catch {
        return;
      }
      if (chunk.model) model = chunk.model;
      for (const choice of chunk.choices ?? []) {
        const text = choice.delta?.content;
        if (text) onText(text);
        if (choice.finish_reason) finish = choice.finish_reason;
      }
      if (chunk.usage) {
        input = chunk.usage.prompt_tokens ?? input;
        output = chunk.usage.completion_tokens ?? output;
        cached = chunk.usage.prompt_tokens_details?.cached_tokens ?? cached;
      }
    });
    return {
      usage: { model, inputTokens: Math.max(0, input - cached), outputTokens: output, cacheReadTokens: cached, cacheWriteTokens: 0 },
      stopReason: compatStopReason(finish),
    };
  }
}
