import { FailureLimiter, SecretChecker } from "../../src/auth.ts";
import { DEFAULT_LIMITS, loadSecrets } from "../../src/config.ts";
import { setLogging } from "../../src/log.ts";
import { Queue } from "../../src/queue.ts";
import { createHandler, type Grader } from "../../src/server.ts";
import type { GradeRequest, GradeResponse } from "../../src/types.ts";
import { assert, assertEquals } from "../assert.ts";

setLogging(false);

const SECRET = "s".repeat(32);
const OLD_SECRET = "o".repeat(32);
const remote = { remoteAddr: { hostname: "10.0.0.1" } };

const body = {
  requestId: "r1",
  language: "PYTHON",
  entryPoint: "solve",
  code: "def solve(a):\n    return a\n",
  tests: [{ index: 1, args: [1], expected: 1 }],
};

/** A grader that answers at once, or waits for release(). */
function fakeGrader() {
  const calls: GradeRequest[] = [];
  let release: () => void = () => {};
  let blocked = false;
  const grader: Grader = {
    async run(request) {
      calls.push(request);
      if (blocked) await new Promise<void>((resolve) => (release = resolve));
      return {
        requestId: request.requestId,
        outcome: "COMPLETED",
        compileError: null,
        tests: [{ index: 1, status: "PASSED", actualOutput: 1, stdout: "", error: null, runtimeMs: 1 }],
        runtime: { deno: "x", pyodide: "x", python: "x" },
      } satisfies GradeResponse;
    },
  };
  return { grader, calls, block: () => (blocked = true), release: () => release() };
}

/** Waits until the condition holds, instead of guessing a delay. */
async function until(condition: () => boolean) {
  for (let i = 0; i < 500 && !condition(); i++) await new Promise((resolve) => setTimeout(resolve, 2));
  assert(condition(), "timed out waiting");
}

async function setup(queueSize = DEFAULT_LIMITS.queueSize) {
  const fake = fakeGrader();
  const queue = new Queue(queueSize);
  const handler = createHandler({
    limits: DEFAULT_LIMITS,
    secrets: await SecretChecker.create([SECRET, OLD_SECRET]),
    failures: new FailureLimiter(20, 120),
    queue,
    grader: fake.grader,
  });
  const call = (init: RequestInit & { path?: string; secret?: string | null } = {}) => {
    const headers = new Headers(init.headers);
    if (init.secret !== null) headers.set("authorization", `Bearer ${init.secret ?? SECRET}`);
    if (!headers.has("content-type")) headers.set("content-type", "application/json");
    return handler(
      new Request(`http://grader${init.path ?? "/grade"}`, {
        method: init.method ?? "POST",
        headers,
        body: init.body ?? JSON.stringify(body),
        signal: init.signal,
      }),
      remote,
    );
  };
  return { ...fake, queue, handler, call };
}

Deno.test("server: /healthz needs no secret and does no work", async () => {
  const { handler, calls } = await setup();
  const response = await handler(new Request("http://grader/healthz"), remote);
  assertEquals(response.status, 200);
  assertEquals(await response.text(), "ok");
  assertEquals(calls.length, 0);
});

Deno.test("server: a correct request is graded", async () => {
  const { call } = await setup();
  const response = await call();
  assertEquals(response.status, 200);
  assertEquals((await response.json()).tests[0].status, "PASSED");
});

Deno.test("server: the previous secret is accepted during a rotation", async () => {
  const { call } = await setup();
  assertEquals((await call({ secret: OLD_SECRET })).status, 200);
});

Deno.test("server: a missing or wrong secret is refused before the body is read", async () => {
  const { call, calls } = await setup();
  let pulled = false;
  // highWaterMark 0: pull() runs only when someone reads the body.
  const stream = new ReadableStream({
    pull(controller) {
      pulled = true;
      controller.close();
    },
  }, { highWaterMark: 0 });
  assertEquals((await call({ secret: null, body: stream })).status, 401);
  assertEquals((await call({ secret: "x".repeat(32) })).status, 401);
  assertEquals((await call({ secret: SECRET.slice(0, 31) })).status, 401);
  assert(!pulled, "the body was read");
  assertEquals(calls.length, 0);
});

Deno.test("server: after 20 wrong secrets per minute a client gets 429, the right secret still works", async () => {
  const { call } = await setup();
  for (let i = 0; i < 20; i++) assertEquals((await call({ secret: "wrong" })).status, 401);
  const limited = await call({ secret: "wrong" });
  assertEquals(limited.status, 429);
  assert(Number(limited.headers.get("retry-after")) > 0);
  assertEquals((await call()).status, 200);
});

Deno.test("server: the client is the last X-Forwarded-For entry", async () => {
  const { call } = await setup();
  for (let i = 0; i < 20; i++) {
    // The client cannot escape the limit by changing the entries it sends itself.
    await call({ secret: "wrong", headers: { "x-forwarded-for": `1.2.3.${i}, 9.9.9.9` } });
  }
  assertEquals((await call({ secret: "wrong", headers: { "x-forwarded-for": "5.5.5.5, 9.9.9.9" } })).status, 429);
  assertEquals((await call({ secret: "wrong", headers: { "x-forwarded-for": "9.9.9.8" } })).status, 401);
});

Deno.test("server: body cap, JSON, schema and content type", async () => {
  const { call, calls } = await setup();
  assertEquals((await call({ body: "x".repeat(256 * 1024 + 1) })).status, 413);
  assertEquals((await call({ body: "{" })).status, 400);
  assertEquals((await call({ body: JSON.stringify({ ...body, extra: 1 }) })).status, 400);
  assertEquals((await call({ headers: { "content-type": "text/plain" } })).status, 400);
  assertEquals((await call({ path: "/other" })).status, 404);
  assertEquals((await call({ method: "PUT" })).status, 405);
  assertEquals(calls.length, 0);
});

Deno.test("server: a full queue answers 503 with Retry-After", async () => {
  const { call, calls, queue, block, release } = await setup(2);
  block();
  const first = call();
  const second = call();
  await until(() => queue.size === 2);
  const third = await call();
  assertEquals(third.status, 503);
  assertEquals(third.headers.get("retry-after"), "30");
  release();
  await until(() => calls.length === 2);
  release();
  assertEquals((await first).status, 200);
  assertEquals((await second).status, 200);
});

Deno.test("server: a caller that leaves the queue is never graded", async () => {
  const { call, calls, queue, block, release } = await setup();
  block();
  const first = call();
  await until(() => calls.length === 1);
  const controller = new AbortController();
  const second = call({ signal: controller.signal });
  await until(() => queue.size === 2);
  controller.abort();
  assertEquals((await second).status, 499);
  release();
  assertEquals((await first).status, 200);
  assertEquals(calls.length, 1);
});

Deno.test("config: the secret must be long enough, and the placeholder is refused on Render", () => {
  const env = (values: Record<string, string>) => (name: string) => values[name];
  let error = "";
  try {
    loadSecrets(env({ GRADER_SHARED_SECRET: "short" }));
  } catch (e) {
    error = (e as Error).message;
  }
  assert(error.includes("at least 32"));
  const placeholder = "local-only-grader-secret-change-me-0123456789";
  assertEquals(loadSecrets(env({ GRADER_SHARED_SECRET: placeholder })), [placeholder]);
  error = "";
  try {
    loadSecrets(env({ GRADER_SHARED_SECRET: placeholder, RENDER: "true" }));
  } catch (e) {
    error = (e as Error).message;
  }
  assert(error.includes("placeholder"));
});
