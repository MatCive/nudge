/**
 * The provider-agnostic contract between the Nudge app and this proxy.
 * The app never talks to an AI provider directly: it sends a TutorRequest and reads a
 * stream of TutorEvents. Providers (Claude first) are adapters behind this contract.
 */

/** One turn of the conversation, as the app keeps it. Images are base64 JPEG, no data: prefix. */
export interface TutorMessage {
  role: "user" | "assistant";
  text: string;
  images?: string[];
}

export type SchoolLevel = "primary" | "lower_secondary" | "upper_secondary" | "university";
/** hints: only hints and questions; guide: step by step (default); explain: fuller explanations. */
export type HelpLevel = "hints" | "guide" | "explain";
export type Tone = "friendly" | "calm" | "playful";

/** Student profile set by the parent in the app (phase 4). Every field is optional. */
export interface StudentProfile {
  /** First name or nickname the tutor may use. Never logged or stored by the proxy. */
  nickname?: string;
  /** Age in years. */
  age?: number;
  schoolLevel?: SchoolLevel;
  /** Free text: track or kind of school, e.g. "liceo scientifico". */
  schoolTrack?: string;
  /** Year within the school level, e.g. 1..5 for Italian upper secondary. */
  schoolYear?: number;
  /** Subjects the student is studying. */
  subjects?: string[];
  /** Answer language as BCP-47, e.g. "it". Defaults to the request locale. */
  language?: string;
  tone?: Tone;
  helpLevel?: HelpLevel;
  /** Learning support: short sentences and simple words. */
  shortSentences?: boolean;
  /** Free text notes from the parent: difficulties, learning needs, goals. */
  notes?: string;
}

export interface TutorRequest {
  messages: TutorMessage[];
  profile?: StudentProfile;
  /** Device UI language, e.g. "it-IT". */
  locale?: string;
}

/** Token usage of one provider call, normalised across providers. */
export interface Usage {
  model: string;
  inputTokens: number;
  outputTokens: number;
  cacheReadTokens: number;
  cacheWriteTokens: number;
}

export type StopReason = "end" | "max_tokens" | "refusal" | "other";

/** What a provider adapter receives: already validated and with the system prompt built. */
export interface ProviderRequest {
  model: string;
  system: string;
  messages: TutorMessage[];
  effort: Effort;
  maxTokens: number;
}

export interface ProviderResult {
  usage: Usage;
  stopReason: StopReason;
}

export type Effort = "low" | "medium" | "high";

export interface TutorProvider {
  readonly id: string;
  /** Streams the answer: calls onText for each piece of text, resolves with the usage. */
  stream(request: ProviderRequest, onText: (text: string) => void, signal: AbortSignal): Promise<ProviderResult>;
}
