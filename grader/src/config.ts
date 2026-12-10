// Configuration from the environment. The limits are the grader's own: a caller cannot raise
// them, even with the secret (docs/design/grader.md, section 3).

export interface Limits {
  /** Code size, in UTF-8 bytes. The backend checks it first. */
  codeBytes: number;
  /** Tests per request. The admin API checks it first. */
  maxTests: number;
  /** Request body, checked before parsing. */
  bodyBytes: number;
  /** Wall clock per test (and for loading the code). */
  testMs: number;
  /** Wall clock for the whole run, from the moment the child gets the job. */
  totalMs: number;
  /** Starting a child from the snapshot. */
  childStartMs: number;
  /** Resident memory of the child, checked by the watchdog. */
  childMemoryMb: number;
  watchdogIntervalMs: number;
  /** Characters of print() output kept per test. */
  stdoutChars: number;
  /** A returned value as plain JSON, in UTF-8 bytes. */
  valueBytes: number;
  /** Nesting of a returned value. */
  valueDepth: number;
  /** Everything the child writes, stdout and stderr together. */
  childOutputBytes: number;
  /** Requests in the grader at once, the running one included. */
  queueSize: number;
  /** Requests with a missing or wrong secret, per minute, per client and in total. */
  authFailuresPerClient: number;
  authFailuresTotal: number;
  /** V8 limits of the child. */
  jsHeapMb: number;
  wasmMaxMemPages: number;
}

export const DEFAULT_LIMITS: Limits = {
  codeBytes: 16 * 1024,
  maxTests: 50,
  bodyBytes: 256 * 1024,
  testMs: 2000,
  totalMs: 5000,
  childStartMs: 30000,
  childMemoryMb: 360,
  watchdogIntervalMs: 100,
  stdoutChars: 4096,
  valueBytes: 8192,
  valueDepth: 32,
  childOutputBytes: 1024 * 1024,
  queueSize: 10,
  authFailuresPerClient: 20,
  authFailuresTotal: 120,
  jsHeapMb: 128,
  wasmMaxMemPages: 2048,
};

/** Environment variable for each limit. */
export const LIMIT_VARIABLES: Record<keyof Limits, string> = {
  codeBytes: "GRADER_CODE_BYTES",
  maxTests: "GRADER_MAX_TESTS",
  bodyBytes: "GRADER_BODY_BYTES",
  testMs: "GRADER_TEST_MS",
  totalMs: "GRADER_TOTAL_MS",
  childStartMs: "GRADER_CHILD_START_MS",
  childMemoryMb: "GRADER_CHILD_MEMORY_MB",
  watchdogIntervalMs: "GRADER_WATCHDOG_INTERVAL_MS",
  stdoutChars: "GRADER_STDOUT_CHARS",
  valueBytes: "GRADER_VALUE_BYTES",
  valueDepth: "GRADER_VALUE_DEPTH",
  childOutputBytes: "GRADER_CHILD_OUTPUT_BYTES",
  queueSize: "GRADER_QUEUE_SIZE",
  authFailuresPerClient: "GRADER_AUTH_FAILURES_PER_CLIENT",
  authFailuresTotal: "GRADER_AUTH_FAILURES_TOTAL",
  jsHeapMb: "GRADER_JS_HEAP_MB",
  wasmMaxMemPages: "GRADER_WASM_MAX_MEM_PAGES",
};

export interface Paths {
  deno: string;
  pyodideDir: string;
  childScript: string;
  snapshot: string;
  /** The child's working directory: empty. */
  workDir: string;
}

export interface Config {
  hostname: string;
  port: number;
  /** The current secret first, then the previous one during a rotation. */
  secrets: string[];
  paths: Paths;
  limits: Limits;
}

export const MIN_SECRET_LENGTH = 32;

/** The value in .env.example. Refused on Render, so a deploy never runs with it. */
export const PLACEHOLDER_SECRETS = ["local-only-grader-secret-change-me-0123456789"];

type Env = (name: string) => string | undefined;

function positiveInteger(env: Env, name: string, fallback: number): number {
  const raw = env(name);
  if (raw === undefined || raw === "") return fallback;
  const value = Number(raw);
  if (!Number.isSafeInteger(value) || value <= 0) {
    throw new Error(`${name} must be a positive integer, got "${raw}"`);
  }
  return value;
}

export function loadLimits(env: Env): Limits {
  const limits = { ...DEFAULT_LIMITS };
  for (const key of Object.keys(LIMIT_VARIABLES) as (keyof Limits)[]) {
    limits[key] = positiveInteger(env, LIMIT_VARIABLES[key], DEFAULT_LIMITS[key]);
  }
  if (limits.totalMs < limits.testMs) {
    throw new Error("GRADER_TOTAL_MS must be at least GRADER_TEST_MS");
  }
  return limits;
}

export function loadSecrets(env: Env): string[] {
  const current = env("GRADER_SHARED_SECRET") ?? "";
  const previous = env("GRADER_SHARED_SECRET_PREVIOUS") ?? "";
  if (current.length < MIN_SECRET_LENGTH) {
    throw new Error(
      `GRADER_SHARED_SECRET must be set, with at least ${MIN_SECRET_LENGTH} characters ` +
        "(for example: openssl rand -base64 32)",
    );
  }
  if (previous !== "" && previous.length < MIN_SECRET_LENGTH) {
    throw new Error(`GRADER_SHARED_SECRET_PREVIOUS must be empty or have at least ${MIN_SECRET_LENGTH} characters`);
  }
  // Render sets RENDER in the environment of every service.
  if (env("RENDER") !== undefined && [current, previous].some((s) => PLACEHOLDER_SECRETS.includes(s))) {
    throw new Error("GRADER_SHARED_SECRET is the placeholder from .env.example; set a real secret");
  }
  return previous === "" ? [current] : [current, previous];
}

export function loadPaths(env: Env): Paths {
  return {
    deno: env("GRADER_DENO") ?? Deno.execPath(),
    pyodideDir: env("GRADER_PYODIDE_DIR") ?? "/opt/pyodide",
    childScript: env("GRADER_CHILD") ?? "/opt/grader/child/child.js",
    snapshot: env("GRADER_SNAPSHOT") ?? "/opt/grader/pyodide.snapshot",
    workDir: env("GRADER_WORKDIR") ?? "/opt/grader/empty",
  };
}

export function loadConfig(env: Env): Config {
  return {
    hostname: env("GRADER_HOST") ?? "0.0.0.0",
    port: positiveInteger(env, "PORT", 8090),
    secrets: loadSecrets(env),
    paths: loadPaths(env),
    limits: loadLimits(env),
  };
}
