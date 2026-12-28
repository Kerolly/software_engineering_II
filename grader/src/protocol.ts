// What the child writes to stdout, one JSON line per message. Every line is untrusted: user code
// can write to stdout too. A line that does not match exactly is a protocol violation.

import type { Limits } from "./config.ts";
import type { ErrorInfo, Json } from "./types.ts";

/**
 * A returned value as the child encodes it: a tag and a payload, so an int, a float, a marker and
 * a real string cannot be confused.
 *   z: None   b: bool   n: int within ±2^53   r: float   s: str
 *   i: an int outside ±2^53, as text   f: nan, inf or -inf, as text
 *   l: list or tuple   d: dict with string keys, as [key, value] pairs
 */
export type Tree =
  | ["z"]
  | ["b", boolean]
  | ["n", number]
  | ["r", number]
  | ["s", string]
  | ["i", string]
  | ["f", string]
  | ["l", Tree[]]
  | ["d", [string, Tree][]];

export type ChildMessage =
  | { type: "ready" }
  | { type: "started" }
  | { type: "loaded" }
  | { type: "done" }
  | { type: "compileError"; error: ErrorInfo }
  | { type: "loadError"; error: ErrorInfo }
  | {
    type: "result";
    index: number;
    value: Tree | null;
    unsupported: string | null;
    error: ErrorInfo | null;
    stdout: string;
  };

export const TRUNCATED_MARKER = "\n[output truncated]";
const MAX_ERROR_TYPE = 100;
const MAX_ERROR_MESSAGE = 1000;
const MAX_UNSUPPORTED = 200;
const MAX_BIGINT_TEXT = 4400;
const SPECIAL_FLOATS = ["nan", "inf", "-inf"];

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function hasExactly(value: Record<string, unknown>, keys: string[]): boolean {
  const own = Object.keys(value);
  return own.length === keys.length && keys.every((key) => own.includes(key));
}

function parseError(value: unknown): ErrorInfo | null {
  if (!isObject(value) || !hasExactly(value, ["type", "message", "line"])) return null;
  const { type, message, line } = value;
  if (typeof type !== "string" || type.length === 0 || type.length > MAX_ERROR_TYPE) return null;
  if (typeof message !== "string" || message.length > MAX_ERROR_MESSAGE) return null;
  if (line !== null && !(Number.isSafeInteger(line) && (line as number) >= 1)) return null;
  return { type, message, line: line as number | null };
}

/** Checks the shape of a tree, its depth and that its numbers are what the tag says. */
export function isTree(value: unknown, maxDepth: number, depth = 0): value is Tree {
  if (!Array.isArray(value) || depth > maxDepth) return false;
  const [tag, payload] = value;
  switch (tag) {
    case "z":
      return value.length === 1;
    case "b":
      return value.length === 2 && typeof payload === "boolean";
    case "n":
      return value.length === 2 && Number.isSafeInteger(payload);
    case "r":
      return value.length === 2 && typeof payload === "number" && Number.isFinite(payload);
    case "s":
      return value.length === 2 && typeof payload === "string";
    case "i":
      return value.length === 2 && typeof payload === "string" && payload.length <= MAX_BIGINT_TEXT;
    case "f":
      return value.length === 2 && SPECIAL_FLOATS.includes(payload);
    case "l":
      return value.length === 2 && Array.isArray(payload) &&
        payload.every((item) => isTree(item, maxDepth, depth + 1));
    case "d": {
      if (value.length !== 2 || !Array.isArray(payload)) return false;
      const keys = new Set<string>();
      for (const pair of payload) {
        if (!Array.isArray(pair) || pair.length !== 2 || typeof pair[0] !== "string") return false;
        if (keys.has(pair[0])) return false;
        keys.add(pair[0]);
        if (!isTree(pair[1], maxDepth, depth + 1)) return false;
      }
      return true;
    }
    default:
      return false;
  }
}

/** The value shown to the user: plain JSON, with the markers as their text. */
export function display(tree: Tree): Json {
  switch (tree[0]) {
    case "z":
      return null;
    case "l":
      return tree[1].map(display);
    case "d":
      return Object.fromEntries(tree[1].map(([key, item]) => [key, display(item)]));
    default:
      return tree[1];
  }
}

/** Parses one line from the child. Returns null for anything that is not a valid message. */
export function parseChildLine(line: string, limits: Limits): ChildMessage | null {
  let value: unknown;
  try {
    value = JSON.parse(line);
  } catch {
    return null;
  }
  if (!isObject(value)) return null;
  switch (value.type) {
    case "ready":
    case "started":
    case "loaded":
    case "done":
      return hasExactly(value, ["type"]) ? { type: value.type } : null;
    case "compileError":
    case "loadError": {
      if (!hasExactly(value, ["type", "error"])) return null;
      const error = parseError(value.error);
      return error ? { type: value.type, error } : null;
    }
    case "result": {
      if (!hasExactly(value, ["type", "index", "value", "unsupported", "error", "stdout"])) return null;
      const { index, unsupported, stdout } = value;
      if (!Number.isSafeInteger(index)) return null;
      if (typeof stdout !== "string" || stdout.length > limits.stdoutChars + TRUNCATED_MARKER.length) return null;
      if (unsupported !== null && (typeof unsupported !== "string" || unsupported.length > MAX_UNSUPPORTED)) {
        return null;
      }
      let error: ErrorInfo | null = null;
      if (value.error !== null) {
        error = parseError(value.error);
        if (!error) return null;
      }
      let tree: Tree | null = null;
      if (value.value !== null) {
        // The size is checked by the caller, which turns it into "return value too large".
        if (!isTree(value.value, limits.valueDepth)) return null;
        tree = value.value;
      }
      // Exactly one outcome: a value, an unsupported type or an error.
      const outcomes = [tree !== null, unsupported !== null, error !== null].filter(Boolean).length;
      if (outcomes !== 1) return null;
      return {
        type: "result",
        index: index as number,
        value: tree,
        unsupported: unsupported as string | null,
        error,
        stdout,
      };
    }
    default:
      return null;
  }
}
