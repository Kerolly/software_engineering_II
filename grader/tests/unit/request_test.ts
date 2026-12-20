import { DEFAULT_LIMITS } from "../../src/config.ts";
import { validateGradeRequest } from "../../src/request.ts";
import { assert, assertEquals } from "../assert.ts";

const valid = () => ({
  requestId: "0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44",
  language: "PYTHON",
  entryPoint: "solve",
  code: "def solve(numbers):\n    return numbers[0]\n",
  tests: [
    { index: 1, args: [[1, 2, 3, 4]], expected: 6 },
    { index: 2, args: [[]], expected: 0 },
  ],
});

function reason(body: unknown): string {
  const result = validateGradeRequest(body, DEFAULT_LIMITS);
  return result.ok ? "ok" : result.reason;
}

Deno.test("request: the example from the design is valid", () => {
  const result = validateGradeRequest(valid(), DEFAULT_LIMITS);
  assert(result.ok);
  assertEquals(result.request.tests.length, 2);
});

Deno.test("request: unknown fields are rejected", () => {
  assert(reason({ ...valid(), timeLimitMs: 60000 }).includes("unknown field: timeLimitMs"));
  const body = valid();
  (body.tests[0] as Record<string, unknown>).hidden = true;
  assert(reason(body).includes("unknown field in a test: hidden"));
});

Deno.test("request: the caller cannot send limits or other languages", () => {
  assert(reason({ ...valid(), language: "JAVA" }).includes("language"));
  assert(reason({ ...valid(), limits: {} }).includes("unknown field"));
});

Deno.test("request: entryPoint must be a Python identifier, not a keyword", () => {
  for (const name of ["solve", "two_sum", "_f", "f2"]) assertEquals(reason({ ...valid(), entryPoint: name }), "ok");
  for (const name of ["", "2f", "a-b", "class", "None", "print()", "x".repeat(65)]) {
    assert(reason({ ...valid(), entryPoint: name }).includes("entryPoint"), name);
  }
});

Deno.test("request: code size and number of tests are capped", () => {
  assert(reason({ ...valid(), code: "x".repeat(16 * 1024 + 1) }).includes("larger than"));
  assertEquals(reason({ ...valid(), code: "x".repeat(16 * 1024) }), "ok");
  const tests = Array.from({ length: 51 }, (_, i) => ({ index: i + 1, args: [], expected: null }));
  assert(reason({ ...valid(), tests }).includes("at most 50"));
  assert(reason({ ...valid(), tests: [] }).includes("non-empty"));
});

Deno.test("request: test indexes are positive and unique", () => {
  const body = valid();
  body.tests[1].index = 1;
  assert(reason(body).includes("duplicate"));
  body.tests[1].index = 0;
  assert(reason(body).includes("positive"));
});

Deno.test("request: values must be plain JSON within 2^53 and 32 levels", () => {
  const big = valid();
  big.tests[0].expected = 2 ** 53 + 2;
  assert(reason(big).includes("2^53"));
  let deep: unknown = 1;
  for (let i = 0; i < 40; i++) deep = [deep];
  const nested = valid();
  nested.tests[0].args = [deep as number[]];
  assert(reason(nested).includes("nested"));
  const missing = valid() as unknown as { tests: Record<string, unknown>[] };
  delete missing.tests[0].expected;
  assert(reason(missing).includes("expected is missing"));
});

Deno.test("request: requestId is a short safe token", () => {
  assert(reason({ ...valid(), requestId: "a b" }).includes("requestId"));
  assert(reason({ ...valid(), requestId: "x".repeat(101) }).includes("requestId"));
});
