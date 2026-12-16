// Kills the desktop without warning, again and again, and checks that Android itself is not harmed.
// A mistake in how the desktop is mirrored can freeze or crash the whole phone, about once in ten
// times, so a single try proves nothing.
//
//   npm run test:survive -- <serial> [times]
//
// Only for emulators: if it fails, the device restarts.
import { execFileSync } from "node:child_process";

const [serial, times = "60"] = process.argv.slice(2);
if (!serial?.startsWith("emulator-")) throw new Error("usage: npm run test:survive -- <emulator serial> [times]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const sh = (command) => {
  try {
    return execFileSync(adbPath, ["-s", serial, "shell", command], { stdio: ["ignore", "pipe", "ignore"] }).toString();
  } catch (e) {
    return e.stdout?.toString() ?? "";
  }
};
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const app = "com.xploitwizer.deskwizer";
const log = "/data/local/tmp/deskwizer.log";
const android = () => sh("pidof surfaceflinger; pidof system_server").trim().replace(/\s+/g, " ");
const simulatedTv = (on) => sh(`settings put global overlay_display_devices ${on ? "1920x1080/240" : "null"}`);

const apk = sh(`pm path ${app}`).match(/package:(\S+)/)[1];
let before = android();
let ran = 0;
let mirrored = 0;
let restarts = 0;
for (let i = 0; i < Number(times); i++) {
  sh(`rm -f ${log}; umask 077; nohup setsid sh -c 'CLASSPATH=${apk} exec app_process / ${app}.helper.Main 8787 --detached' >${log} 2>&1 </dev/null &`);
  for (let t = 0; t < 30 && !sh(`grep READY ${log}`); t++) await wait(200);
  if (sh(`grep READY ${log}`)) ran++;
  await wait(2000);
  // The app's live monitor alone, with a TV, and with something moving on the desktop.
  simulatedTv(i % 2 === 1);
  if (i % 3 === 2) {
    const display = sh("dumpsys display").match(/"Deskwizer", displayId (\d+)/)?.[1];
    sh(`am start --display ${display} --windowingMode 5 -n ${app}/.test.FlashAndBeepActivity --ez drawn true`);
  }
  await wait(1500);
  if (sh("dumpsys display").includes('DisplayInfo{"Deskwizer mirror')) mirrored++;
  sh(`pkill -9 -f '^app_process / ${app}'`);
  await wait(1300);
  const now = android();
  if (now !== before) {
    restarts++;
    console.log(`Android restarted after ${i + 1} times`);
    await wait(15_000);
    before = android();
  }
}
simulatedTv(false);
const ok = restarts === 0 && ran >= times * 0.9 && mirrored >= times * 0.8;
console.log(`${times} times: the desktop ran ${ran}, was mirrored ${mirrored}, Android restarted ${restarts}`);
console.log(ok ? "All passed" : "Failed");
process.exit(ok ? 0 : 1);
