// Validation of POST /grade. Anything unexpected is a 400: unknown fields, too many tests, a value
// that is not plain JSON. The backend is the only caller, so an invalid request is its bug.

import type { Limits } from "./config.ts";
import type { GradeRequest, Json, TestCase } from "./types.ts";

export type Validation = { ok: true; request: GradeRequest } | { ok: false; reason: string };

const REQUEST_ID = /^[A-Za-z0-9._-]{1,100}$/;
const IDENTIFIER = /^[A-Za-z_][A-Za-z0-9_]{0,63}$/;
const PYTHON_KEYWORDS = new Set([
  "False",
  "None",
  "True",
  "and",
  "as",
  "assert",
  "async",
  "await",
  "break",
  "class",
  "continue",
  "def",
  "del",
  "elif",
  "else",
  "except",
  "finally",
  "for",
  "from",
  "global",
  "if",
  "import",
  "in",
  "is",
  "lambda",
  "nonlocal",
  "not",
  "or",
  "pass",
  "raise",
  "return",
  "try",
  "while",
  "with",
  "yield",
]);
/** Nesting of the arguments and the expected values, as for returned values. */
const MAX_JSON_DEPTH = 32;

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function unknownField(value: Record<string, unknown>, allowed: string[]): string | null {
  return Object.keys(value).find((key) => !allowed.includes(key)) ?? null;
}

/** Plain JSON within the depth limit, with integers that JavaScript and Python agree on. */
export function plainJsonProblem(value: unknown, depth = 0): string | null {
  if (depth > MAX_JSON_DEPTH) return "nested too deeply";
  if (value === null || typeof value === "boolean" || typeof value === "string") return null;
  if (typeof value === "number") {
    if (!Number.isFinite(value)) return "not a finite number";
    if (Number.isInteger(value) && !Number.isSafeInteger(value)) return "an integer outside ±2^53";
    return null;
  }
  if (Array.isArray(value)) {
    for (const item of value) {
      const problem = plainJsonProblem(item, depth + 1);
      if (problem) return problem;
    }
    return null;
  }
  if (isObject(value)) {
    for (const item of Object.values(value)) {
      const problem = plainJsonProblem(item, depth + 1);
      if (problem) return problem;
    }
    return null;
  }
  return "not plain JSON";
}

export function validateGradeRequest(body: unknown, limits: Limits): Validation {
  const fail = (reason: string): Validation => ({ ok: false, reason });
  if (!isObject(body)) return fail("the body must be a JSON object");

  const extra = unknownField(body, ["requestId", "language", "entryPoint", "code", "tests"]);
  if (extra) return fail(`unknown field: ${extra}`);

  const { requestId, language, entryPoint, code, tests } = body;
  if (typeof requestId !== "string" || !REQUEST_ID.test(requestId)) {
    return fail("requestId must be 1 to 100 letters, digits, '.', '_' or '-'");
  }
  if (language !== "PYTHON") return fail("language must be PYTHON");
  if (typeof entryPoint !== "string" || !IDENTIFIER.test(entryPoint) || PYTHON_KEYWORDS.has(entryPoint)) {
    return fail("entryPoint must be a Python identifier");
  }
  if (typeof code !== "string") return fail("code must be a string");
  if (new TextEncoder().encode(code).length > limits.codeBytes) {
    return fail(`code is larger than ${limits.codeBytes} bytes`);
  }
  if (!Array.isArray(tests) || tests.length === 0) return fail("tests must be a non-empty array");
  if (tests.length > limits.maxTests) return fail(`at most ${limits.maxTests} tests`);

  const indexes = new Set<number>();
  const checked: TestCase[] = [];
  for (const test of tests) {
    if (!isObject(test)) return fail("each test must be an object");
    const extraField = unknownField(test, ["index", "args", "expected"]);
    if (extraField) return fail(`unknown field in a test: ${extraField}`);
    const { index, args, expected } = test;
    if (!Number.isSafeInteger(index) || (index as number) < 1) return fail("test index must be a positive integer");
    if (indexes.has(index as number)) return fail(`duplicate test index: ${index}`);
    indexes.add(index as number);
    if (!Array.isArray(args)) return fail(`test ${index}: args must be an array`);
    if (!("expected" in test)) return fail(`test ${index}: expected is missing`);
    const problem = plainJsonProblem(args) ?? plainJsonProblem(expected);
    if (problem) return fail(`test ${index}: a value is ${problem}`);
    checked.push({ index: index as number, args: args as Json[], expected: expected as Json });
  }

  return { ok: true, request: { requestId, language, entryPoint, code, tests: checked } };
}
