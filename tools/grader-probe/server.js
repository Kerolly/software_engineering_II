// Grader probe for the SCRUM-237 hosting test.
// At every start (so at every Render wake-up) it runs a self-test: it starts children exactly like
// the grader will (same Deno flags, snapshot, memory cap), one after the other: three trivial tests,
// a memory bomb, an endless loop killed after 2 s (kill latency), escape attempts and the time limit
// calibration on the 25 problems. It keeps the times and memory figures. Nobody can make it run
// anything: GET /health and GET /stats only read. This is an experiment for the hosting test, not
// the grader.
const bootAt = new Date();
const env = (name, fallback) => Deno.env.get(name) ?? fallback;
const PORT = Number(env("PORT", "10000"));
const PYODIDE = env("PROBE_PYODIDE_DIR", "/opt/pyodide");
const CHILD = env("PROBE_CHILD", "/opt/grader/child.js");
const SNAPSHOT = env("PROBE_SNAPSHOT", "/opt/grader/pyodide.snapshot");
const WORKDIR = env("PROBE_WORKDIR", "/opt/grader/empty");
const DENO = env("PROBE_DENO", "deno");
const CALIBRATION = env("PROBE_CALIBRATION", "/opt/grader/calibration.json");

async function readNumber(files) {
  for (const file of files) {
    try {
      const text = (await Deno.readTextFile(file)).trim();
      if (text === "max") return null;
      return Math.round(Number(text) / 1048576);
    } catch {
      // try the next one
    }
  }
  return null;
}
const containerPeakMB = () =>
  readNumber(["/sys/fs/cgroup/memory.peak", "/sys/fs/cgroup/memory/memory.max_usage_in_bytes"]);
const containerLimitMB = () =>
  readNumber(["/sys/fs/cgroup/memory.max", "/sys/fs/cgroup/memory/memory.limit_in_bytes"]);

// A process's resident memory, in MB: the peak so far, and now, split into anonymous memory and
// mapped files. Mapped files (the Deno binary, Pyodide's files) are shared between processes.
async function residentMB(pid) {
  try {
    const status = await Deno.readTextFile(`/proc/${pid}/status`);
    const kb = (field) => Number(status.match(new RegExp(`${field}:\\s+(\\d+) kB`))?.[1] ?? 0) / 1024;
    return { peak: kb("VmHWM"), anon: kb("RssAnon"), file: kb("RssFile") };
  } catch {
    return { peak: 0, anon: 0, file: 0 };
  }
}

// What the whole service uses now, as the cgroup (and so Render's 512 MB limit) counts it: each page
// once, anonymous memory plus file cache. Works with cgroup v2 (Render) and v1.
async function serviceNowMB() {
  const current = await readNumber(["/sys/fs/cgroup/memory.current", "/sys/fs/cgroup/memory/memory.usage_in_bytes"]);
  for (const [file, anonKey, fileKey] of [
    ["/sys/fs/cgroup/memory.stat", "anon", "file"],
    ["/sys/fs/cgroup/memory/memory.stat", "total_rss", "total_cache"],
  ]) {
    try {
      const stat = await Deno.readTextFile(file);
      const value = (key) => Math.round(Number(stat.match(new RegExp(`^${key} (\\d+)$`, "m"))?.[1] ?? 0) / 1048576);
      return { current, anon: value(anonKey), file: value(fileKey) };
    } catch {
      // try the next one
    }
  }
  return { current, anon: null, file: null };
}

