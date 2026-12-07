# Same-service test (grader.md, section 5.1)

> **An experiment, not production code.** It answers one question: can the grader run inside the backend's Render service instead of a service of its own? The answer and the numbers are in [grader.md, section 5.1](../../../docs/design/grader.md#51-the-backend-and-the-grader-in-one-service).

One image holds both:

- **the backend**, built from `backend/`, as uid 10001, with the container's environment (the database settings);
- **the grader probe** from the folder above, unchanged, as uid 1993 (`deno`), with an empty environment (`env -i`).

The start script stops the container when either process exits, as Render would restart the whole service. The probe runs its self-test at every start, as in section 5: trivial run, memory bomb, endless loop, escape attempts, calibration.

Unlike the real design, the probe listens on all interfaces, so the measurement can reach it; the grader in variant C would listen on `127.0.0.1` only.

## Files

| File | What it does |
| --- | --- |
| `Dockerfile` | The combined image. Build context: the repository root. |
| `start.sh` | Starts the backend, the probe or both, each as its own user (`RUN`, `GRADER_DELAY`, `PORT`, `GRADER_PORT`) |
| `measure.py` | Runs one scenario with Render's limits (512 MB, 0.1 CPU), times the backend and the probe, samples the container's memory and `GET /api/v1/ping`, and writes `result-<name>.json` (ignored by git) |

## Run it locally

Needs Docker on Linux (the script reads the container's cgroup), Python 3 and a PostgreSQL on `localhost:5432`, for example `just infra`.

```bash
docker build -f tools/grader-probe/same-service/Dockerfile -t grader-same-service .
set -a; . ./.env; set +a          # SPRING_DATASOURCE_URL / _USERNAME / _PASSWORD
cd tools/grader-probe/same-service

python3 measure.py grader-alone - 11001 -e RUN=grader
python3 measure.py backend-alone 12000 - -e RUN=backend
python3 measure.py both-cold 13000 13001                      # both start together, like a cold wake-up
python3 measure.py both-warm 14000 14001 -e GRADER_DELAY=240  # the probe starts once the backend is up
python3 measure.py both-warm-small-jvm 15000 15001 -e GRADER_DELAY=240 \
  -e "JAVA_OPTS=-XX:+UseSerialGC -Xmx160m -Xms32m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -XX:TieredStopAtLevel=1 -Xss512k -XX:+ExitOnOutOfMemoryError"
```

The numbers in section 5.1 were taken with the backend of SCRUM-235 (#13); until that is merged, build from its branch to compare.

The scenarios can run at the same time: each container has its own CPU quota. `GRADER_DELAY` must be longer than the backend's start (about 170 s at 0.1 CPU).

## What to read

| Value | Meaning |
| --- | --- |
| `backendReadyS` | Seconds until `/actuator/health/liveness` answered |
| `childStartsMs` | How long each of the five children took to restore the snapshot |
| `peakMB` | The container's peak memory as its cgroup counts it (Render's 512 MB follows the same count) |
| `oomKilled`, `running` | Whether the kernel killed a process in the container, and whether the container still runs |
| `pingBeforeGrader`, `pingWhileGrader` | `GET /api/v1/ping` before the probe started and while its children ran |
| `result-<name>.json` → `stats.selfTest.bomb.serviceAtPeak` | At the memory bomb's peak: the service, the child and the parent, in MB |

To see who the kernel kills when a child goes past the shared limit, run a JavaScript `ArrayBuffer` bomb with the child's flags in a running `both-warm` container, as the probe's user:

```bash
docker exec -u 1993 both-warm bash -c 'echo "const a = []; for (;;) { const b = new ArrayBuffer(16 << 20); new Uint8Array(b).fill(1); a.push(b); }" > /tmp/ab.js &&
  cd /opt/grader/empty && deno run --no-prompt --allow-read=/tmp/ab.js --deny-net --deny-write --deny-env \
  --deny-run --deny-sys --deny-ffi --deny-import --v8-flags=--max-old-space-size=128 /tmp/ab.js; echo "exit $?"'
curl -s localhost:14000/api/v1/ping
```

Exit code 137 with the backend still answering means the kernel chose the child.

Clean up with `docker rm -f grader-alone backend-alone both-cold both-warm both-warm-small-jvm`.
