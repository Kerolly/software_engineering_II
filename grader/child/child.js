// The child: the only process that runs user code.
//
// The parent starts one child per submission, with every permission denied except reading
// Pyodide, this file and the snapshot (see runChildCommand in ../src/child.ts). The child:
//   1. restores Pyodide from the memory snapshot, sets up the harness and writes {"type":"ready"};
//   2. reads one job from stdin: the code, the entry point, the limits and each test's
//      arguments (never the expected values), and writes {"type":"started"}: the time limits
//      count from here, so our own set-up never takes the user's time;
//   3. writes one JSON line when the code is loaded (or did not compile, or failed to load),
//      then one line per test, in order.
//
// The parent treats every line as untrusted: user code can also write to stdout through
// JavaScript. A forged line is no worse than hard-coding the answer; anything out of order
// kills the child.

const [pyodideDir, snapshotPath] = Deno.args;

const encoder = new TextEncoder();
function emit(message) {
  const bytes = encoder.encode(JSON.stringify(message) + "\n");
  let written = 0;
  while (written < bytes.length) {
    written += Deno.stdout.writeSync(bytes.subarray(written));
  }
}

const { loadPyodide } = await import("file://" + pyodideDir + "/pyodide.mjs");
const pyodide = await loadPyodide({
  indexURL: pyodideDir + "/",
  _loadSnapshot: await Deno.readFile(snapshotPath),
});
// Python's own writes to the process stdout and stderr (os.write, sys.__stdout__) are dropped,
// so they cannot reach the parent. The harness captures print() per test instead.
pyodide.setStdout({ batched: () => {} });
pyodide.setStderr({ batched: () => {} });
// input() fails at once instead of reading the job.
pyodide.setStdin({ error: true });

