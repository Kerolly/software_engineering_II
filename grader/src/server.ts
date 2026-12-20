// The HTTP side: GET /healthz, POST /grade (docs/design/grader.md, section 2).

import { clientAddress, type FailureLimiter, type SecretChecker } from "./auth.ts";
import type { Limits } from "./config.ts";
import { log } from "./log.ts";
import { LeftQueueError, type Queue, QueueFullError } from "./queue.ts";
import { validateGradeRequest } from "./request.ts";
import { CancelledError, ChildStartError } from "./runner.ts";
import type { GradeRequest, GradeResponse } from "./types.ts";

export interface Grader {
  run(request: GradeRequest, signal: AbortSignal): Promise<GradeResponse>;
}

export interface ServerDeps {
  limits: Limits;
  secrets: SecretChecker;
  failures: FailureLimiter;
  queue: Queue;
  grader: Grader;
}

const QUEUE_RETRY_AFTER_S = 30;
const MAX_RESPONSE_BYTES = 1024 * 1024;

function json(status: number, body: unknown, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store", ...headers },
  });
}

const problem = (status: number, error: string, headers: Record<string, string> = {}) =>
  json(status, { error }, headers);

/** Reads the body up to the cap. Null when it is larger. */
async function readBody(request: Request, cap: number): Promise<Uint8Array | null> {
  const declared = Number(request.headers.get("content-length") ?? "0");
  if (declared > cap) return null;
  if (!request.body) return new Uint8Array();
  const chunks: Uint8Array[] = [];
  let size = 0;
  for await (const chunk of request.body) {
    size += chunk.byteLength;
    if (size > cap) return null;
    chunks.push(chunk);
  }
  const body = new Uint8Array(size);
  let at = 0;
  for (const chunk of chunks) {
    body.set(chunk, at);
    at += chunk.byteLength;
  }
  return body;
}

export function createHandler(deps: ServerDeps) {
  return async (request: Request, info: { remoteAddr: { hostname: string } }): Promise<Response> => {
    const url = new URL(request.url);

    // No authentication and no work: Render's health check and the backend's wake-up call.
    if (url.pathname === "/healthz" && (request.method === "GET" || request.method === "HEAD")) {
      return new Response(request.method === "HEAD" ? null : "ok", {
        headers: { "content-type": "text/plain", "cache-control": "no-store" },
      });
    }

    // Everything else needs the secret, checked before the body is read.
    if (!await deps.secrets.matches(request.headers.get("authorization"))) {
      const retryAfter = deps.failures.record(clientAddress(request, info.remoteAddr.hostname));
      log({ event: "rejected", status: retryAfter === null ? 401 : 429, path: url.pathname });
      if (retryAfter !== null) {
        return problem(429, "too many requests", { "retry-after": String(retryAfter) });
      }
      return problem(401, "unauthorized", { "www-authenticate": "Bearer" });
    }

    if (url.pathname !== "/grade") return problem(404, "not found");
    if (request.method !== "POST") return problem(405, "method not allowed", { allow: "POST" });
    if (!(request.headers.get("content-type") ?? "").toLowerCase().startsWith("application/json")) {
      return problem(400, "the body must be application/json");
    }

    const body = await readBody(request, deps.limits.bodyBytes);
    if (body === null) return problem(413, `the body is larger than ${deps.limits.bodyBytes} bytes`);
    let parsed: unknown;
    try {
      parsed = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(body));
    } catch {
      return problem(400, "the body is not valid JSON");
    }
    const validation = validateGradeRequest(parsed, deps.limits);
    if (!validation.ok) return problem(400, validation.reason);
    const gradeRequest = validation.request;

    const started = performance.now();
    try {
      const response = await deps.queue.run(request.signal, () => deps.grader.run(gradeRequest, request.signal));
      const text = JSON.stringify(response);
      if (new TextEncoder().encode(text).length > MAX_RESPONSE_BYTES) {
        log({ event: "error", requestId: gradeRequest.requestId, error: "response too large" });
        return problem(500, "the response is too large");
      }
      log({
        event: "graded",
        requestId: gradeRequest.requestId,
        outcome: response.outcome,
        tests: response.tests.map((test) => test.status),
        ms: Math.round(performance.now() - started),
      });
      return new Response(text, {
        headers: { "content-type": "application/json", "cache-control": "no-store" },
      });
    } catch (error) {
      if (error instanceof QueueFullError) {
        log({ event: "queue-full", requestId: gradeRequest.requestId });
        return problem(503, "the grader is busy", { "retry-after": String(QUEUE_RETRY_AFTER_S) });
      }
      if (error instanceof LeftQueueError || error instanceof CancelledError) {
        // The caller closed the connection: nothing is sent back.
        log({ event: "abandoned", requestId: gradeRequest.requestId });
        return problem(499, "the caller closed the connection");
      }
      if (error instanceof ChildStartError) {
        log({ event: "error", requestId: gradeRequest.requestId, error: "child did not start" });
        return problem(500, "the grader could not start a sandbox");
      }
      log({ event: "error", requestId: gradeRequest.requestId, error: String(error).slice(0, 200) });
      return problem(500, "internal error");
    }
  };
}
