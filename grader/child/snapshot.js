// Image build step (trusted, no user code): start Pyodide once and save a memory snapshot.
// Every child restores it, so each submission gets a clean interpreter in seconds instead of
// initializing Python from scratch (about 6 s against 52 s at 0.1 CPU, docs/design/grader.md).
//
//   deno run --allow-read=<pyodide> --allow-write=<snapshot> snapshot.js <pyodide> <snapshot>
const [pyodideDir, out] = Deno.args;
const { loadPyodide } = await import("file://" + pyodideDir + "/pyodide.mjs");
const pyodide = await loadPyodide({ indexURL: pyodideDir + "/", _makeSnapshot: true });
// The modules the harness in child.js imports, and the ones solutions use most, so a child does
// not load them during a submission (at 0.1 CPU an import can take a large part of a test's 2 s).
pyodide.runPython(
  "import io, json, sys, traceback, math, collections, itertools, functools, heapq, bisect, re, string",
);
const snapshot = pyodide.makeMemorySnapshot();
await Deno.writeFile(out, snapshot);
console.log(`snapshot written: ${out}, ${Math.round(snapshot.length / 1048576)} MB`);
