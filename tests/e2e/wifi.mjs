// Connects over WebRTC in both ways a person can: scanning the QR code, and typing the address.
// Reads the phone's real screen and taps its real buttons.
//
//   scripts/run.sh --unplug <serial>
//   npm run test:wifi -- <serial> [screenshot folder]
//
// On an emulator the phone's network is not reachable, so its ports are forwarded and the address
// in the WebRTC answer is replaced. On a real phone nothing is changed.
import jsQR from "jsqr";
import { PNG } from "pngjs";
import puppeteer from "puppeteer-core";
import { execFileSync } from "node:child_process";
import { mkdirSync } from "node:fs";

const [serial, shots] = process.argv.slice(2);
if (!serial) throw new Error("usage: npm run test:wifi -- <serial> [screenshot folder]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const adb = (...args) => execFileSync(adbPath, ["-s", serial, ...args], { maxBuffer: 1 << 26 });
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
if (shots) mkdirSync(shots, { recursive: true });
const emulator = serial.startsWith("emulator-");

let failures = 0;
function check(name, ok, detail = "") {
  if (!ok) failures++;
  console.log(ok ? "PASS" : "FAIL", name, detail);
}
async function until(test, ms = 10_000) {
  for (const end = Date.now() + ms; Date.now() < end; await wait(150)) {
    const value = await test();
    if (value) return value;
  }
  return undefined;
}

/** Everything readable on the phone's own screen. */
function phoneScreen() {
  // Android describes the display used last, which may be the desktop. The margin has nothing to tap.
  adb("shell", "input -d 0 tap 8 500");
  adb("shell", "uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1");
  return adb("shell", "cat /data/local/tmp/ui.xml").toString();
}
function tapOnPhone(label) {
  const m = phoneScreen().match(new RegExp(`text="${label}"[^>]*bounds="\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]"`));
  if (!m) throw new Error(`"${label}" is not on the phone's screen`);
  const [x1, y1, x2, y2] = m.slice(1).map(Number);
  adb("shell", "input", "tap", String((x1 + x2) >> 1), String((y1 + y2) >> 1));
}

tapOnPhone("Tablet"); // shows the QR code
await new Promise((r) => setTimeout(r, 1200));
const picture = PNG.sync.read(adb("exec-out", "screencap", "-p"));
const link = jsQR(new Uint8ClampedArray(picture.data), picture.width, picture.height)?.data;
check("QR code can be read", !!link?.match(/^http:\/\/[\d.]+:\d+\/#token=[0-9a-f]{32}$/));
const { hostname: phoneAddress, port } = new URL(link);
let base = new URL(link).origin;
const args = [];
const forwarded = new Set();
function forward(rule) {
  if (!forwarded.has(rule)) adb("emu", "redir", "add", `${rule}:${rule.split(":")[1]}`);
  forwarded.add(rule);
}
if (emulator) {
  forward(`tcp:${port}`);
  // A made-up name keeps the page on plain HTTP rules; browsers trust "localhost" more.
  base = `http://phone.test:${port}`;
  args.push("--host-resolver-rules=MAP phone.test 127.0.0.1", "--allow-loopback-in-peer-connection");
}
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  defaultViewport: { width: 1920, height: 1080 },
  args,
});

/** A fresh browser profile, like another device. */
async function device() {
  const page = await (await browser.createBrowserContext()).newPage();
  page.on("pageerror", (e) => console.log("page error:", e.message));
  if (emulator) {
    await page.exposeFunction("forwardUdp", (p) => forward(`udp:${p}`));
    await page.evaluateOnNewDocument(() => {
      const set = RTCPeerConnection.prototype.setRemoteDescription;
      RTCPeerConnection.prototype.setRemoteDescription = async function (d) {
        // The first screen gets the well-known port, others a random one.
        for (const [, p] of d.sdp.matchAll(/10\.0\.2\.\d+ (\d+) typ host/g)) await window.forwardUdp(p);
        return set.call(this, { type: d.type, sdp: d.sdp.replace(/10\.0\.2\.\d+/g, "127.0.0.1") });
      };
    });
  }
  return page;
}
const text = (page) => page.$eval("#status", (e) => e.textContent);
const connected = (page) => until(() => page.evaluate(() =>
  document.querySelector("#status").textContent === "" && document.querySelector("video")?.videoWidth > 0));

try {
  // --- QR code ---
  const tablet = await device();
  await tablet.goto(`${base}/${new URL(link).hash}`);
  check("QR code connects without a question", await connected(tablet), await text(tablet));
  check("page runs without HTTPS", !(await tablet.evaluate(() => isSecureContext)) || !emulator);
  check("secret leaves the address bar", !tablet.url().includes("token"));
  check("phone shows the connection", await until(() => phoneScreen().includes("1 screen connected")));

  await tablet.mouse.click(25, 16); // the menu at the top left
  await new Promise((r) => setTimeout(r, 500));
  await tablet.mouse.click(60, 60); // Apps
  await wait(1200);
  await tablet.keyboard.type("settings", { delay: 50 });
  await wait(400);
  await tablet.keyboard.press("Enter");
  const opened = () => adb("shell", "am", "stack", "list").toString().split(/\n(?=RootTask)/)
    .some((t) => !t.includes("displayId=0 ") && t.includes("com.android.settings"));
  check("mouse and keyboard work", await until(opened));
  await wait(1500);
  if (shots) await tablet.screenshot({ path: `${shots}/wifi-qr.png` });

  await tablet.reload();
  check("reload reconnects by itself", await connected(tablet), await text(tablet));

  // --- typed address ---
  const laptop = await device();
  await laptop.goto(base);
  const code = await until(() => laptop.evaluate(() => document.querySelector("#status strong")?.textContent));
  check("typed address shows a number", /^\d{3} \d{3}$/.test(code ?? ""), code);
  check("phone shows the same number", await until(() => phoneScreen().includes(`text="${code}"`)));
  if (shots) await laptop.screenshot({ path: `${shots}/wifi-code-laptop.png` });
  if (shots) execFileSync("sh", ["-c", `"${adbPath}" -s ${serial} exec-out screencap -p > "${shots}/wifi-code-phone.png"`]);
  check("nothing is shown before Allow", await laptop.evaluate(() => !document.querySelector("video")));
  tapOnPhone("Allow");
  check("Allow connects it", await connected(laptop), await text(laptop));
  check("two screens at once", await until(() => phoneScreen().includes("2 screens connected")));
  await laptop.reload();
  check("an allowed browser is remembered", await connected(laptop), await text(laptop));

  // --- refusal ---
  const stranger = await device();
  await stranger.goto(base);
  await until(() => phoneScreen().includes("Do not allow"));
  tapOnPhone("Do not allow");
  check("refusal is final", await until(async () => (await text(stranger)).includes("did not allow")));
  await stranger.goto(`${base}/#token=${"0".repeat(32)}`);
  await stranger.reload();
  check("wrong secret is refused", await until(async () => (await text(stranger)).includes("no longer valid")));
} finally {
  await browser.close();
  for (const rule of forwarded) adb("emu", "redir", "del", rule);
}
check("phone notices when screens leave", await until(() => phoneScreen().includes("No screen connected")));
tapOnPhone("Stop desktop");
check("Stop ends everything", await until(() => !adb("shell", "ps -A -o ARGS").toString().includes("deskwizer")));
check("phone settings are restored",
  adb("shell", "settings", "get", "global", "enable_freeform_support").toString().trim() !== "1");
console.log(failures ? `${failures} failed` : "All passed");
process.exit(failures ? 1 : 0);
