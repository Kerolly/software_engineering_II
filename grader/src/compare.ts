// Compares a value produced by the child with the expected value, outside Python
// (docs/design/grader.md, section 2.1). The browser's Run uses the same rules, and
// tests/comparison-cases.json keeps the two in sync.

import type { Tree } from "./protocol.ts";
import type { Json } from "./types.ts";

/** Floats are equal when |a - b| <= max(1e-9 * max(|a|, |b|), 1e-9). */
export function closeEnough(a: number, b: number): boolean {
  if (a === b) return true;
  const tolerance = Math.max(1e-9 * Math.max(Math.abs(a), Math.abs(b)), 1e-9);
  return Math.abs(a - b) <= tolerance;
}

function isPlainObject(value: Json): value is { [key: string]: Json } {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

export function equals(actual: Tree, expected: Json): boolean {
  switch (actual[0]) {
    case "z":
      return expected === null;
    case "b":
      // A boolean is never equal to 1 or 0.
      return typeof expected === "boolean" && actual[1] === expected;
    case "n":
      // A Python int: exact when the expected value is an integer.
      if (typeof expected !== "number") return false;
      return Number.isInteger(expected) ? actual[1] === expected : closeEnough(actual[1], expected);
    case "r":
      return typeof expected === "number" && closeEnough(actual[1], expected);
    case "s":
      return typeof expected === "string" && actual[1] === expected;
    case "i":
    case "f":
      // Integers outside ±2^53, NaN and infinities are never equal to anything.
      return false;
    case "l": {
      // A tuple counts as a list.
      const items = actual[1];
      return Array.isArray(expected) && expected.length === items.length &&
        items.every((item, i) => equals(item, expected[i]));
    }
    case "d": {
      if (!isPlainObject(expected)) return false;
      const pairs = actual[1];
      const keys = Object.keys(expected);
      return keys.length === pairs.length &&
        pairs.every(([key, item]) => Object.hasOwn(expected, key) && equals(item, expected[key]));
    }
  }
}
