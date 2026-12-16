// Measures how far sound trails the picture, with a video on the phone that flashes and beeps at
// the same moment. Needs a debug build.
//
//   scripts/run.sh --unplug <serial>
//   npm run test:sync -- <serial> [address of the phone, or a forwarded 127.0.0.1:port] [drawn]
//
// With `drawn` the flash follows Android's sound clock and no video player is involved.
import puppeteer from "puppeteer-core";
import { execFileSync } from "node:child_process";

const options = process.argv.slice(2);
const drawn = options.includes("drawn");
const [serial, given] = options.filter((o) => o !== "drawn");
if (!serial) throw new Error("usage: npm run test:sync -- <serial> [host:port]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const sh = (command) => execFileSync(adbPath, ["-s", serial, "shell", command]).toString();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
/** People start to notice sound that is this late. */
const LIMIT_MS = 120;

const host = given ?? `${sh("ip -4 -o addr show wlan0").match(/inet ([\d.]+)/)[1]}:8787`;
const token = sh("cat /data/local/tmp/deskwizer.log").match(/token=(\w+)/)[1];
const browser = await puppeteer.launch({
  executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  defaultViewport: { width: 1920, height: 1080 },
  args: [
    "--mute-audio", "--autoplay-policy=no-user-gesture-required", "--allow-loopback-in-peer-connection",
    `--unsafely-treat-insecure-origin-as-secure=http://${host}`, // the measuring code below needs it, the page does not
  ],
});
let median = NaN;
try {
  const page = await browser.newPage();
  await page.evaluateOnNewDocument((local) => {
    RTCDataChannel.prototype.send = () => {}; // never disturb whoever is using the desktop
    const set = RTCPeerConnection.prototype.setRemoteDescription;
    RTCPeerConnection.prototype.setRemoteDescription = function (d) {
      window.peer = this;
      return set.call(this, { type: d.type, sdp: local ? d.sdp.replace(/10\.0\.2\.\d+/g, "127.0.0.1") : d.sdp });
    };
  }, host.startsWith("127."));
  await page.goto(`http://${host}/#token=${token}`);
  await page.waitForFunction(() => document.querySelector("#status").textContent === "", { timeout: 15000 });

  const display = sh("dumpsys display").match(/"Deskwizer", displayId (\d+)/)[1];
  const activity = "com.xploitwizer.deskwizer/.test.FlashAndBeepActivity";
  sh(`am start --display ${display} --windowingMode 5 -n ${activity}${drawn ? " --ez drawn true" : ""}`);
  await wait(4000);
  const task = sh("am stack list").split(/\n(?=RootTask)/).find((t) => t.includes("FlashAndBeep"));
  const [x1, y1, x2] = task.match(/bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]/).slice(1).map(Number);

  const { flashes, beeps, buffer } = await page.evaluate(async (x, y) => {
    const video = document.querySelector("video");
    const dot = Object.assign(document.createElement("canvas"), { width: 1, height: 1 }).getContext("2d", { willReadFrequently: true });
    const flashes = [], beeps = [];
    let white = true, running = true;
    const look = (_, frame) => {
      dot.drawImage(video, x, y, 1, 1, 0, 0, 1, 1);
      const now = dot.getImageData(0, 0, 1, 1).data[0] > 128;
      if (now && !white) flashes.push(frame.expectedDisplayTime);
      white = now;
      if (running) video.requestVideoFrameCallback(look);
    };
    video.requestVideoFrameCallback(look);

    const context = new AudioContext({ sampleRate: 48000 });
    await context.audioWorklet.addModule(URL.createObjectURL(new Blob([`
      registerProcessor("onset", class extends AudioWorkletProcessor {
        quiet = 0;
        process([[samples]]) {
          samples?.forEach((v, i) => {
            if (Math.abs(v) < 0.05) return void this.quiet++;
            if (this.quiet > 24000) this.port.postMessage(currentTime + i / 48000);
            this.quiet = 0;
          });
          return true;
        }
      });`], { type: "text/javascript" })));
    const track = window.peer.getReceivers().find((r) => r.track.kind === "audio").track;
    const onset = new AudioWorkletNode(context, "onset");
    onset.port.onmessage = ({ data }) => beeps.push(performance.now() + (data - context.currentTime) * 1000);
    context.createMediaStreamSource(new MediaStream([track])).connect(onset);

    const buffered = async () => {
      for (const r of (await window.peer.getStats()).values()) {
        if (r.type === "inbound-rtp" && r.kind === "audio") return [r.jitterBufferDelay, r.jitterBufferEmittedCount];
      }
    };
    const [delay, count] = await buffered();
    await new Promise((r) => setTimeout(r, 30000));
    running = false;
    const [laterDelay, laterCount] = await buffered();
    return { flashes, beeps, buffer: Math.round(((laterDelay - delay) / (laterCount - count)) * 1000) };
  }, (x1 + x2) >> 1, y1 + 60); // the video is at the top of the window

  // Beeps come at uneven intervals. Try every shift and keep the one where most beeps meet a flash.
  const nearest = (t, shift) => flashes.reduce((a, f) => (Math.abs(t - shift - f) < Math.abs(a) ? t - shift - f : a), Infinity);
  let best = { score: -1, shift: 0 };
  for (let shift = -3000; shift <= 3000; shift += 10) {
    const score = beeps.reduce((sum, b) => sum + Math.max(0, 1 - Math.abs(nearest(b, shift)) / 100), 0);
    if (score > best.score) best = { score, shift };
  }
  const offsets = beeps.map((b) => Math.round(nearest(b, best.shift) + best.shift)).filter((ms) => Math.abs(ms - best.shift) < 400);
  console.log(`Sound behind picture, in ms: ${offsets.join(" ")} (the browser holds ${buffer} ms of sound)`);
  median = offsets.sort((a, b) => a - b)[offsets.length >> 1];
  const id = task.match(/taskId=(\d+)/)[1];
  sh(`am stack remove ${id} 2>/dev/null; true`);
} finally {
  await browser.close();
}
const ok = Math.abs(median) < LIMIT_MS;
console.log(ok ? "PASS" : "FAIL", `median ${median} ms`);
process.exit(ok ? 0 : 1);
