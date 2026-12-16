import assert from "node:assert/strict";
import { test } from "node:test";
import { interpret } from "../src/keys.ts";
import { TypingSync } from "../src/typing.ts";

const press = (key: string, code: string, on: string[] = [], mac = false) => interpret({
  key, code, isComposing: false, keyCode: 0,
  shiftKey: on.includes("Shift"), ctrlKey: on.includes("Control"), altKey: on.includes("Alt"), metaKey: on.includes("Meta"),
  getModifierState: (name: string) => on.includes(name),
} as unknown as KeyboardEvent, mac);

test("US keyboard sends keys", () => {
  assert.deepEqual(press("a", "KeyA"), { code: "KeyA", mods: 0, tap: false });
  assert.deepEqual(press("A", "KeyA", ["Shift"]), { code: "KeyA", mods: 1, tap: false });
  assert.deepEqual(press("A", "KeyA", ["CapsLock"]), { code: "KeyA", mods: 16, tap: false });
  assert.deepEqual(press("@", "Digit2", ["Shift"]), { code: "Digit2", mods: 1, tap: false });
  assert.deepEqual(press(" ", "Space"), { code: "Space", mods: 0, tap: false });
  assert.deepEqual(press("Enter", "Enter"), { code: "Enter", mods: 0, tap: false });
});

test("other keyboards send what is printed on the key", () => {
  assert.deepEqual(press("a", "KeyQ"), { text: "a" }); // French
  assert.deepEqual(press("z", "KeyY"), { text: "z" }); // German
  assert.deepEqual(press("ü", "BracketLeft"), { text: "ü" });
  assert.deepEqual(press('"', "Digit2", ["Shift"]), { text: '"' }); // British
  assert.deepEqual(press("क", "KeyK"), { text: "क" }); // Hindi InScript
  assert.deepEqual(press("я", "KeyZ"), { text: "я" }); // Russian
});

test("characters behind AltGr and Option are text, not shortcuts", () => {
  assert.deepEqual(press("@", "KeyQ", ["Control", "Alt", "AltGraph"]), { text: "@" });
  assert.deepEqual(press("€", "KeyE", ["Alt", "AltGraph"]), { text: "€" });
  assert.deepEqual(press("å", "KeyA", ["Alt"], true), { text: "å" });
  assert.deepEqual(press("f", "KeyF", ["Alt"]), { code: "KeyF", mods: 4, tap: false });
});

test("shortcuts follow the letter, or its place where there is none", () => {
  assert.deepEqual(press("a", "KeyQ", ["Control"]), { code: "KeyA", mods: 2, tap: false });
  assert.deepEqual(press("म", "KeyC", ["Control"]), { code: "KeyC", mods: 2, tap: false });
});

test("Cmd on a Mac is Ctrl, and nothing stays pressed", () => {
  assert.deepEqual(press("c", "KeyC", ["Meta"], true), { code: "KeyC", mods: 2, tap: true });
  assert.deepEqual(press("Z", "KeyZ", ["Meta", "Shift"], true), { code: "KeyZ", mods: 3, tap: true });
  assert.deepEqual(press("e", "KeyE", ["Meta"]), { code: "KeyE", mods: 8, tap: false });
});

test("accents and input methods are left to the browser", () => {
  assert.equal(press("Dead", "Quote"), "compose");
  assert.equal(press("Process", "KeyN"), "compose");
});

test("touch keyboards without codes", () => {
  assert.deepEqual(press("Backspace", ""), { code: "Backspace", mods: 0, tap: false });
  assert.deepEqual(press("a", ""), { text: "a" });
});

test("typing repeats what a field contains", () => {
  let desktop: string[] = [];
  let writes = 0;
  const sync = new TypingSync((n) => { desktop = desktop.slice(0, -n); }, (t) => { desktop.push(...t); writes++; });
  const is = (text: string) => assert.equal(desktop.join(""), text);
  for (const text of ["h", "he", "hel"]) sync.update(text, true);
  is("hel");
  sync.update("help ", false);
  is("help ");
  sync.update("help नम", true);
  is("help ");
  writes = 0;
  sync.update("help नमस्ते", false);
  is("help नमस्ते");
  assert.equal(writes, 1);
  sync.update("help नमस्ते 😀", false);
  sync.update("help नमस्ते ", false); // an emoji is one character
  is("help नमस्ते ");
  sync.forget();
  sync.update("x", false);
  is("help नमस्ते x");
});
