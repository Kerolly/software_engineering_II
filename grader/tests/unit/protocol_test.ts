import { DEFAULT_LIMITS } from "../../src/config.ts";
import { display, isTree, parseChildLine } from "../../src/protocol.ts";
import { assert, assertEquals } from "../assert.ts";

const parse = (value: unknown) =>
  parseChildLine(typeof value === "string" ? value : JSON.stringify(value), DEFAULT_LIMITS);
const resultLine = (extra: Record<string, unknown> = {}) => ({
  type: "result",
  index: 1,
  value: ["n", 1],
  unsupported: null,
  error: null,
  stdout: "",
  ...extra,
});

Deno.test("protocol: valid messages", () => {
  assertEquals(parse({ type: "ready" }), { type: "ready" });
  assertEquals(parse({ type: "loaded" }), { type: "loaded" });
  assertEquals(parse(resultLine())?.type, "result");
  assertEquals(
    parse({ type: "compileError", error: { type: "SyntaxError", message: "x", line: 2 } })?.type,
    "compileError",
  );
});

Deno.test("protocol: anything else is rejected", () => {
  for (
    const line of [
      "not json",
      "[]",
      '{"type":"ready","extra":1}',
      JSON.stringify({ index: 1, status: "PASSED" }),
      JSON.stringify(resultLine({ status: "PASSED" })),
      JSON.stringify(resultLine({ index: "1" })),
      JSON.stringify(resultLine({ value: [1] })),
      JSON.stringify(resultLine({ value: ["n", 1.5] })),
      JSON.stringify(resultLine({ value: ["f", "1"] })),
      JSON.stringify(resultLine({ value: ["d", [["a", ["z"]], ["a", ["z"]]]] })),
      JSON.stringify(resultLine({ stdout: "x".repeat(5000) })),
      JSON.stringify(resultLine({ error: { type: "E", message: "m", line: 0 } })),
      JSON.stringify(resultLine({ error: { type: "E", message: "m", line: 1 } })),
      JSON.stringify(resultLine({ value: null })),
    ]
  ) {
    assertEquals(parse(line), null, line.slice(0, 80));
  }
});

Deno.test("protocol: a result carries exactly one outcome", () => {
  assert(parse(resultLine({ value: null, error: { type: "E", message: "m", line: 1 } })));
  assert(parse(resultLine({ value: null, unsupported: "unsupported return type: set" })));
});

Deno.test("protocol: depth of a value is capped", () => {
  let tree: unknown = ["z"];
  for (let i = 0; i < DEFAULT_LIMITS.valueDepth; i++) tree = ["l", [tree]];
  assert(isTree(tree, DEFAULT_LIMITS.valueDepth));
  assert(!isTree(["l", [tree]], DEFAULT_LIMITS.valueDepth));
});

Deno.test("protocol: display turns markers into their text", () => {
  assertEquals(display(["l", [["i", "18446744073709551616"], ["f", "nan"], ["z"], ["d", [["k", ["b", true]]]]]]), [
    "18446744073709551616",
    "nan",
    null,
    { k: true },
  ]);
});
