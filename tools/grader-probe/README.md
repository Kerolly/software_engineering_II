# Grader probe (SCRUM-237)

> **An experiment, not production code.** Two small services for the hosting test in [grader.md, section 5](../../docs/design/grader.md#5-hosting-decision-and-test). The grader itself is step 2 of the implementation outline. The Render services are deleted after the measurements; this folder stays so the test can be repeated.

**Grader probe** (this folder). It uses:

- the same Deno 2.9.6 and Pyodide 314.0.8 as the grader;
- the same memory snapshot;
- the same child flags and memory cap.

At every start (so at every Render wake-up) it runs a self-test, one child after the other, and publishes the times and memory figures at `GET /stats`:

1. three trivial tests;
2. a memory bomb;
3. an endless loop, killed 2 s after it starts (how fast a kill works when the child uses all the CPU);
4. escape attempts through the JavaScript bridge: read the parent's environment, its own environment and `/etc/passwd`, read an environment variable, write a file, run a command, open a network connection. Only the outcome is published, never what was read;
5. the time limit calibration: the reference solution and a naive but correct solution of each of the 25 problems run every test three times, sent to the child on stdin as the grader will send a submission. A slow recursive Fibonacci shows how fast a solution that should time out grows.

It runs nothing on request, so it needs **no secret**: `GET /health` and `GET /stats` are its only endpoints.

**Backend stand-in** (`backend-standin/`). It builds the backend of this branch and starts it **without a database**: Flyway off, Hibernate without JDBC metadata, no database health check. It measures Render's wake-up plus the Spring Boot start. A real start with Neon adds the connection, Flyway and the schema validation on top.

## Files

| File | What it does |
| --- | --- |
| `Dockerfile` | Grader probe: downloads Pyodide 314.0.8, builds the snapshot at build time, runs `server.js` as the `deno` user |
| `server.js` | The self-test at start-up, `GET /health` and `GET /stats` |
| `child.js` | The child: restores the snapshot, then runs one of the four fixed scenarios |
| `snap_make.js` | The build step that writes the snapshot |
| `calibration.json` | The 25 problems' tests with the reference and the naive solutions, made by `calibration/make_calibration.py` |
| `calibration/` | The naive solutions and the script that writes `calibration.json` (run it again when the problems change) |
| `measure.sh` | Wakes the backend, then the grader, times both, follows `/health` during the self-test, appends a line to `results.tsv` (ignored by git) |
| `backend-standin/Dockerfile` | Backend stand-in, built from the repository root |

## Deploy on Render (free, no card)

In Render: **New → Web Service → Public Git Repository**, URL `https://github.com/Kerolly/software_engineering_II`. No environment variables are needed.

| Setting | Grader probe | Backend stand-in |
| --- | --- | --- |
| Name | `kodeling-grader-probe` | `kodeling-backend-standin` |
| Branch | `docs/SCRUM-237-grader-design` | `docs/SCRUM-237-grader-design` |
| Region | Frankfurt | Frankfurt |
| Language | Docker | Docker |
| Root Directory | *(empty)* | *(empty)* |
| Dockerfile Path | `tools/grader-probe/Dockerfile` | `tools/grader-probe/backend-standin/Dockerfile` |
| Docker Build Context Directory | `tools/grader-probe` | *(empty: the repository root)* |
| Instance Type | Free | Free |
| Health Check Path | `/health` | `/actuator/health/liveness` |

A service deployed from a public URL does not redeploy on push. After a change, use **Manual Deploy → Deploy latest commit**.

Check: `https://<grader-probe>/stats` shows `selfTest.state: "done"` about a minute after the start, and `https://<backend-standin>/actuator/health/liveness` answers `{"status":"UP"}`.

## Measure

From any shell with `curl`:

```bash
export PROBE_URL=https://<grader-probe>.onrender.com
export BACKEND_URL=https://<backend-standin>.onrender.com
# at least 20 minutes after the last request to either service, so both are asleep:
bash measure.sh cold
```

Repeat on three different days and keep the median.

**What to read in each line:**

| Value | Meaning | Goes to grader.md, section 5 |
| --- | --- | --- |
| 3rd column | Seconds (and HTTP code) until the backend answered: Render's wake-up plus the Spring Boot start | Backend part of "Both asleep" |
| 4th column | Seconds until the grader's `/health` answered, asked only after the backend answered | Part of "Grader asleep" |
| `selfTest.trivial.childTotalMs` | Child start from the snapshot plus three trivial tests, at Render's CPU | "Child start from the snapshot" |
| 4th column + `childTotalMs` | Grader asleep, a trivial submission | "Grader asleep" |
| 3rd + 4th column + `childTotalMs` | Both asleep, the Submit is the first request after the pause (the early wake-up does not help) | "Both asleep" |
| 5th column | The slowest `/health` while children were starting | Health check under load (should stay under 1 s) |
| `selfTest.trivial.child[1].testsMs`, plus a `warm` `/health` time | What a warm Submit costs once a child is ready | "Grader awake" |
| `selfTest.containerPeakMB` (`containerLimitMB` is about 512) | Peak memory of the whole service as the cgroup counts it, memory bomb included | "Peak memory" |
| `selfTest.bomb.serviceAtPeak` | At the service's peak: the cgroup's total, anonymous memory and file cache, and each process's anonymous memory and mapped files | Section 3, the two ways of counting memory |
| `selfTest.bomb.child[1]` | Should be `MemoryError after ... MB`, with `nextRun` `45` | Check only |
| `selfTest.spin.killToExitMs` | Time from the kill to the end of the process | Kill latency |
| `selfTest.escape.child[1].escape` | Every attempt should be `denied` | Check only |
| `selfTest.calibrate.child[1].calibration` | The slowest test and all the tests of each problem, in milliseconds, for both solutions | The time limits (section 3) |
| `bootAt` | On a `cold` line it must be a few seconds before the measurement | Check only |

## Clean up

Delete both Render services when the measurements are in, so they use no free hours.
