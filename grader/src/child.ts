// One child process: start, line-by-line reading with caps, memory watchdog, SIGKILL.
// The parent never runs user code; it treats everything the child writes as untrusted.

import type { Limits, Paths } from "./config.ts";

export type KillReason = "timeout" | "memory" | "output" | "protocol" | "cancelled" | "finished" | "start";

export type ChildEvent =
  | { kind: "line"; text: string }
  /** The child closed stdout: it exited or was killed. */
  | { kind: "end" }
  | { kind: "timeout" };

/** The longest line the child may write: a result with 4 KB of escaped output and an 8 KB value. */
export const MAX_LINE_BYTES = 128 * 1024;

/** The command of control 2 (docs/design/grader.md, section 4). */
export function childArgs(paths: Paths, limits: Limits): string[] {
  return [
    "run",
    "--no-prompt",
    "--no-config",
    `--allow-read=${paths.pyodideDir},${paths.childScript},${paths.snapshot}`,
    "--deny-net",
    "--deny-write",
    "--deny-env",
    "--deny-run",
    "--deny-sys",
    "--deny-ffi",
    "--deny-import",
    `--v8-flags=--max-old-space-size=${limits.jsHeapMb},--wasm-max-mem-pages=${limits.wasmMaxMemPages}`,
    paths.childScript,
    paths.pyodideDir,
    paths.snapshot,
  ];
}

/** A small queue of events with a timeout on each read. */
class Events {
  private items: ChildEvent[] = [];
  private waiting: ((event: ChildEvent) => void) | null = null;
  private ended = false;

  push(event: ChildEvent) {
    if (this.ended) return;
    if (event.kind === "end") this.ended = true;
    const waiting = this.waiting;
    if (waiting) {
      this.waiting = null;
      waiting(event);
    } else {
      this.items.push(event);
    }
  }

  next(timeoutMs: number): Promise<ChildEvent> {
    const first = this.items.shift();
    if (first) {
      if (first.kind === "end") this.items.unshift(first); // stays at the end
      return Promise.resolve(first);
    }
    return new Promise((resolve) => {
      const timer = setTimeout(() => {
        this.waiting = null;
        resolve({ kind: "timeout" });
      }, Math.max(0, timeoutMs));
      this.waiting = (event) => {
        clearTimeout(timer);
        if (event.kind === "end") this.items.unshift(event);
        resolve(event);
      };
    });
  }
}

export class Child {
  readonly process: Deno.ChildProcess;
  readonly exited: Promise<void>;
  private readonly events = new Events();
  private outputBytes = 0;
  private reason: KillReason | null = null;
  private watchdog: ReturnType<typeof setInterval> | undefined;
  private hasExited = false;

  private constructor(paths: Paths, private readonly limits: Limits) {
    this.process = new Deno.Command(paths.deno, {
      args: childArgs(paths, limits),
      clearEnv: true,
      env: {},
      cwd: paths.workDir,
      stdin: "piped",
      stdout: "piped",
      stderr: "piped",
    }).spawn();
    this.exited = this.process.status.then(() => {
      this.hasExited = true;
      clearInterval(this.watchdog);
    });
    // If the service runs out of memory before the watchdog acts, the kernel kills the child,
    // never the parent. Raising the score needs no privilege.
    try {
      Deno.writeTextFileSync(`/proc/${this.process.pid}/oom_score_adj`, "1000");
    } catch {
      // not Linux, or the child is already gone
    }
    this.readStdout();
    this.drainStderr();
    this.startWatchdog();
  }

  static start(paths: Paths, limits: Limits): Child {
    return new Child(paths, limits);
  }

  /** False once the process has exited. */
  get running(): boolean {
    return !this.hasExited;
  }

  /** Why the parent killed the child, or null if it was not killed. */
  get killReason(): KillReason | null {
    return this.reason;
  }

  kill(reason: KillReason) {
    if (this.reason === null) this.reason = reason;
    try {
      this.process.kill("SIGKILL");
    } catch {
      // already gone
    }
  }

  next(timeoutMs: number): Promise<ChildEvent> {
    return this.events.next(timeoutMs);
  }

  /** Waits for {"type":"ready"}. Lines before it come from Pyodide's start, not from user code. */
  async waitReady(timeoutMs: number): Promise<boolean> {
    const deadline = performance.now() + timeoutMs;
    for (;;) {
      const event = await this.next(deadline - performance.now());
      if (event.kind !== "line") return false;
      if (event.text === '{"type":"ready"}') return true;
    }
  }

  /** Sends the job on stdin and closes it. False if the child is already gone. */
  async send(job: unknown): Promise<boolean> {
    try {
      const writer = this.process.stdin.getWriter();
      await writer.write(new TextEncoder().encode(JSON.stringify(job)));
      await writer.close();
      return true;
    } catch {
      return false;
    }
  }

  private countOutput(bytes: number): boolean {
    this.outputBytes += bytes;
    if (this.outputBytes > this.limits.childOutputBytes) {
      this.kill("output");
      return false;
    }
    return true;
  }

  private async readStdout() {
    const decoder = new TextDecoder();
    let pending = "";
    try {
      for await (const chunk of this.process.stdout) {
        if (!this.countOutput(chunk.byteLength)) break;
        pending += decoder.decode(chunk, { stream: true });
        let newline: number;
        while ((newline = pending.indexOf("\n")) >= 0) {
          this.events.push({ kind: "line", text: pending.slice(0, newline) });
          pending = pending.slice(newline + 1);
        }
        if (pending.length > MAX_LINE_BYTES) {
          // A line this long is never a valid message.
          this.kill("protocol");
          break;
        }
      }
    } catch {
      // the child is gone
    }
    this.events.push({ kind: "end" });
  }

  private async drainStderr() {
    // Never logged: it can hold user data. Counted, so it cannot be used to flood.
    try {
      for await (const chunk of this.process.stderr) {
        if (!this.countOutput(chunk.byteLength)) break;
      }
    } catch {
      // the child is gone
    }
  }

  /** Reads the child's resident memory from /proc every 100 ms, and kills it over the limit. */
  private startWatchdog() {
    const file = `/proc/${this.process.pid}/status`;
    let reading = false;
    this.watchdog = setInterval(async () => {
      if (reading) return;
      reading = true;
      try {
        const status = await Deno.readTextFile(file);
        const kb = Number(/VmRSS:\s+(\d+) kB/.exec(status)?.[1] ?? 0);
        if (kb / 1024 > this.limits.childMemoryMb) this.kill("memory");
      } catch {
        // no /proc (not Linux), or the child is gone
      } finally {
        reading = false;
      }
    }, this.limits.watchdogIntervalMs);
  }
}
