// Runs one submission in a fresh child and turns what it writes into a result per test.
//
// One child at a time, plus one idle child started in advance (docs/design/grader.md, section 4):
// a submission takes the idle child; when that child has exited, the next one starts. A child
// serves a single submission, so nothing passes from one submission to the next.

import { Child, type ChildEvent } from "./child.ts";
import type { Limits, Paths } from "./config.ts";
import { equals } from "./compare.ts";
import { type ChildMessage, display, parseChildLine } from "./protocol.ts";
import type { ErrorInfo, GradeRequest, GradeResponse, TestResult, TestStatus } from "./types.ts";

export class ChildStartError extends Error {}
export class CancelledError extends Error {}

export interface RuntimeVersions {
  deno: string;
  pyodide: string;
  python: string;
}

const ERRORS = {
  timeLimit: { type: "TimeLimitExceeded", message: "Time limit exceeded", line: null },
  memory: { type: "MemoryLimitExceeded", message: "Memory limit exceeded", line: null },
  output: { type: "OutputLimitExceeded", message: "The program wrote too much output", line: null },
  invalid: { type: "InvalidOutput", message: "invalid output from the child", line: null },
  stopped: { type: "ProgramStopped", message: "The program stopped before the test finished", line: null },
  tooLarge: { type: "ReturnValueTooLarge", message: "return value too large", line: null },
} satisfies Record<string, ErrorInfo>;

function result(index: number, status: TestStatus, extra: Partial<TestResult> = {}): TestResult {
  return { index, status, actualOutput: null, stdout: "", error: null, runtimeMs: 0, ...extra };
}

/** The error for a test whose child died or was killed while it ran. */
function errorForEnd(child: Child): { status: TestStatus; error: ErrorInfo } {
  switch (child.killReason) {
    case "timeout":
      return { status: "TIME_LIMIT_EXCEEDED", error: ERRORS.timeLimit };
    case "memory":
      return { status: "RUNTIME_ERROR", error: ERRORS.memory };
    case "output":
      return { status: "RUNTIME_ERROR", error: ERRORS.output };
    case "protocol":
      return { status: "RUNTIME_ERROR", error: ERRORS.invalid };
    default:
      return { status: "RUNTIME_ERROR", error: ERRORS.stopped };
  }
}

export class Runner {
  private idle: Promise<Child | null> | null = null;
  private stopped = false;

  constructor(
    private readonly paths: Paths,
    private readonly limits: Limits,
    private readonly versions: RuntimeVersions,
  ) {}

  /** Starts the idle child, if there is none. */
  warm() {
    if (this.idle || this.stopped) return;
    this.idle = this.startChild();
  }

  /** Kills the idle child, at shutdown. */
  async stop() {
    this.stopped = true;
    const child = await this.idle;
    child?.kill("finished");
  }

  private async startChild(): Promise<Child | null> {
    const child = Child.start(this.paths, this.limits);
    if (await child.waitReady(this.limits.childStartMs)) return child;
    child.kill("start");
    await child.exited;
    return null;
  }

  /** The idle child if it is still alive, otherwise a new one; one retry, then an error. */
  private async takeChild(): Promise<Child> {
    const idle = this.idle ?? this.startChild();
    this.idle = null;
    let child = await idle;
    if (child && child.killReason === null && child.running) return child;
    child?.kill("start");
    child = await this.startChild();
    if (child) return child;
    throw new ChildStartError("the child did not start twice in a row");
  }

  async run(request: GradeRequest, signal: AbortSignal): Promise<GradeResponse> {
    if (signal.aborted) throw new CancelledError();
    const child = await this.takeChild();
    const onAbort = () => child.kill("cancelled");
    signal.addEventListener("abort", onAbort);
    try {
      if (signal.aborted) throw new CancelledError();
      const response = await this.grade(child, request);
      if (signal.aborted) throw new CancelledError();
      return response;
    } catch (error) {
      // Once the caller has left, whatever went wrong is reported as a cancellation.
      throw signal.aborted ? new CancelledError() : error;
    } finally {
      signal.removeEventListener("abort", onAbort);
      child.kill("finished");
      await child.exited;
      // The next child starts only once this one has exited: never two at once.
      this.warm();
    }
  }

