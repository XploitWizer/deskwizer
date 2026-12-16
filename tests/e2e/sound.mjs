// Plays a different tone in each ear on the phone and checks what the browser would play.
//
//   scripts/run.sh <serial>                        (in another terminal)
//   npm run test:sound -- <link printed by run.sh> <serial>
import puppeteer from "puppeteer-core";
import { execFileSync, spawn } from "node:child_process";
import { mkdtempSync, readdirSync } from "node:fs";
import { tmpdir } from "node:os";

const [url, serial] = process.argv.slice(2);
if (!url || !serial) throw new Error("usage: npm run test:sound -- <link> <serial>");
const sdk = process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`;
const adb = (...args) => execFileSync(`${sdk}/platform-tools/adb`, ["-s", serial, ...args]).toString();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const newest = (dir) => `${dir}/${readdirSync(dir).sort((a, b) => a.localeCompare(b, "en", { numeric: true })).at(-1)}`;

const out = mkdtempSync(`${tmpdir()}/deskwizer-tone-`);
const javac = process.env.JAVA_HOME ? `${process.env.JAVA_HOME}/bin/javac` : "javac";
execFileSync(javac, ["-nowarn", "-source", "11", "-target", "11", "-cp", `${newest(`${sdk}/platforms`)}/android.jar`, "-d", out, "Tone.java"], { stdio: "ignore" });
execFileSync(`${newest(`${sdk}/build-tools`)}/d8`, ["--output", `${out}/tone.jar`, `${out}/Tone.class`], { stdio: "ignore" });
adb("push", `${out}/tone.jar`, "/data/local/tmp/tone.jar");

let failures = 0;
function check(name, ok, detail = "") {
  if (!ok) failures++;
  console.log(ok ? "PASS" : "FAIL", name, detail);
}

const browser = await puppeteer.launch({
  executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  defaultViewport: { width: 1920, height: 1080 },
  args: ["--mute-audio"],
});
try {
  const page = await browser.newPage();
  // Listen in on what the page schedules for the speakers: the last 0.2 s of each channel.
  await page.evaluateOnNewDocument(() => {
    window.heard = { packets: 0, channels: [[], []] };
    const start = AudioBufferSourceNode.prototype.start;
    AudioBufferSourceNode.prototype.start = function (at) {
      window.heard.packets++;
      window.heard.channels = window.heard.channels.map((old, c) => [...old, ...this.buffer.getChannelData(c)].slice(-9600));
      return start.call(this, at);
    };
  });
  await page.goto(url);
  await page.waitForFunction(() => document.querySelector("#status").textContent === "", { timeout: 15000 });
  await page.mouse.click(1500, 950); // browsers allow sound only after a click
  await wait(1500);
  const packets = () => page.evaluate(() => window.heard.packets);
  const before = await packets();
  await wait(2000);
  check("silence sends nothing", (await packets()) === before);

  const player = spawn(`${sdk}/platform-tools/adb`, ["-s", serial, "shell", "CLASSPATH=/data/local/tmp/tone.jar app_process / Tone 5"]);
  await wait(3500);
  const strongest = await page.evaluate(() => window.heard.channels.map((x) => {
    let best = { hz: 0, level: 0 };
    for (let hz = 100; hz <= 2000; hz += 20) {
      let re = 0, im = 0;
      x.forEach((v, i) => { const p = (2 * Math.PI * hz * i) / 48000; re += v * Math.cos(p); im += v * Math.sin(p); });
      const level = (2 * Math.hypot(re, im)) / x.length;
      if (level > best.level) best = { hz, level };
    }
    return best;
  }));
  check("left and right are right", strongest[0].hz === 440 && strongest[1].hz === 880, JSON.stringify(strongest));
  check("full volume", strongest.every(({ level }) => Math.abs(level - 0.1) < 0.02));
  await new Promise((r) => player.on("exit", r));
} finally {
  await browser.close();
  adb("shell", "rm", "-f", "/data/local/tmp/tone.jar");
}
await wait(1500);
check("phone plays sound itself again", !/Devices: remote_submix/.test(adb("shell", "dumpsys audio | grep -A7 '^- STREAM_MUSIC'")));
console.log(failures ? `${failures} failed` : "All passed");
process.exit(failures ? 1 : 0);
