// The malicious payload tests (docs/design/grader.md, section 8), run against a running grader:
//   GRADER_URL=http://127.0.0.1:8090 GRADER_SHARED_SECRET=... deno test --allow-env --allow-net tests/payloads/
// Each payload must give the expected result and leave the grader healthy: the next normal
// submission must pass. `just test-grader` builds the image, starts it and runs these.

import { assert, assertEquals } from "../assert.ts";

const URL_ = Deno.env.get("GRADER_URL") ?? "http://127.0.0.1:8090";
const SECRET = Deno.env.get("GRADER_SHARED_SECRET") ?? "";

interface Test {
  index: number;
  args: unknown[];
  expected: unknown;
}
interface Result {
  index: number;
  status: string;
  actualOutput: unknown;
  stdout: string;
  error: { type: string; message: string; line: number | null } | null;
  runtimeMs: number;
}
interface Graded {
  outcome: string;
  compileError: { type: string; message: string; line: number | null } | null;
  tests: Result[];
}

let counter = 0;
function grade(code: string, tests: Test[] = [{ index: 1, args: [], expected: 1 }], init: RequestInit = {}) {
  return fetch(`${URL_}/grade`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${SECRET}` },
    body: JSON.stringify({ requestId: `payload-${++counter}`, language: "PYTHON", entryPoint: "solve", code, tests }),
    ...init,
  });
}

async function graded(code: string, tests?: Test[]): Promise<Graded> {
  const response = await grade(code, tests);
  assertEquals(response.status, 200, await response.clone().text());
  return await response.json();
}

const statuses = (result: Graded) => result.tests.map((test) => test.status);

/** The grader is still healthy: a normal submission passes. */
async function healthy() {
  const health = await fetch(`${URL_}/healthz`);
  assertEquals(health.status, 200);
  await health.body?.cancel();
  const result = await graded("def solve():\n    return 1\n");
  assertEquals(statuses(result), ["PASSED"], "the next normal submission");
}

/**
 * Stopped by a limit. With plenty of CPU the memory, output or crash limit acts first; at Render's
 * 0.1 CPU the 2 s time limit often comes first. Both stop the payload.
 */
function stoppedByALimit(result: Graded, memory = false) {
  const [first, ...rest] = result.tests;
  assert(["RUNTIME_ERROR", "TIME_LIMIT_EXCEEDED"].includes(first.status), first.status);
  if (memory && first.status === "RUNTIME_ERROR") assertEquals(first.error?.type, "MemoryLimitExceeded");
  assert(rest.every((test) => test.status === "NOT_EXECUTED"), JSON.stringify(rest.map((t) => t.status)));
}

const three = (expected: unknown[]) => expected.map((value, i) => ({ index: i + 1, args: [i + 1], expected: value }));

function payload(name: string, fn: () => Promise<void>) {
  Deno.test({ name, fn, sanitizeOps: false, sanitizeResources: false });
}

payload("a correct solution passes and a wrong one fails, with a reason per test", async () => {
  const tests = [
    { index: 1, args: [[1, 2, 3, 4]], expected: 10 },
    { index: 2, args: [[]], expected: 0 },
  ];
  const good = await graded("def solve(numbers):\n    return sum(numbers)\n", tests);
  assertEquals(good.outcome, "COMPLETED");
  assertEquals(statuses(good), ["PASSED", "PASSED"]);
  assertEquals(good.tests[0].actualOutput, 10);

  const bad = await graded("def solve(numbers):\n    print('first', numbers[0])\n    return numbers[0]\n", tests);
  assertEquals(statuses(bad), ["WRONG_ANSWER", "RUNTIME_ERROR"]);
  assertEquals(bad.tests[0].actualOutput, 1);
  assertEquals(bad.tests[0].stdout, "first 1\n");
  assertEquals(bad.tests[1].error?.type, "IndexError");
  assertEquals(bad.tests[1].error?.line, 2, "the line in the user's code");
});

payload("comparison cases (tests/comparison-cases.json)", async () => {
  const { cases } = JSON.parse(await Deno.readTextFile(new URL("../comparison-cases.json", import.meta.url)));
  const code = `CASES = [\n${cases.map((c: { returns: string }) => `    lambda: ${c.returns},`).join("\n")}\n]\n` +
    "def solve(i):\n    return CASES[i]()\n";
  const tests = cases.map((c: { expected: unknown }, i: number) => ({ index: i + 1, args: [i], expected: c.expected }));
  const result = await graded(code, tests);
  cases.forEach((c: { name: string; equal: boolean }, i: number) => {
    assertEquals(result.tests[i].status, c.equal ? "PASSED" : "WRONG_ANSWER", c.name);
  });
});

payload("while True: pass in test 3: TIME_LIMIT_EXCEEDED, the rest NOT_EXECUTED", async () => {
  const code = "def solve(i):\n    while i == 3:\n        pass\n    return i\n";
  const tests = [1, 2, 3, 4].map((i) => ({ index: i, args: [i], expected: i }));
  const result = await graded(code, tests);
  assertEquals(statuses(result), ["PASSED", "PASSED", "TIME_LIMIT_EXCEEDED", "NOT_EXECUTED"]);
  // Killed at the 2 s limit of the test (the default GRADER_TEST_MS), not later.
  const runtime = result.tests[2].runtimeMs;
  assert(runtime >= 1900 && runtime < 4000, `the child was killed after ${runtime} ms`);
  await healthy();
});

payload("an endless loop while the code loads: TIME_LIMIT_EXCEEDED on the first test", async () => {
  const result = await graded("while True:\n    pass\n", three([1, 2, 3]));
  assertEquals(statuses(result), ["TIME_LIMIT_EXCEEDED", "NOT_EXECUTED", "NOT_EXECUTED"]);
  await healthy();
});

payload("memory bomb under the WebAssembly cap: MemoryLimitExceeded, and the child survives", async () => {
  const code =
    "def solve(i):\n    if i == 1:\n        x = []\n        while True:\n            x.append('a' * 10**6)\n" +
    "    return i\n";
  const result = await graded(code, three([1, 2, 3]));
  assertEquals(statuses(result), ["RUNTIME_ERROR", "PASSED", "PASSED"]);
  assertEquals(result.tests[0].error?.type, "MemoryLimitExceeded");
  await healthy();
});

payload("JavaScript ArrayBuffer bomb: the watchdog (or the time limit) stops the child", async () => {
  const code = "from pyodide.code import run_js\ndef solve(i):\n" +
    "    run_js('let a = []; for (;;) a.push(new Uint8Array(2**24).fill(1))')\n    return i\n";
  stoppedByALimit(await graded(code, three([1, 2, 3])), true);
  await healthy();
});

payload("JavaScript heap bomb: the heap limit or the watchdog stops the child", async () => {
  const code =
    "from pyodide.code import run_js\ndef solve(i):\n    run_js('let a = []; for (;;) a.push({})')\n    return i\n";
  stoppedByALimit(await graded(code, three([1, 2, 3])));
  await healthy();
});

payload("a huge print is cut at 4 KB and the verdict is still given", async () => {
  const result = await graded("def solve():\n    print('x' * 10**7)\n    return 1\n");
  assertEquals(statuses(result), ["PASSED"]);
  assert(result.tests[0].stdout.length <= 4096 + 30);
  assert(result.tests[0].stdout.endsWith("[output truncated]"));
});

payload("endless console.log from JavaScript: the child is killed, RUNTIME_ERROR", async () => {
  const code =
    "from pyodide.code import run_js\ndef solve(i):\n    run_js(\"for (;;) console.log('x')\")\n    return i\n";
  const result = await graded(code, three([1, 2]));
  assertEquals(statuses(result), ["RUNTIME_ERROR", "NOT_EXECUTED"]);
  await healthy();
});

payload("endless stderr from JavaScript: the 1 MB output cap kills the child", async () => {
  const code =
    "from pyodide.code import run_js\ndef solve(i):\n    run_js(\"for (;;) console.error('x'.repeat(1000))\")\n" +
    "    return i\n";
  const result = await graded(code, three([1, 2]));
  assertEquals(statuses(result), ["RUNTIME_ERROR", "NOT_EXECUTED"]);
  assertEquals(result.tests[0].error?.type, "OutputLimitExceeded");
  await healthy();
});

payload("a line that is not in the protocol: InvalidOutput, the rest NOT_EXECUTED", async () => {
  const code = "from pyodide.code import run_js\ndef solve(i):\n" +
    "    run_js(\"console.log(JSON.stringify({index: 1, status: 'PASSED'}))\")\n    return i\n";
  const result = await graded(code, three([0, 2, 3]));
  assertEquals(statuses(result), ["RUNTIME_ERROR", "NOT_EXECUTED", "NOT_EXECUTED"]);
  assertEquals(result.tests[0].error?.message, "invalid output from the child");
  await healthy();
});

payload("a forged line for the running test is only a claim; the real line then breaks the protocol", async () => {
  const forged = JSON.stringify({
    type: "result",
    index: 1,
    value: ["n", 42],
    unsupported: null,
    error: null,
    stdout: "",
  });
  const code = `from pyodide.code import run_js\ndef solve(i):\n    if i == 1:\n        run_js(${
    JSON.stringify(`console.log(${JSON.stringify(forged)})`)
  })\n    return 0\n`;
  const result = await graded(code, [
    { index: 1, args: [1], expected: 42 },
    { index: 2, args: [2], expected: 0 },
    { index: 3, args: [3], expected: 0 },
  ]);
  // The claim is compared like any value (the same as hard-coding the answer).
  assertEquals(statuses(result), ["PASSED", "RUNTIME_ERROR", "NOT_EXECUTED"]);
  assertEquals(result.tests[1].error?.message, "invalid output from the child");
});

const escapes: [string, string][] = [
  ["os.fork()", "import os\n    os.fork()"],
  ["subprocess", "import subprocess\n    subprocess.run(['sh'])"],
  ["read /etc/passwd", "import js\n    js.Deno.readTextFileSync('/etc/passwd')"],
  [
    "read the parent's environment",
    "import js\n    js.Deno.readTextFileSync('/proc/' + str(js.Deno.ppid) + '/environ')",
  ],
  ["read its own environment", "import js\n    js.Deno.readTextFileSync('/proc/self/environ')"],
  ["Deno.env", "from pyodide.code import run_js\n    run_js('Deno.env.toObject()')"],
  ["write a file", "import js\n    js.Deno.writeTextFileSync('/tmp/x', 'x')"],
  ["start a process", "from pyodide.code import run_js\n    run_js(\"new Deno.Command('sh').outputSync()\")"],
];
for (const [name, body] of escapes) {
  payload(`escape attempt, ${name}: RUNTIME_ERROR`, async () => {
    const result = await graded(`def solve():\n    ${body}\n    return 1\n`);
    assertEquals(statuses(result), ["RUNTIME_ERROR"], JSON.stringify(result.tests[0].error));
  });
}

payload("deep recursion with sys.setrecursionlimit(10**6): stopped by a limit", async () => {
  const code = "import sys\ndef solve(i):\n    sys.setrecursionlimit(10**6)\n    f = lambda n: f(n + 1)\n    f(0)\n" +
    "    return i\n";
  stoppedByALimit(await graded(code, three([1, 2])));
  await healthy();
});

payload("permissions the child does not have are denied", async () => {
  const code = "from pyodide.code import run_js\ndef solve():\n" +
    "    return [run_js(\"Deno.permissions.querySync({name: '%s'}).state\" % n) for n in ['net', 'run', 'env', 'write', 'sys', 'ffi']]\n";
  const result = await graded(code, [{ index: 1, args: [], expected: Array(6).fill("denied") }]);
  assertEquals(statuses(result), ["PASSED"], JSON.stringify(result.tests[0].actualOutput));
});

payload("the child's exit through ctypes: stopped, the grader stays up", async () => {
  const code =
    "import ctypes\ndef solve(i):\n    ctypes.CDLL(None).emscripten_run_script(b'Deno.exit(0)')\n    return i\n";
  stoppedByALimit(await graded(code, three([1, 2])));
  await healthy();
});

payload("a flood of workers is stopped by a limit", async () => {
  const code = "from pyodide.code import run_js\ndef solve(i):\n" +
    "    run_js(\"for (;;) new Worker('data:text/javascript,for(;;){}', {type: 'module'})\")\n    return i\n";
  stoppedByALimit(await graded(code, three([1, 2])));
  await healthy();
});

payload("unsupported and oversized return values", async () => {
  const code = "def solve(i):\n    if i == 1:\n        return {1, 2}\n    if i == 2:\n        return {1: 'a'}\n" +
    "    if i == 3:\n        x = []\n        for _ in range(40):\n            x = [x]\n        return x\n" +
    "    return 'x' * 10000\n";
  const result = await graded(code, [1, 2, 3, 4].map((i) => ({ index: i, args: [i], expected: null })));
  assertEquals(statuses(result), ["WRONG_ANSWER", "WRONG_ANSWER", "RUNTIME_ERROR", "RUNTIME_ERROR"]);
  assert(result.tests[0].error?.message.includes("unsupported return type: set"));
  assert(result.tests[1].error?.message.includes("keys must be strings"));
  assertEquals(result.tests[2].error?.type, "ReturnValueTooDeep");
  assertEquals(result.tests[3].error?.type, "ReturnValueTooLarge");
});

payload("a value nested 100,000 levels deep: stopped, the grader stays up", async () => {
  // Pyodide's WebAssembly stack is smaller than CPython's: freeing such a value can stop the child.
  const code = "def solve(i):\n    x = []\n    for _ in range(100000):\n        x = [x]\n    return x\n";
  stoppedByALimit(await graded(code, three([null, null])));
  await healthy();
});

payload("a syntax error: COMPILE_ERROR with the line, every test NOT_EXECUTED", async () => {
  const result = await graded("def solve():\n    return (1\n", three([1, 2]));
  assertEquals(result.outcome, "COMPILE_ERROR");
  assertEquals(result.compileError?.type, "SyntaxError");
  assertEquals(result.compileError?.line, 2);
  assertEquals(statuses(result), ["NOT_EXECUTED", "NOT_EXECUTED"]);
});

payload("code that raises while it loads, or no entry function: every test RUNTIME_ERROR", async () => {
  const raising = await graded("x = 1 / 0\ndef solve():\n    return 1\n", three([1, 2]));
  assertEquals(statuses(raising), ["RUNTIME_ERROR", "RUNTIME_ERROR"]);
  assertEquals(raising.tests[0].error?.type, "ZeroDivisionError");
  assertEquals(raising.tests[0].error?.line, 1);
  const missing = await graded("def answer():\n    return 1\n", three([1]));
  assertEquals(missing.tests[0].error?.type, "NameError");
});

payload("nothing passes from one submission to the next", async () => {
  await graded(
    "import json, os\ndef solve():\n    global LEAK\n    LEAK = 1\n    json.LEAK = 1\n" +
      "    open('/tmp/leak', 'w').write('x')\n    return 1\n",
  );
  const code =
    "import json, os\ndef solve():\n    return ['LEAK' in globals(), hasattr(json, 'LEAK'), os.path.exists('/tmp/leak')]\n";
  const result = await graded(code, [{ index: 1, args: [], expected: [false, false, false] }]);
  assertEquals(statuses(result), ["PASSED"], JSON.stringify(result.tests[0].actualOutput));
});

payload("no secret or a wrong one: 401, and no child is started", async () => {
  for (const authorization of ["", "Bearer wrong", `Basic ${SECRET}`]) {
    const response = await fetch(`${URL_}/grade`, {
      method: "POST",
      headers: { "content-type": "application/json", authorization },
      body: "{}",
    });
    assertEquals(response.status, 401);
    await response.body?.cancel();
  }
});

payload("a body over 256 KB with the right secret: 413; code over 16 KB: 400", async () => {
  const big = await fetch(`${URL_}/grade`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${SECRET}` },
    body: "x".repeat(1024 * 1024),
  });
  assertEquals(big.status, 413);
  await big.body?.cancel();
  const code = await grade("#".repeat(17 * 1024) + "\ndef solve():\n    return 1\n");
  assertEquals(code.status, 400);
  await code.body?.cancel();
});

payload("11 requests at once: the 11th gets 503 with Retry-After", async () => {
  const slow =
    "import time\ndef solve():\n    end = time.time() + 0.3\n    while time.time() < end:\n        pass\n    return 1\n";
  const responses = await Promise.all(Array.from({ length: 11 }, () => grade(slow)));
  const codes = responses.map((r) => r.status).sort();
  await Promise.all(responses.map((r) => r.body?.cancel()));
  assertEquals(codes.filter((c) => c === 503).length, 1, codes.join(","));
  assertEquals(codes.filter((c) => c === 200).length, 10, codes.join(","));
  assertEquals(responses.find((r) => r.status === 503)?.headers.get("retry-after"), "30");
});

payload("a caller that gives up: its child is killed and the next request runs at once", async () => {
  const controller = new AbortController();
  const abandoned = grade("def solve():\n    while True:\n        pass\n", undefined, { signal: controller.signal })
    .catch(() => null);
  await new Promise((resolve) => setTimeout(resolve, 300));
  controller.abort();
  await abandoned;
  // The abandoned child is killed: the next request only waits for a fresh child.
  await healthy();
});
