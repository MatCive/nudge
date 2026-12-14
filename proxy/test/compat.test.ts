import { describe, expect, it } from "vitest";
import {
  compatStopReason,
  completionsUrl,
  HttpError,
  OpenAICompatProvider,
  readSse,
  toCompatMessages,
} from "../src/providers/openaiCompat";
import { costUsd } from "../src/pricing";
import { activeModel, DEFAULT_SETTINGS, normaliseSettings } from "../src/settings";
import { errorCode } from "../src/tutor";

function streamOf(text: string, pieces = 7): ReadableStream<Uint8Array> {
  const bytes = new TextEncoder().encode(text);
  const size = Math.ceil(bytes.length / pieces);
  return new ReadableStream({
    start(controller) {
      for (let i = 0; i < bytes.length; i += size) controller.enqueue(bytes.slice(i, i + size));
      controller.close();
    },
  });
}

describe("OpenAI-compatible provider", () => {
  it("builds chat-completions messages with images first", () => {
    const out = toCompatMessages("SYS", [
      { role: "user", text: "Aiuto", images: ["QUJD"] },
      { role: "assistant", text: "Certo" },
    ]);
    expect(out[0]).toEqual({ role: "system", content: "SYS" });
    expect(out[1]).toEqual({
      role: "user",
      content: [
        { type: "image_url", image_url: { url: "data:image/jpeg;base64,QUJD" } },
        { type: "text", text: "Aiuto" },
      ],
    });
    expect(out[2]).toEqual({ role: "assistant", content: "Certo" });
  });

  it("joins URLs and maps stop reasons", () => {
    expect(completionsUrl("https://x.example/v1beta/openai/")).toBe("https://x.example/v1beta/openai/chat/completions");
    expect(completionsUrl("https://x.example/v1")).toBe("https://x.example/v1/chat/completions");
    expect(compatStopReason("stop")).toBe("end");
    expect(compatStopReason("length")).toBe("max_tokens");
    expect(compatStopReason("content_filter")).toBe("refusal");
    expect(compatStopReason(undefined)).toBe("other");
  });

  it("reads SSE split anywhere, with CRLF", async () => {
    const seen: string[] = [];
    await readSse(streamOf('data: {"a":1}\r\n\r\ndata: [DONE]\n\n'), (d) => seen.push(d));
    expect(seen).toEqual(['{"a":1}', "[DONE]"]);
  });

  it("streams text and reports usage", async () => {
    const body =
      'data: {"model":"m1","choices":[{"delta":{"content":"Ci"}}]}\n\n' +
      'data: {"choices":[{"delta":{"content":"ao"},"finish_reason":"stop"}]}\n\n' +
      'data: {"choices":[],"usage":{"prompt_tokens":100,"completion_tokens":5,"prompt_tokens_details":{"cached_tokens":40}}}\n\n' +
      "data: [DONE]\n\n";
    let sent: { url: string; init: RequestInit } | undefined;
    const fakeFetch = (async (url: string, init: RequestInit) => {
      sent = { url, init };
      return new Response(streamOf(body), { status: 200 });
    }) as unknown as typeof fetch;
    const provider = new OpenAICompatProvider(
      { baseUrl: "https://home.example/v1", apiKey: "k", accessClientId: "id", accessClientSecret: "secret" },
      fakeFetch,
    );
    let text = "";
    const result = await provider.stream(
      { model: "m0", system: "S", messages: [{ role: "user", text: "Q" }], effort: "medium", maxTokens: 100 },
      (t) => (text += t),
      new AbortController().signal,
    );
    expect(text).toBe("Ciao");
    expect(result.stopReason).toBe("end");
    expect(result.usage).toEqual({ model: "m1", inputTokens: 60, outputTokens: 5, cacheReadTokens: 40, cacheWriteTokens: 0 });
    expect(sent?.url).toBe("https://home.example/v1/chat/completions");
    const headers = sent?.init.headers as Record<string, string>;
    expect(headers.authorization).toBe("Bearer k");
    expect(headers["cf-access-client-id"]).toBe("id");
    const payload = JSON.parse(String(sent?.init.body));
    expect(payload.stream).toBe(true);
    expect(payload.model).toBe("m0");
  });

  it("turns HTTP errors into app error codes", async () => {
    const provider = new OpenAICompatProvider({ baseUrl: "https://x.example" }, (async () =>
      new Response("no", { status: 401 })) as unknown as typeof fetch);
    const error = await provider
      .stream({ model: "m", system: "", messages: [], effort: "low", maxTokens: 1 }, () => undefined, new AbortController().signal)
      .catch((e) => e);
    expect(error).toBeInstanceOf(HttpError);
    expect(errorCode(error)).toBe("provider_auth");
    expect(errorCode(new HttpError(429))).toBe("provider_busy");
  });
});

describe("provider settings", () => {
  it("accepts the second provider and its price", () => {
    const s = normaliseSettings({ provider: "compat", compatModel: " gemma3:12b ", compatInputUsd: 0.5, compatOutputUsd: "2" });
    expect(s.provider).toBe("compat");
    expect(activeModel(s)).toBe("gemma3:12b");
    expect(s.compatOutputUsd).toBe(2);
    expect(costUsd("gemma3:12b", { inputTokens: 1_000_000, outputTokens: 1_000_000, cacheReadTokens: 0, cacheWriteTokens: 0 }, {
      input: s.compatInputUsd, output: s.compatOutputUsd, cacheRead: 0, cacheWrite: 0,
    })).toBeCloseTo(2.5);
  });

  it("rejects bad values", () => {
    const s = normaliseSettings({ provider: "other", compatModel: "bad model; drop" });
    expect(s.provider).toBe(DEFAULT_SETTINGS.provider);
    expect(s.compatModel).toBe("");
    expect(activeModel(s)).toBe("claude-opus-5-5");
  });
});
