import assert from "node:assert/strict";
import { test } from "node:test";
import { code, formatCode, sign } from "../src/pairing.ts";

// The same values are checked in engine/core/src/pairing.rs.
test("agrees with the phone", () => {
  assert.equal(sign("secret", "phone", "nonce", "v=0\r\n"), "86e8e7325884e6f5ed7596159768ab2abd391916b56114a80c17e5d26c4c9094");
  assert.equal(code("offer", "answer", "a", "b"), 896_249);
});

test("shows six digits", () => {
  assert.equal(formatCode(4821), "004 821");
  assert.equal(formatCode(999_999), "999 999");
});
