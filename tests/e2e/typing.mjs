// Types in several languages and keyboard layouts and checks what arrives on the phone, in one of
// Android's own text fields and in one on a web page.
//
//   scripts/run.sh --unplug <serial>
//   adb -s <serial> forward tcp:8788 tcp:8787
//   npm run test:typing -- <serial> [host:port]
import puppeteer from "puppeteer-core";
import { execFileSync } from "node:child_process";

const [serial, host = "localhost:8788"] = process.argv.slice(2);
if (!serial) throw new Error("usage: npm run test:typing -- <serial> [host:port]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const sh = (command) => execFileSync(adbPath, ["-s", serial, "shell", command]).toString();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const activity = "com.xploitwizer.deskwizer/.test.TypingActivity";
let failures = 0;

const decode = (name, dump) => {
  const m = dump.match(new RegExp(`${name} ([\\d ]*)\\.`));
  return m && String.fromCodePoint(...m[1].split(" ").filter(Boolean).map(Number));
};
const read = (name) => decode(name, sh(`dumpsys activity ${activity}`));
const closeApp = () => {
  for (const m of sh("am stack list").matchAll(/taskId=(\d+): com\.xploitwizer\.deskwizer\/\S*TypingActivity/g)) sh(`am stack remove ${m[1]}`);
};

const token = sh("cat /data/local/tmp/deskwizer.log").match(/token=(\w+)/)[1];
const display = sh("dumpsys display").match(/"Deskwizer", displayId (\d+)/)[1];
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  defaultViewport: { width: 1920, height: 1080 }, args: ["--mute-audio"],
});
try {
  const page = await browser.newPage();
  await page.goto(`http://${host}/#token=${token}`);
  await page.waitForFunction(() => document.querySelector("#status").textContent === "", { timeout: 15000 });
  const cdp = await page.createCDPSession();

  /** Presses a key of any keyboard: what it says, and where it is. */
  async function key(name, code, on = []) {
    const modifiers = (on.includes("Alt") ? 1 : 0) | (on.includes("Control") ? 2 : 0) | (on.includes("Meta") ? 4 : 0) | (on.includes("Shift") ? 8 : 0);
    const press = { key: name, code, modifiers, windowsVirtualKeyCode: 65 };
    await cdp.send("Input.dispatchKeyEvent", { type: "rawKeyDown", ...press });
    await cdp.send("Input.dispatchKeyEvent", { type: "keyUp", ...press });
  }
  const each = async (text, code) => { for (const c of text) await key(c, code(c)); };

  for (const web of [false, true]) {
    closeApp();
    sh(`am start --display ${display} --windowingMode 5 -n ${activity}${web ? " --ez web true" : ""}`);
    await wait(web ? 4000 : 2500);
    const [x1, y1, x2, y2] = sh("am stack list").match(/TypingActivity bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]/).slice(1).map(Number);
    await page.mouse.click((x1 + x2) / 2, web ? y1 + 60 : (y1 + y2) / 2);
    await wait(800);

    let expected = "";
    async function check(name, added, type) {
      await type();
      if (typeof added === "function") expected = added(expected);
      else expected += added;
      let seen;
      for (let i = 0; i < 15 && seen !== expected; i++) { await wait(200); seen = read("TYPED"); }
      const ok = seen === expected;
      if (!ok) { failures++; expected = seen ?? ""; }
      console.log(ok ? "PASS" : "FAIL", web ? "web page:" : "Android:", name, ok ? "" : JSON.stringify(seen));
    }

    await check("US keyboard", "Hello, 2@ ", () => page.keyboard.type("Hello, 2@ ", { delay: 15 }));
    await check("French keyboard", "azqw ", async () => { await key("a", "KeyQ"); await key("z", "KeyW"); await key("q", "KeyA"); await key("w", "KeyZ"); await key(" ", "Space"); });
    await check("German letters", "üöß ", async () => { await key("ü", "BracketLeft"); await key("ö", "Semicolon"); await key("ß", "Minus"); await key(" ", "Space"); });
    await check("Hindi keyboard", "नमस्ते ", () => each("नमस्ते ", (c) => (c === " " ? "Space" : "KeyX")));
    await check("Hindi by input method", "हिन्दी ", async () => {
      for (const step of ["h", "hi", "हि", "हिन्दी"]) await cdp.send("Input.imeSetComposition", { text: step, selectionStart: step.length, selectionEnd: step.length });
      await cdp.send("Input.insertText", { text: "हिन्दी " });
    });
    await check("fast words in a row", "एक दो तीन चार ", async () => { for (const w of ["एक ", "दो ", "तीन ", "चार "]) await cdp.send("Input.insertText", { text: w }); });
    await check("Russian, Arabic, Chinese, emoji", "да نعم 好 😀 ", async () => { for (const w of ["да ", "نعم ", "好 ", "😀 "]) await cdp.send("Input.insertText", { text: w }); });
    await check("Backspace", (t) => [...t].slice(0, -2).join(""), async () => { await page.keyboard.press("Backspace"); await page.keyboard.press("Backspace"); });
    await check("Ctrl+A on a French keyboard, then typing", () => "x", async () => { await wait(300); await key("a", "KeyQ", ["Control"]); await wait(200); await page.keyboard.type("x"); });
    await check("a letter held down repeats and stops", (t) => `${t}bbb`, async () => {
      for (let i = 0; i < 3; i++) await cdp.send("Input.dispatchKeyEvent", { type: "rawKeyDown", key: "b", code: "KeyB", autoRepeat: i > 0 });
      await cdp.send("Input.dispatchKeyEvent", { type: "keyUp", key: "b", code: "KeyB" });
    });
    await wait(1200);
    const clip = read("CLIP");
    if (clip !== "kept") failures++;
    console.log(clip === "kept" ? "PASS" : "FAIL", web ? "web page:" : "Android:", "the clipboard is as before", clip === "kept" ? "" : JSON.stringify(clip));
  }
} finally {
  await browser.close();
  closeApp();
}
console.log(failures ? `${failures} failed` : "All passed");
process.exit(failures ? 1 : 0);
