// The grader's parent process. It never runs user code: each submission runs in a child process
// with every permission denied (child/child.js). It runs with --allow-all because it starts the
// children and reads /proc for the memory watchdog (docs/design/grader.md, section 4).

import { FailureLimiter, SecretChecker } from "./auth.ts";
import { type Config, loadConfig } from "./config.ts";
import { log } from "./log.ts";
import { Queue } from "./queue.ts";
import { Runner, type RuntimeVersions } from "./runner.ts";
import { createHandler } from "./server.ts";

export async function runtimeVersions(pyodideDir: string): Promise<RuntimeVersions> {
  const pkg = JSON.parse(await Deno.readTextFile(`${pyodideDir}/package.json`));
  const lock = JSON.parse(await Deno.readTextFile(`${pyodideDir}/pyodide-lock.json`));
  return { deno: Deno.version.deno, pyodide: String(pkg.version), python: String(lock.info.python) };
}

async function main() {
  let config: Config;
  try {
    config = loadConfig((name) => Deno.env.get(name));
  } catch (error) {
    console.error(`grader: ${(error as Error).message}`);
    Deno.exit(1);
  }

  const runner = new Runner(config.paths, config.limits, await runtimeVersions(config.paths.pyodideDir));
  // Start the first child at once, so it is usually ready when the first request arrives.
  runner.warm();

  const handler = createHandler({
    limits: config.limits,
    secrets: await SecretChecker.create(config.secrets),
    failures: new FailureLimiter(config.limits.authFailuresPerClient, config.limits.authFailuresTotal),
    queue: new Queue(config.limits.queueSize),
    grader: runner,
  });

  const server = Deno.serve({
    hostname: config.hostname,
    port: config.port,
    onListen: ({ hostname, port }) => log({ event: "listening", hostname, port }),
  }, handler);

  const shutdown = async () => {
    log({ event: "stopping" });
    await runner.stop();
    await server.shutdown();
    Deno.exit(0);
  };
  Deno.addSignalListener("SIGTERM", shutdown);
  Deno.addSignalListener("SIGINT", shutdown);
}

if (import.meta.main) await main();
