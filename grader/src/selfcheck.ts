// Build-time check (docs/design/grader.md, section 4): right after the snapshot is written, start
// one child from it, with the child's flags, and grade a correct, a wrong and a broken solution.
// If anything is off, the image build fails, so a broken snapshot never reaches a deploy.

import { DEFAULT_LIMITS, loadPaths } from "./config.ts";
import { runtimeVersions } from "./main.ts";
import { Runner } from "./runner.ts";
import type { GradeRequest } from "./types.ts";

const paths = loadPaths((name) => Deno.env.get(name));
const runner = new Runner(paths, DEFAULT_LIMITS, await runtimeVersions(paths.pyodideDir));

const tests = [
  { index: 1, args: [1, 2], expected: 3 },
  { index: 2, args: [-4, 4], expected: 0 },
];
const request = (requestId: string, code: string): GradeRequest => ({
  requestId,
  language: "PYTHON",
  entryPoint: "solve",
  code,
  tests,
});

const checks: [string, string, string][] = [
  ["correct", "def solve(a, b):\n    return a + b\n", "COMPLETED PASSED,PASSED"],
  ["wrong", "def solve(a, b):\n    return a - b\n", "COMPLETED WRONG_ANSWER,WRONG_ANSWER"],
  ["broken", "def solve(a, b)\n    return a\n", "COMPILE_ERROR NOT_EXECUTED,NOT_EXECUTED"],
];

let failed = false;
for (const [name, code, expected] of checks) {
  const started = performance.now();
  const response = await runner.run(request(`selfcheck-${name}`, code), new AbortController().signal);
  const got = `${response.outcome} ${response.tests.map((test) => test.status).join(",")}`;
  const ok = got === expected;
  failed ||= !ok;
  console.log(`selfcheck ${name}: ${ok ? "ok" : `FAILED, got ${got}`} (${Math.round(performance.now() - started)} ms)`);
}
await runner.stop();
console.log(`selfcheck: Deno ${Deno.version.deno}, ${JSON.stringify(await runtimeVersions(paths.pyodideDir))}`);
Deno.exit(failed ? 1 : 0);