// The harness lives in its own namespace; user code runs in a separate one.
const HARNESS = String.raw`
import io
import json
import sys
import traceback

FILENAME = "<solution>"


class Limits:
    stdout_chars = 4096
    value_bytes = 8192
    value_depth = 32


class CappedWriter(io.TextIOBase):
    """Keeps at most Limits.stdout_chars characters of what the code prints."""

    def __init__(self):
        self.parts = []
        self.size = 0
        self.truncated = False

    def writable(self):
        return True

    def write(self, text):
        if not isinstance(text, str):
            raise TypeError("write() argument must be str")
        if self.truncated:
            return len(text)
        room = Limits.stdout_chars - self.size
        if len(text) > room:
            self.parts.append(text[:room])
            self.size = Limits.stdout_chars
            self.truncated = True
        else:
            self.parts.append(text)
            self.size += len(text)
        return len(text)

    def value(self):
        text = "".join(self.parts)
        return text + "\n[output truncated]" if self.truncated else text


def error_info(exc):
    if isinstance(exc, MemoryError):
        kind, message = "MemoryLimitExceeded", "Memory limit exceeded"
    else:
        kind = type(exc).__name__
        try:
            message = str(exc)
        except BaseException:
            message = "<the error message could not be shown>"
    line = None
    if isinstance(exc, SyntaxError) and exc.filename == FILENAME:
        line = exc.lineno
        message = exc.msg
    else:
        for frame, lineno in traceback.walk_tb(exc.__traceback__):
            if frame.f_code.co_filename == FILENAME:
                line = lineno
    return {"type": str(kind)[:100], "message": str(message)[:1000], "line": line}


class Unsupported(Exception):
    pass


class TooLarge(Exception):
    pass


class TooDeep(Exception):
    pass


SAFE_INT = 2 ** 53


def encode(value, depth, budget):
    """Turns a returned value into a tagged tree, so the parent can tell an int from a float,
    a tuple from a list and a real string from a marker. Raises if the value cannot be sent."""
    if depth > Limits.value_depth:
        raise TooDeep()
    budget[0] -= 8
    if budget[0] < 0:
        raise TooLarge()
    if value is None:
        return ["z"]
    if value is True or value is False:
        return ["b", value]
    if isinstance(value, int):
        if -SAFE_INT <= value <= SAFE_INT:
            return ["n", int(value)]
        try:
            text = str(int(value))
        except ValueError:
            text = "an integer with too many digits"
        budget[0] -= len(text)
        return ["i", text]
    if isinstance(value, float):
        if value != value or value in (float("inf"), float("-inf")):
            return ["f", repr(float(value))]
        return ["r", float(value)]
    if isinstance(value, str):
        budget[0] -= len(value)
        if budget[0] < 0:
            raise TooLarge()
        return ["s", str(value)]
    if isinstance(value, (list, tuple)):
        return ["l", [encode(item, depth + 1, budget) for item in value]]
    if isinstance(value, dict):
        items = []
        for key, item in value.items():
            if not isinstance(key, str):
                raise Unsupported("dictionary keys must be strings")
            budget[0] -= len(key)
            items.append([str(key), encode(item, depth + 1, budget)])
        return ["d", items]
    raise Unsupported("unsupported return type: " + type(value).__name__)


def plain(tree):
    tag = tree[0]
    if tag == "z":
        return None
    if tag in ("b", "n", "r", "s", "i", "f"):
        return tree[1]
    if tag == "l":
        return [plain(item) for item in tree[1]]
    return {key: plain(item) for key, item in tree[1]}


user = {"__name__": "__main__"}
entry = None
captured = CappedWriter()


def capture():
    global captured
    captured = CappedWriter()
    sys.stdout = captured
    sys.stderr = captured


def configure(stdout_chars, value_bytes, value_depth):
    Limits.stdout_chars = stdout_chars
    Limits.value_bytes = value_bytes
    Limits.value_depth = value_depth


def load(code, entry_point):
    """Compiles and runs the module code. Returns the status as JSON."""
    global entry
    try:
        compiled = compile(code, FILENAME, "exec")
    except BaseException as exc:
        return json.dumps({"type": "compileError", "error": error_info(exc)})
    capture()
    try:
        exec(compiled, user)
    except BaseException as exc:
        return json.dumps({"type": "loadError", "error": error_info(exc)})
    function = user.get(entry_point)
    if not callable(function):
        return json.dumps({"type": "loadError", "error": {
            "type": "NameError",
            "message": "the function '%s' is not defined" % entry_point,
            "line": None,
        }})
    entry = function
    return json.dumps({"type": "loaded"})


keep_load_output = [True]


def run_test(index, args_json):
    """Calls the entry point with fresh arguments. Returns the result line as JSON.
    What the module code printed while it loaded is shown with the first test."""
    if keep_load_output[0]:
        keep_load_output[0] = False
    else:
        capture()
    result = {"type": "result", "index": index, "value": None, "unsupported": None, "error": None}
    try:
        returned = entry(*json.loads(args_json))
        budget = [Limits.value_bytes]
        tree = encode(returned, 0, budget)
        if len(json.dumps(plain(tree), ensure_ascii=False).encode("utf-8")) > Limits.value_bytes:
            raise TooLarge()
        result["value"] = tree
    except Unsupported as exc:
        result["unsupported"] = str(exc)
    except TooLarge:
        result["error"] = {"type": "ReturnValueTooLarge", "message": "return value too large", "line": None}
    except TooDeep:
        result["error"] = {"type": "ReturnValueTooDeep", "message": "return value too deeply nested", "line": None}
    except BaseException as exc:
        result["error"] = error_info(exc)
    result["stdout"] = captured.value()
    return json.dumps(result)
`;

const harness = pyodide.toPy({});
pyodide.runPython(HARNESS, { globals: harness });
const call = (name, ...args) => harness.get(name)(...args);

emit({ type: "ready" });

const job = JSON.parse(await new Response(Deno.stdin.readable).text());
call("configure", job.limits.stdoutChars, job.limits.valueBytes, job.limits.valueDepth);
emit({ type: "started" });
const loaded = JSON.parse(call("load", job.code, job.entryPoint));
emit(loaded);
if (loaded.type === "loaded") {
  for (const test of job.tests) {
    emit(JSON.parse(call("run_test", test.index, JSON.stringify(test.args))));
  }
}
emit({ type: "done" });
