import type { TutorProvider } from "../types";
import { ClaudeProvider } from "./claude";

export interface ProviderEnv {
  ANTHROPIC_API_KEY?: string;
}

/** Picks the adapter for a model id. Only Claude for now; phase 8 adds another provider. */
export function providerFor(model: string, env: ProviderEnv): TutorProvider {
  if (model.startsWith("claude-")) {
    if (!env.ANTHROPIC_API_KEY) throw new Error("ANTHROPIC_API_KEY is not set");
    return new ClaudeProvider(env.ANTHROPIC_API_KEY);
  }
  throw new Error(`No provider for model ${model}`);
}
