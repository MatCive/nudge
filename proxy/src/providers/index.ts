import type { TutorProvider } from "../types";
import { ClaudeProvider } from "./claude";
import { OpenAICompatProvider } from "./openaiCompat";

export interface ProviderEnv {
  ANTHROPIC_API_KEY?: string;
  /** Second provider (phase 8): any OpenAI-compatible chat completions endpoint. */
  COMPAT_BASE_URL?: string;
  COMPAT_API_KEY?: string;
  COMPAT_ACCESS_CLIENT_ID?: string;
  COMPAT_ACCESS_CLIENT_SECRET?: string;
}

export type ProviderId = "claude" | "compat";

export function compatConfigured(env: ProviderEnv): boolean {
  return !!env.COMPAT_BASE_URL;
}

/** Picks the adapter chosen on the admin page. */
export function providerFor(provider: ProviderId, env: ProviderEnv): TutorProvider {
  if (provider === "compat") {
    if (!env.COMPAT_BASE_URL) throw new Error("COMPAT_BASE_URL is not set");
    return new OpenAICompatProvider({
      baseUrl: env.COMPAT_BASE_URL,
      apiKey: env.COMPAT_API_KEY,
      accessClientId: env.COMPAT_ACCESS_CLIENT_ID,
      accessClientSecret: env.COMPAT_ACCESS_CLIENT_SECRET,
    });
  }
  if (!env.ANTHROPIC_API_KEY) throw new Error("ANTHROPIC_API_KEY is not set");
  return new ClaudeProvider(env.ANTHROPIC_API_KEY);
}
