import type { StudentProfile, TutorMessage, TutorRequest } from "./types";

export const LIMITS = {
  maxMessages: 60,
  maxTextChars: 8_000,
  maxImagesPerMessage: 4,
  maxImagesTotal: 8,
  /** Base64 characters per image: about 3 MB of JPEG, far above what the app sends. */
  maxImageBase64Chars: 4_000_000,
  maxProfileTextChars: 1_000,
} as const;

export class ValidationError extends Error {}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function optionalString(value: unknown, field: string, max: number = LIMITS.maxProfileTextChars): string | undefined {
  if (value === undefined || value === null || value === "") return undefined;
  if (typeof value !== "string") throw new ValidationError(`${field} must be a string`);
  return value.slice(0, max);
}

function optionalNumber(value: unknown, field: string, min: number, max: number): number | undefined {
  if (value === undefined || value === null) return undefined;
  if (typeof value !== "number" || !Number.isFinite(value) || value < min || value > max) {
    throw new ValidationError(`${field} must be a number between ${min} and ${max}`);
  }
  return Math.round(value);
}

const BASE64 = /^[A-Za-z0-9+/]+={0,2}$/;

function parseMessage(value: unknown, index: number): TutorMessage {
  if (!isObject(value)) throw new ValidationError(`messages[${index}] must be an object`);
  const role = value.role;
  if (role !== "user" && role !== "assistant") throw new ValidationError(`messages[${index}].role is invalid`);
  const text = typeof value.text === "string" ? value.text : "";
  if (text.length > LIMITS.maxTextChars) throw new ValidationError(`messages[${index}].text is too long`);
  let images: string[] | undefined;
  if (value.images !== undefined) {
    if (role !== "user") throw new ValidationError(`messages[${index}]: only the student can send images`);
    if (!Array.isArray(value.images)) throw new ValidationError(`messages[${index}].images must be a list`);
    if (value.images.length > LIMITS.maxImagesPerMessage) {
      throw new ValidationError(`messages[${index}] has too many images`);
    }
    images = value.images.map((image, i) => {
      if (typeof image !== "string" || image.length === 0 || image.length > LIMITS.maxImageBase64Chars) {
        throw new ValidationError(`messages[${index}].images[${i}] is invalid`);
      }
      if (!BASE64.test(image)) throw new ValidationError(`messages[${index}].images[${i}] is not base64`);
      return image;
    });
    if (images.length === 0) images = undefined;
  }
  if (text.trim() === "" && !images) throw new ValidationError(`messages[${index}] is empty`);
  return images ? { role, text, images } : { role, text };
}

function oneOf<T extends string>(value: unknown, allowed: readonly T[]): T | undefined {
  return allowed.includes(value as T) ? (value as T) : undefined;
}

const SCHOOL_LEVELS = ["primary", "lower_secondary", "upper_secondary", "university"] as const;
const HELP_LEVELS = ["hints", "guide", "explain"] as const;
const TONES = ["friendly", "calm", "playful"] as const;

function parseProfile(value: unknown): StudentProfile | undefined {
  if (value === undefined || value === null) return undefined;
  if (!isObject(value)) throw new ValidationError("profile must be an object");
  const subjects = Array.isArray(value.subjects)
    ? value.subjects.filter((s): s is string => typeof s === "string" && s.trim() !== "").slice(0, 30).map((s) => s.slice(0, 60))
    : undefined;
  const profile: StudentProfile = {
    nickname: optionalString(value.nickname, "profile.nickname", 40),
    age: optionalNumber(value.age, "profile.age", 6, 99),
    schoolLevel: oneOf(value.schoolLevel, SCHOOL_LEVELS),
    schoolTrack: optionalString(value.schoolTrack, "profile.schoolTrack", 80),
    schoolYear: optionalNumber(value.schoolYear, "profile.schoolYear", 1, 13),
    subjects: subjects && subjects.length > 0 ? subjects : undefined,
    language: optionalString(value.language, "profile.language", 20),
    tone: oneOf(value.tone, TONES),
    helpLevel: oneOf(value.helpLevel, HELP_LEVELS),
    shortSentences: value.shortSentences === true ? true : undefined,
    notes: optionalString(value.notes, "profile.notes"),
  };
  // Drop empty fields so the same profile always gives the same prompt.
  for (const key of Object.keys(profile) as (keyof StudentProfile)[]) {
    if (profile[key] === undefined) delete profile[key];
  }
  return Object.keys(profile).length > 0 ? profile : undefined;
}

/** Checks the shape and size of a request from the app. Throws ValidationError. */
export function parseTutorRequest(body: unknown): TutorRequest {
  if (!isObject(body)) throw new ValidationError("body must be a JSON object");
  if (!Array.isArray(body.messages) || body.messages.length === 0) {
    throw new ValidationError("messages must be a non-empty list");
  }
  if (body.messages.length > LIMITS.maxMessages) throw new ValidationError("the conversation is too long");
  const messages = body.messages.map(parseMessage);
  if (messages[0]?.role !== "user") throw new ValidationError("the conversation must start with the student");
  if (messages[messages.length - 1]?.role !== "user") throw new ValidationError("the last message must be the student's");
  for (let i = 1; i < messages.length; i++) {
    if (messages[i]?.role === messages[i - 1]?.role) throw new ValidationError("roles must alternate");
  }
  const totalImages = messages.reduce((n, m) => n + (m.images?.length ?? 0), 0);
  if (totalImages > LIMITS.maxImagesTotal) throw new ValidationError("too many images in the conversation");
  return {
    messages,
    profile: parseProfile(body.profile),
    locale: optionalString(body.locale, "locale", 20),
  };
}
