# Grader

The service that runs a submitted solution against the tests and returns a verdict per test, so the server decides the result and never the browser. Deno with Pyodide (Python 3.14 in WebAssembly), as designed in `docs/design/grader.md` (pull request #12) and reviewed in [submission-verification.md](../docs/design/submission-verification.md).

The backend calls `POST /grade` for each learner submission, for admin dry runs and to check the saved reference solution before publishing a problem. The shared backend client uses `GRADER_URL` and `GRADER_SHARED_SECRET`. The default URL is `http://127.0.0.1:${GRADER_PORT}` (port 8090 by default). Start the grader separately from `just dev`:

```bash
just grader        # build and start it in Docker on http://localhost:8090
just test-grader   # unit tests, the build-time self-check and the malicious payload tests
```

`GRADER_SHARED_SECRET` comes from your `.env` (see `.env.example`).

## How it works

```text
backend ──POST /grade (Bearer secret)──▶ parent (src/)              ──stdin: code, arguments──▶ child (child/child.js)
                                         auth, limits, queue,         ◀─stdout: one JSON line───  Pyodide from the snapshot,
                                         watchdog, comparison            per test (untrusted)       every permission denied
```

- **Parent** (`src/main.ts`): our code only, never user code. It checks the secret before reading the body, validates the request, keeps a queue, starts the children, compares the produced values with the expected ones and answers.
- **Child** (`child/child.js`): one fresh process per submission, restored from a memory snapshot built into the image. It gets the code and each test's arguments, **never the expected values**, and writes one JSON line per test. The parent treats every line as untrusted.
- **One child at a time**, plus one idle child started in advance. A child serves a single submission, so nothing passes from one submission to the next.

The child runs with:

```bash
deno run --no-prompt --no-config \
  --allow-read=/opt/pyodide,/opt/grader/child/child.js,/opt/grader/pyodide.snapshot \
  --deny-net --deny-write --deny-env --deny-run --deny-sys --deny-ffi --deny-import \
  --v8-flags=--max-old-space-size=128,--wasm-max-mem-pages=2048 \
  /opt/grader/child/child.js ...
```

with an empty environment, an empty working directory and `oom_score_adj` 1000 (if the service runs out of memory, the kernel kills the child, not the parent).

## API

**`GET /healthz`**: `200 ok`, without authentication and without doing any work. Render's health check and the backend's wake-up call use it.

**`POST /grade`**, with `Authorization: Bearer <GRADER_SHARED_SECRET>` and `Content-Type: application/json`:

```json
{
  "requestId": "0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44",
  "language": "PYTHON",
  "entryPoint": "solve",
  "code": "def solve(numbers):\n    return sum(numbers)\n",
  "tests": [
    { "index": 1, "args": [[1, 2, 3, 4]], "expected": 10 },
    { "index": 2, "args": [[]], "expected": 0 }
  ]
}
```

The answer has a result per test, in the order of the request:

```json
{
  "requestId": "0192f3a4-7c1e-7b2a-9d11-3f5a8c0e2b44",
  "outcome": "COMPLETED",
  "compileError": null,
  "tests": [
    { "index": 1, "status": "PASSED", "actualOutput": 10, "stdout": "", "error": null, "runtimeMs": 1 },
    { "index": 2, "status": "PASSED", "actualOutput": 0, "stdout": "", "error": null, "runtimeMs": 0 }
  ],
  "runtime": { "deno": "2.9.6", "pyodide": "314.0.8", "python": "3.14.2" }
}
```

- `outcome` is `COMPLETED`, or `COMPILE_ERROR` with `compileError` (type, message, line) and every test `NOT_EXECUTED`.
- Test statuses: `PASSED`, `WRONG_ANSWER`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `NOT_EXECUTED`. The backend derives the submission's status from them.
- `error.line` is a line of the user's code. Special `error.type` values: `MemoryLimitExceeded`, `OutputLimitExceeded`, `TimeLimitExceeded`, `InvalidOutput` (the child broke the protocol), `ProgramStopped` (the child died), `ReturnValueTooLarge`, `ReturnValueTooDeep`, `UnsupportedReturnValue` (with `WRONG_ANSWER`).
- When a test fails, times out or stops the child, the tests after it are `NOT_EXECUTED`. If the code raises while it loads, or the entry function is missing, every test is `RUNTIME_ERROR` with that error.
- Values are compared outside Python, with the rules of `docs/design/grader.md` section 2.1: a bool is never 1, floats within `max(1e-9 × max(|a|, |b|), 1e-9)`, a tuple counts as a list, dict keys must be strings, integers outside ±2^53, NaN and infinities are never equal. [tests/comparison-cases.json](tests/comparison-cases.json) lists the cases; the browser's Run must give the same verdicts.

| Status | When | What the backend does |
| --- | --- | --- |
| `401` | Missing or wrong secret, checked before the body is read | `INTERNAL_ERROR`, logged as an error |
| `413` | Body over 256 KB | Same |
| `400` | Invalid request: an unknown field, more than 50 tests, code over 16 KB, a value that is not plain JSON or an integer outside ±2^53 | Same |
| `429` | More than 20 requests with a wrong secret per minute from one client, or 120 in total. Requests with the right secret are never counted. | One retry after `Retry-After` |
| `503` | 10 requests already in the grader | One retry after `Retry-After` (30 s) |
| `500` | A child did not start twice in a row, or a bug | One retry |

If the caller closes the connection, the request leaves the queue, or its child is killed.

## Configuration

| Variable | Default | |
| --- | --- | --- |
| `GRADER_SHARED_SECRET` | none, required | At least 32 characters (`openssl rand -base64 32`). The `.env.example` value is refused on Render. |
| `GRADER_SHARED_SECRET_PREVIOUS` | empty | Also accepted, during a rotation |
| `PORT` | `8090` | Render sets it |
| `GRADER_TEST_MS` | `2000` | Wall clock per test, and for loading the code |
| `GRADER_TOTAL_MS` | `5000` | Wall clock for all the tests |
| `GRADER_CHILD_START_MS` | `30000` | Starting a child from the snapshot; one retry, then `500` |
| `GRADER_CHILD_MEMORY_MB` | `360` | Resident memory of a child, checked every 100 ms |
| `GRADER_QUEUE_SIZE` | `10` | Requests in the grader at once, the running one included |

The other limits (body, code size, tests, output and value caps, V8 limits, rate limits) are in [src/config.ts](src/config.ts), each with its own `GRADER_…` variable. They are the grader's own limits: a request cannot change them. The values come from the Render test in `docs/design/grader.md` section 3.

**Rotating the secret:** put the old value in `GRADER_SHARED_SECRET_PREVIOUS` and a new one in `GRADER_SHARED_SECRET` on the grader, then set the new value on the backend, then clear `GRADER_SHARED_SECRET_PREVIOUS`.

**Logs:** one JSON line per event, with the `requestId`, the statuses and the times. Never the code, the output, the produced values, the `Authorization` header or the secret.

## Tests

| What | Where | Runs |
| --- | --- | --- |
| Unit tests: comparison, request validation, the child's protocol, the secret, rate limits, queue | `tests/unit/` | `docker build --target test grader`, or `deno task test` in `grader/` |
| Self-check: a child from the snapshot grades a correct, a wrong and a broken solution | `src/selfcheck.ts` | Every image build; a broken snapshot fails the build |
| Malicious payloads (`docs/design/grader.md` section 8) and the comparison cases, against a running grader | `tests/payloads/` | `just test-grader`, and in CI against the image with 512 MB |

The payload tests cover: endless loops (while loading and in a test), the memory bomb under the WebAssembly cap, JavaScript `ArrayBuffer` and heap bombs, huge `print`, endless `stdout` and `stderr` from JavaScript, lines outside the protocol and forged lines, `os.fork`, `subprocess`, reading `/etc/passwd` and the parent's environment, `Deno.env`, writing files, starting processes, the child's permissions, exiting through `ctypes`, a flood of workers, deep recursion, unsupported and oversized return values, state between two submissions, the secret, the body cap, a full queue and a caller that gives up. Each one also checks that the next normal submission still passes.

## Updating Deno or Pyodide

Both are pinned: the images by digest in the [Dockerfile](Dockerfile), Pyodide by version and checksum. Dependabot proposes new Deno and Node.js images once a month; CI then rebuilds the snapshot and reruns every payload test. Pyodide comes from `npm pack` inside the Dockerfile, which Dependabot does not see: bump `PYODIDE_VERSION` and `PYODIDE_INTEGRITY` (`npm view pyodide@<version> dist.integrity`) by hand, in the same pull request as the frontend's Pyodide, and on every advisory.