  private async grade(child: Child, request: GradeRequest): Promise<GradeResponse> {
    const limits = this.limits;
    const response: GradeResponse = {
      requestId: request.requestId,
      outcome: "COMPLETED",
      compileError: null,
      tests: [],
      runtime: this.versions,
    };
    const finishWith = (from: number, current: TestResult | null): GradeResponse => {
      if (current) response.tests.push(current);
      for (const test of request.tests.slice(from + (current ? 1 : 0))) {
        response.tests.push(result(test.index, "NOT_EXECUTED"));
      }
      return response;
    };

    const sent = await child.send({
      code: request.code,
      entryPoint: request.entryPoint,
      limits: { stdoutChars: limits.stdoutChars, valueBytes: limits.valueBytes, valueDepth: limits.valueDepth },
      // The expected values never reach the child.
      tests: request.tests.map((test) => ({ index: test.index, args: test.args })),
    });
    // Until "started" only our code runs in the child (it reads the job). A child that does not
    // get there is the grader's problem, not the submission's.
    const started = sent ? await child.next(limits.childStartMs) : { kind: "end" as const };
    if (started.kind !== "line" || started.text !== '{"type":"started"}') {
      throw new ChildStartError("the child did not take the job");
    }
    // The time limits count from here.
    const deadline = performance.now() + limits.totalMs;
    const wait = (): Promise<ChildEvent> => child.next(Math.min(limits.testMs, deadline - performance.now()));
    const read = async (): Promise<ChildMessage | ChildEvent> => {
      const event = await wait();
      if (event.kind !== "line") return event;
      const message = parseChildLine(event.text, limits);
      if (message) return message;
      child.kill("protocol");
      return { kind: "end" };
    };
    const ended = (event: ChildMessage | ChildEvent): event is ChildEvent => "kind" in event;

    // Loading the code: the module runs here, under the time limit of a test.
    const loadStarted = performance.now();
    const loaded = await read();
    if (ended(loaded)) {
      if (loaded.kind === "timeout") child.kill("timeout");
      else await child.exited;
      const { status, error } = errorForEnd(child);
      return finishWith(0, result(request.tests[0].index, status, { error, runtimeMs: elapsed(loadStarted) }));
    }
    if (loaded.type === "compileError") {
      response.outcome = "COMPILE_ERROR";
      response.compileError = loaded.error;
      return finishWith(0, null);
    }
    if (loaded.type === "loadError") {
      // The code raised while it loaded, or the entry function is missing: every test fails with it.
      response.tests = request.tests.map((test) => result(test.index, "RUNTIME_ERROR", { error: loaded.error }));
      return response;
    }
    if (loaded.type !== "loaded") {
      child.kill("protocol");
      return finishWith(0, result(request.tests[0].index, "RUNTIME_ERROR", { error: ERRORS.invalid }));
    }

    for (let i = 0; i < request.tests.length; i++) {
      const test = request.tests[i];
      const testStarted = performance.now();
      const message = await read();
      const runtimeMs = elapsed(testStarted);
      if (ended(message)) {
        if (message.kind === "timeout") child.kill("timeout");
        else await child.exited;
        const { status, error } = errorForEnd(child);
        return finishWith(i, result(test.index, status, { error, runtimeMs }));
      }
      if (message.type !== "result" || message.index !== test.index) {
        // Out of order: a line for another test, or a message that does not belong here.
        child.kill("protocol");
        return finishWith(i, result(test.index, "RUNTIME_ERROR", { error: ERRORS.invalid, runtimeMs }));
      }
      response.tests.push(this.verdict(test.expected, message, runtimeMs));
    }
    return response;
  }

  private verdict(
    expected: GradeRequest["tests"][number]["expected"],
    message: Extract<ChildMessage, { type: "result" }>,
    runtimeMs: number,
  ): TestResult {
    const base = { stdout: message.stdout, runtimeMs };
    if (message.error) return result(message.index, "RUNTIME_ERROR", { ...base, error: message.error });
    if (message.unsupported) {
      return result(message.index, "WRONG_ANSWER", {
        ...base,
        error: { type: "UnsupportedReturnValue", message: message.unsupported, line: null },
      });
    }
    const value = message.value!;
    const shown = display(value);
    if (new TextEncoder().encode(JSON.stringify(shown)).length > this.limits.valueBytes) {
      return result(message.index, "RUNTIME_ERROR", { ...base, error: ERRORS.tooLarge });
    }
    const status = equals(value, expected) ? "PASSED" : "WRONG_ANSWER";
    return result(message.index, status, { ...base, actualOutput: shown });
  }
}

function elapsed(since: number): number {
  return Math.round(performance.now() - since);
}
