// Phase 0 acceptance test. Uses only a browser's mouse and keyboard, then checks Android's own window list.
//
//   scripts/run.sh <serial>                      (in another terminal)
//   npm test -- <link printed by run.sh> <serial> [screenshot folder]
import puppeteer from "puppeteer-core";
import { execFileSync } from "node:child_process";
import { mkdirSync } from "node:fs";

const [url, serial, shots] = process.argv.slice(2);
if (!url || !serial) throw new Error("usage: npm test -- <link> <serial> [screenshot folder]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const adb = (...args) => execFileSync(adbPath, ["-s", serial, "shell", ...args]).toString();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
if (shots) mkdirSync(shots, { recursive: true });

const browser = await puppeteer.launch({
  executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  defaultViewport: { width: 1920, height: 1080 },
});
const page = await browser.newPage();
let failures = 0;

/** Window bounds by app name, leaving out the phone's own screen. */
function windows() {
  const found = {};
  for (const task of adb("am", "stack", "list").split(/\n(?=RootTask)/)) {
    if (task.includes("displayId=0 ")) continue;
    const m = task.match(/taskId=\d+: ([\w.]+)\/\S+ bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]/);
    if (m) found[m[1].split(".").pop()] = m.slice(2).map(Number);
  }
  return found;
}
async function check(name, test) {
  let seen;
  for (let i = 0; i < 25; i++) {
    seen = windows();
    if (test(seen)) break;
    await wait(200);
  }
  const ok = test(seen);
  if (!ok) failures++;
  console.log(ok ? "PASS" : "FAIL", name, ok ? "" : JSON.stringify(seen));
  if (shots) await page.screenshot({ path: `${shots}/${name.replaceAll(" ", "-")}.png` });
}
/** Whether Android still draws an app; minimized ones are stopped. */
const visible = (app) => new RegExp(`\\.${app}/.*visible=true`).test(adb("am", "stack", "list"));
const same = (a, ...b) => !!a && a.join() === b.join();
async function click(x, y) {
  await page.mouse.move(x, y);
  await wait(50);
  await page.mouse.down();
  await wait(60);
  await page.mouse.up();
  await wait(400);
}
async function drag(x, y, toX, toY) {
  await page.mouse.move(x, y);
  await page.mouse.down();
  await page.mouse.move(toX, toY, { steps: 25 });
  await page.mouse.up();
}
async function open(app) {
  await click(25, 16); // the menu at the top left
  await click(60, 60); // Apps
  await wait(1000);
  await page.keyboard.type(app, { delay: 50 });
  await wait(400);
  await page.keyboard.press("Enter");
}

await page.goto(url);
await page.waitForFunction(() => document.querySelector("#status").textContent === "", { timeout: 15000 });
await wait(1000);

await open("settings");
await check("open first app", (w) => w.settings);
await wait(2500);
await open("clock");
await check("open second app", (w) => w.settings && w.deskclock);
await wait(2500);

const a = windows().deskclock;
await drag(a[0] + 200, a[1] - 18, a[0] + 600, a[1] + 82);
await check("move", (w) => same(w.deskclock, a[0] + 400, a[1] + 100, a[2] + 400, a[3] + 100));
const b = windows().deskclock;
await wait(600);
await drag(b[2] + 2, b[3] + 2, b[2] - 198, b[3] - 98);
await check("resize", (w) => same(w.deskclock, b[0], b[1], b[2] - 200, b[3] - 100));

const s = windows().settings;
await click(s[0] + 300, s[1] + 400); // opens a page inside Settings, which Android tries to move
await wait(1500);
await check("window stays put when its app opens a page", (w) => same(w.settings, ...s));
// From the right end of a title bar: close 22, maximize 54, minimize 86.
await click(s[2] - 54, s[1] - 18);
await check("maximize", (w) => same(w.settings, 0, 68, 1920, 1080));
await wait(800);
await click(1920 - 54, 50);
await check("restore", (w) => same(w.settings, ...s));
await wait(800);
await drag(s[0] + 200, s[1] - 18, 0, 500);
await check("snap to the left half", (w) => same(w.settings, 0, 68, 960, 1080));
await wait(800);
await drag(300, 50, 900, 300);
await check("pull loose", (w) => w.settings && w.settings[0] < 1200 && w.settings[2] - w.settings[0] === s[2] - s[0] && w.settings[3] - w.settings[1] === s[3] - s[1]);
await wait(1500); // Android reports new positions before it has finished moving a window

const m = windows().settings;
await click(m[2] - 86, m[1] - 18);
await check("minimize", () => visible("settings") === false);
await open("settings");
await check("bring back", (w) => visible("settings") && same(w.settings, ...m));
await wait(1200);
await click(m[2] - 22, m[1] - 18);
await check("close first app", (w) => !w.settings && w.deskclock);
await wait(500);
const c = windows().deskclock;
await click(c[2] - 22, c[1] - 18);
await check("close second app", (w) => !w.deskclock);

await browser.close();
console.log(failures ? `${failures} failed` : "All passed");
process.exit(failures ? 1 : 0);