// Starts one child. The child is killed after 180 s in any case. With loopKillMs, it is killed that
// many milliseconds after it reports that its endless loop started (the per-test time limit).
async function runChild(mode, loopKillMs = null, stdinText = null) {
  const start = performance.now();
  const child = new Deno.Command(DENO, {
    args: [
      "run", "--no-prompt",
      `--allow-read=${PYODIDE},${CHILD},${SNAPSHOT}`,
      "--deny-net", "--deny-write", "--deny-env", "--deny-run", "--deny-sys", "--deny-ffi", "--deny-import",
      "--v8-flags=--max-old-space-size=128,--wasm-max-mem-pages=2048",
      CHILD, PYODIDE, SNAPSHOT, mode,
    ],
    clearEnv: true,
    env: { PATH: "/usr/local/bin:/usr/bin:/bin" },
    cwd: WORKDIR,
    stdin: stdinText === null ? "null" : "piped",
    stdout: "piped",
    stderr: "piped",
  }).spawn();

  // Every 50 ms: the child's peak resident memory (what the grader's watchdog reads), and the
  // moment the whole service used the most memory, with how each process and the cgroup count it.
  let peak = 0;
  let serviceAtPeak = null;
  let watching = true;
  const watcher = (async () => {
    while (watching) {
      const childNow = await residentMB(child.pid);
      peak = Math.max(peak, childNow.peak);
      const service = await serviceNowMB();
      if (service.current !== null && (serviceAtPeak === null || service.current > serviceAtPeak.serviceMB)) {
        const parentNow = await residentMB(Deno.pid);
        serviceAtPeak = {
          serviceMB: service.current,
          serviceAnonMB: service.anon,
          serviceFileMB: service.file,
          childAnonMB: Math.round(childNow.anon),
          childFileMB: Math.round(childNow.file),
          parentAnonMB: Math.round(parentNow.anon),
          parentFileMB: Math.round(parentNow.file),
        };
      }
      await new Promise((resolve) => setTimeout(resolve, 50));
    }
  })();
  let killedAt = null;
  const kill = () => {
    if (killedAt !== null) return;
    killedAt = performance.now();
    try {
      child.kill("SIGKILL");
    } catch {
      // already gone
    }
  };
  const hardKiller = setTimeout(kill, 180000);
  let loopKiller = null;

  if (stdinText !== null) {
    const writer = child.stdin.getWriter();
    await writer.write(new TextEncoder().encode(stdinText));
    await writer.close();
  }

  // Read stdout as it comes, up to 64 KB, so the loop timer can start when the loop starts.
  const stderrText = new Response(child.stderr).text();
  let stdoutText = "";
  const decoder = new TextDecoder();
  for await (const chunk of child.stdout) {
    if (stdoutText.length < 65536) stdoutText += decoder.decode(chunk, { stream: true });
    if (loopKillMs !== null && loopKiller === null && stdoutText.includes('"spinning":true')) {
      loopKiller = setTimeout(kill, loopKillMs);
    }
  }
  const status = await child.status;
  const exitedAt = performance.now();
  clearTimeout(hardKiller);
  if (loopKiller !== null) clearTimeout(loopKiller);
  watching = false;
  await watcher;

  const lines = stdoutText.slice(0, 65536).trim().split("\n").filter(Boolean)
    .map((line) => {
      try {
        return JSON.parse(line);
      } catch {
        return { raw: line.slice(0, 200) };
      }
    });
  return {
    mode,
    childTotalMs: Math.round(exitedAt - start),
    childExitCode: status.code,
    childPeakRssMB: Math.round(peak),
    serviceAtPeak,
    killToExitMs: killedAt === null ? null : Math.round(exitedAt - killedAt),
    child: lines,
    childStderrTail: (await stderrText).slice(-300),
  };
}

// Self-test at start-up, one child after the other (as in the grader).
const selfTest = { state: "running" };
(async () => {
  try {
    selfTest.serverReadyMs = Math.round(performance.now());
    selfTest.trivial = await runChild("trivial");
    selfTest.bomb = await runChild("bomb");
    selfTest.spin = await runChild("spin", 2000);
    selfTest.escape = await runChild("escape");
    selfTest.calibrate = await runChild("calibrate", null, await Deno.readTextFile(CALIBRATION));
    selfTest.parentRssMB = Math.round(Deno.memoryUsage().rss / 1048576);
    selfTest.containerPeakMB = await containerPeakMB();
    selfTest.containerLimitMB = await containerLimitMB();
    selfTest.finishedAfterBootMs = Math.round(performance.now());
    selfTest.state = "done";
  } catch (e) {
    selfTest.state = "failed";
    selfTest.error = String(e && e.message).slice(0, 300);
  }
})();

const publicHeaders = { "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" };
Deno.serve({ hostname: "0.0.0.0", port: PORT }, (req) => {
  const url = new URL(req.url);
  if (req.method === "GET" && url.pathname === "/health") {
    return new Response("ok", { headers: publicHeaders });
  }
  if (req.method === "GET" && url.pathname === "/stats") {
    return Response.json({
      bootAt: bootAt.toISOString(),
      uptimeMs: Math.round(performance.now()),
      deno: Deno.version.deno,
      selfTest,
    }, { headers: publicHeaders });
  }
  return new Response("not found", { status: 404 });
});
