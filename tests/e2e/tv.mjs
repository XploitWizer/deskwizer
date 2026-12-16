// TVs: one that Android drives itself (simulated), controlled with the phone's touchpad and keyboard,
// and the page as the TV app shows it, controlled with a remote control.
//
//   scripts/run.sh --unplug <serial>
//   adb -s <serial> forward tcp:8788 tcp:8787
//   npm run test:tv -- <serial> [host:port]
//
// Use an emulator: this plugs in a second display through a developer setting.
import puppeteer from "puppeteer-core";
import { execFileSync } from "node:child_process";

const [serial, host = "localhost:8788"] = process.argv.slice(2);
if (!serial) throw new Error("usage: npm run test:tv -- <serial> [host:port]");
const adbPath = `${process.env.ANDROID_HOME ?? `${process.env.HOME}/Library/Android/sdk`}/platform-tools/adb`;
const sh = (command) => execFileSync(adbPath, ["-s", serial, "shell", command]).toString();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
let failures = 0;
async function check(name, test) {
  let ok = false;
  for (let i = 0; i < 20 && !(ok = !!(await test())); i++) await wait(300);
  if (!ok) failures++;
  console.log(ok ? "PASS" : "FAIL", name);
}
/** Elements on the phone's own screen, by label. */
function onPhone(label) {
  // Android describes the display used last. The margin has nothing to tap.
  sh("input -d 0 tap 8 1400; uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1");
  const m = sh("cat /data/local/tmp/ui.xml").match(new RegExp(`text="${label}"[^>]*bounds="\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]"`));
  return m && [(+m[1] + +m[3]) >> 1, (+m[2] + +m[4]) >> 1];
}
const tap = ([x, y]) => sh(`input -d 0 tap ${x} ${y}`);
const tvWindow = () => /Window\{\S+ u0 Deskwizer TV\}/.test(sh("dumpsys window windows"));
const open = (app) => new RegExp(`${app}/.*visible=true`).test(sh("am stack list").split(/\n(?=RootTask)/).filter((t) => !t.includes("displayId=0 ")).join("\n"));
const closeAll = () => {
  for (const m of sh("am stack list").matchAll(/taskId=(\d+): (com\.google\.android\.deskclock|com\.android\.settings)/g)) sh(`am stack remove ${m[1]}`);
};

closeAll();
sh("settings put global overlay_display_devices null");
await wait(1500);
try {
  // --- A TV on a cable or over Miracast ---
  sh("settings put global overlay_display_devices 1920x1080/240");
  await check("the desktop appears on the TV", tvWindow);
  await check("the phone becomes the touchpad", () => onPhone("Left button"));
  const back = onPhone("Back");
  for (let i = 0; i < 3; i++) { tap(back); await wait(400); }
  await check("Back on an empty desktop does nothing", () => /WallpaperActivity.*visible=true/.test(sh("am stack list")));
  const apps = onPhone("Apps");
  tap(apps);
  await wait(1500);
  sh("input -d 0 text clock"); // as a keyboard connected to the phone
  await wait(800);
  sh("input -d 0 keyevent ENTER");
  await check("keyboard on the phone types on the desktop", () => open("deskclock"));
  sh("settings put global overlay_display_devices null");
  await check("unplugging the TV cleans up", () => !tvWindow());
  await check("the phone stops being a touchpad", () => !onPhone("Left button"));

  // --- The phone's own screen, for TVs that repeat it ---
  const pointerVisible = () => /Deskwizer Cursor\}:[\s\S]*?isVisible=(\w+)/.exec(sh("dumpsys window windows"))?.[1] === "true";
  await wait(4500); // the pointer hides when it is not used
  await check("the pointer hides", () => !pointerVisible());
  tap(onPhone("TV"));
  await wait(800);
  tap(onPhone("My TV copies the phone"));
  await check("the desktop opens on the phone", () => /TvActivity.*visible=true/.test(sh("am stack list")));
  await wait(1500);
  sh("input -d 0 swipe 1200 500 1000 420 400");
  await check("a finger there moves the pointer", pointerVisible);
  sh("input -d 0 keyevent BACK");
  await check("Back leaves", () => !/TvActivity.*visible=true/.test(sh("am stack list")));

  // --- The TV app's page with a remote control ---
  const token = sh("cat /data/local/tmp/deskwizer.log").match(/token=(\w+)/)[1];
  const browser = await puppeteer.launch({
    executablePath: process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    defaultViewport: { width: 1920, height: 1080 }, args: ["--mute-audio"],
  });
  try {
    const page = await browser.newPage();
    await page.goto(`http://${host}/#tv&token=${token}`);
    await page.waitForFunction(() => document.querySelector("#status").textContent === "", { timeout: 15000 });
    await wait(800);
    const press = (key, down) => page.evaluate((k, d) => window.deskwizerRemote(k, d), key, down);
    const pointer = () => page.evaluate(() => {
      const m = document.querySelector("#pointer").style.transform.match(/([\d.]+)px, ([\d.]+)px/);
      return m ? [+m[1], +m[2]] : [960, 540];
    });
    /** Holds an arrow until the pointer is there, as a person would. */
    async function steer(x, y) {
      for (const [axis, goal, less, more] of [[0, x, "left", "right"], [1, y, "up", "down"]]) {
        for (let i = 0; i < 60; i++) {
          const off = goal - (await pointer())[axis];
          if (Math.abs(off) < 8) break;
          await press(off < 0 ? less : more, true);
          await wait(Math.min(400, Math.abs(off) * 1.5));
          await press(off < 0 ? less : more, false);
        }
      }
      return pointer();
    }
    const ok = async () => { await press("ok", true); await wait(80); await press("ok", false); };
    await ok(); // on the empty desktop, which closes any menu
    await wait(400);
    const at = await steer(25, 16);
    await check("arrows move the pointer", () => Math.hypot(at[0] - 25, at[1] - 16) < 12);
    await ok(); // the menu at the top left
    await wait(700);
    await steer(60, 114); // Phone settings
    await ok();
    await check("OK clicks", () => open("settings"));
  } finally {
    await browser.close();
  }
} finally {
  sh("settings put global overlay_display_devices null");
  closeAll();
}
console.log(failures ? `${failures} failed` : "All passed");
process.exit(failures ? 1 : 0);
