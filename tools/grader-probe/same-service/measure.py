"""Runs one scenario of the same-service test (grader.md, section 5.1) and writes result-<name>.json.

Usage (from any folder, Docker running locally):
  python3 measure.py <name> <backend port or -> <grader port or -> [extra docker run arguments...]

The container gets Render's limits (512 MB, 0.1 CPU) and the host network, so the backend reaches a
PostgreSQL on localhost (for example the one `just infra` starts). The database settings come from
SPRING_DATASOURCE_URL / _USERNAME / _PASSWORD in this shell's environment.
"""
import json
import os
import statistics
import subprocess
import sys
import time
import urllib.request

IMAGE = os.environ.get("IMAGE", "grader-same-service")
name, backend_port, grader_port, extra = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]


def http(url, timeout):
    start = time.time()
    try:
        with urllib.request.urlopen(url, timeout=timeout) as response:
            return response.status, time.time() - start, response.read()
    except Exception:
        return None, time.time() - start, b""


def docker(*args):
    return subprocess.run(["docker", *args], capture_output=True, text=True).stdout.strip()


env = []
for key in ("SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD"):
    if key in os.environ:
        env += ["-e", key]
if backend_port != "-":
    env += ["-e", f"PORT={backend_port}"]
if grader_port != "-":
    env += ["-e", f"GRADER_PORT={grader_port}"]

docker("rm", "-f", name)
t0 = time.time()
cid = docker("run", "-d", "--name", name, "--network", "host", "--memory=512m", "--memory-swap=512m",
             "--cpus=0.1", *env, *extra, IMAGE)

# The container's memory as its cgroup counts it (cgroup v1 or v2, Docker's cgroupfs driver).
CGROUPS = [(f"/sys/fs/cgroup/memory/docker/{cid}/", "memory.usage_in_bytes", "memory.max_usage_in_bytes", "total_rss"),
           (f"/sys/fs/cgroup/docker/{cid}/", "memory.current", "memory.peak", "anon")]


def memory_mb():
    for folder, usage_file, _, anon_key in CGROUPS:
        try:
            usage = int(open(folder + usage_file).read())
            stat = dict(line.split() for line in open(folder + "memory.stat").read().splitlines() if line)
            return round(usage / 1048576), round(int(stat.get(anon_key, 0)) / 1048576)
        except OSError:
            continue
    return None, None


def peak_mb():
    """The cgroup's own peak, which the 0.5 s samples can miss."""
    for folder, _, peak_file, _ in CGROUPS:
        try:
            return round(int(open(folder + peak_file).read()) / 1048576)
        except (OSError, ValueError):
            continue
    return None


result = {"name": name, "backendReadyS": None, "graderReadyS": None, "pings": [], "memory": []}
stats, last_ping = None, -10.0
while time.time() - t0 < 1500:
    now = time.time() - t0
    usage, anon = memory_mb()
    if usage is not None:
        result["memory"].append([round(now, 1), usage, anon])
    if docker("inspect", "-f", "{{.State.Running}}", name) != "true":
        result["exitedAfterS"] = round(now, 1)
        break
    if backend_port != "-" and result["backendReadyS"] is None:
        if http(f"http://localhost:{backend_port}/actuator/health/liveness", 5)[0] == 200:
            result["backendReadyS"] = round(now, 1)
    if grader_port != "-" and result["graderReadyS"] is None:
        if http(f"http://localhost:{grader_port}/health", 5)[0] == 200:
            result["graderReadyS"] = round(now, 1)
    if result["backendReadyS"] is not None and now - last_ping >= 2:
        last_ping = now
        status, seconds, _ = http(f"http://localhost:{backend_port}/api/v1/ping", 60)
        result["pings"].append([round(now, 1), status, round(seconds * 1000)])
    if result["graderReadyS"] is not None:
        status, _, body = http(f"http://localhost:{grader_port}/stats", 10)
        if status == 200:
            stats = json.loads(body)
            done = stats.get("selfTest", {}).get("state") in ("done", "failed")
            if done and (backend_port == "-" or len(result["pings"]) >= 5):
                break
    elif grader_port == "-" and len(result["pings"]) >= 30:
        break
    time.sleep(0.5)

result["totalS"] = round(time.time() - t0, 1)
result["peakMB"] = peak_mb() or max((m[1] for m in result["memory"]), default=None)
result["state"] = json.loads(docker("inspect", "-f", "{{json .State}}", name) or "{}")
result["stats"] = stats
graded_from = result["graderReadyS"] if result["graderReadyS"] is not None else float("inf")
ok = [p for p in result["pings"] if p[1] == 200]
for label, pings in (("pingBeforeGrader", [p for p in ok if p[0] < graded_from]),
                     ("pingWhileGrader", [p for p in ok if p[0] >= graded_from])):
    latencies = [p[2] for p in pings]
    result[label] = {"n": len(latencies), "medianMs": statistics.median(latencies) if latencies else None,
                     "maxMs": max(latencies) if latencies else None}
with open(f"result-{name}.json", "w") as f:
    json.dump(result, f, indent=1)

self_test = (stats or {}).get("selfTest", {})
print(json.dumps({
    "name": name,
    "backendReadyS": result["backendReadyS"],
    "peakMB": result["peakMB"],
    "oomKilled": result["state"].get("OOMKilled"),
    "running": result["state"].get("Running"),
    "childStartsMs": [((self_test.get(m) or {}).get("child") or [{}])[0].get("restoreMs")
                      for m in ("trivial", "bomb", "spin", "escape", "calibrate")],
    "bomb": (((self_test.get("bomb") or {}).get("child") or [{}, {}])[1:] or [{}])[0].get("bomb"),
    "pingBeforeGrader": result["pingBeforeGrader"],
    "pingWhileGrader": result["pingWhileGrader"],
}))
