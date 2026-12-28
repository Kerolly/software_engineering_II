import { closeEnough, equals } from "../../src/compare.ts";
import type { Tree } from "../../src/protocol.ts";
import type { Json } from "../../src/types.ts";
import { assert, assertEquals } from "../assert.ts";

const cases: [string, Tree, Json, boolean][] = [
  ["int equals int", ["n", 6], 6, true],
  ["int differs", ["n", 6], 7, false],
  ["True is not 1", ["b", true], 1, false],
  ["1 is not True", ["n", 1], true, false],
  ["bool equals bool", ["b", false], false, true],
  ["float tolerance", ["r", 0.30000000000000004], 0.3, true],
  ["float really differs", ["r", 0.3001], 0.3, false],
  ["int against a float", ["n", 2], 2.5, false],
  ["large ints are exact", ["n", 1_000_000_000_000_000], 1_000_000_000_000_001, false],
  ["int outside 2^53 never equal", ["i", "18446744073709551616"], 18446744073709551616, false],
  ["nan never equal", ["f", "nan"], 0, false],
  ["None equals null", ["z"], null, true],
  ["None is not 0", ["z"], 0, false],
  ["string", ["s", "abc"], "abc", true],
  ["string is not a number", ["s", "1"], 1, false],
  ["list in order", ["l", [["n", 1], ["n", 2]]], [1, 2], true],
  ["list order matters", ["l", [["n", 2], ["n", 1]]], [1, 2], false],
  ["list length", ["l", [["n", 1]]], [1, 2], false],
  ["dict without key order", ["d", [["b", ["n", 2]], ["a", ["n", 1]]]], { a: 1, b: 2 }, true],
  ["dict missing key", ["d", [["a", ["n", 1]]]], { a: 1, b: 2 }, false],
  ["dict extra key", ["d", [["a", ["n", 1]], ["c", ["n", 3]]]], { a: 1 }, false],
  ["dict is not a list", ["d", []], [], false],
  ["list is not a dict", ["l", []], {}, false],
  ["nested", ["l", [["d", [["x", ["l", [["r", 1.5]]]]]]]], [{ x: [1.5] }], true],
];

for (const [name, actual, expected, equal] of cases) {
  Deno.test(`compare: ${name}`, () => assertEquals(equals(actual, expected), equal));
}

Deno.test("closeEnough uses an absolute floor near zero", () => {
  assert(closeEnough(0, 1e-10));
  assert(!closeEnough(0, 1e-8));
  assert(closeEnough(1e12, 1e12 + 1e2));
});
