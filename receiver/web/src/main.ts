import { connectCable } from "./cable";
import { captureInput } from "./input";
import { captureKeyboard } from "./keyboard";
import { secret, type Link, type LinkEvents } from "./link";
import { remoteControl } from "./remote";
import { touchKeys } from "./touchkeys";
import { connectWifi } from "./wifi";
import { language, words } from "./words";

const RETRY_MS = 1000;
/** After this many failures in a row the user decides when to go on. */
const MAX_RETRIES = 15;

const screen = document.querySelector<HTMLElement>("#screen")!;
const status = document.querySelector<HTMLElement>("#status")!;
const stats = document.querySelector<HTMLElement>("#stats")!;
const soundHint = document.querySelector<HTMLElement>("#sound")!;
const field = document.querySelector<HTMLTextAreaElement>("#typing")!;
const connect = document.documentElement.dataset.link === "wifi" ? connectWifi : connectCable;

/** Without a mouse there is usually no keyboard either. */
const touchOnly = !matchMedia("(any-pointer: fine)").matches;

let link: Link | undefined;
let size = { width: 1, height: 1 };
let retries = 0;
let soundOn = false;

/** element.replaceChildren, which TVs from before 2022 do not know. */
function replace(parent: HTMLElement, ...content: (string | Node)[]): void {
  parent.textContent = "";
  parent.append(...content);
}

function say(...content: (string | Node)[]): void {
  replace(status, ...content);
}

function offerRetry(message: string): void {
  const button = document.createElement("button");
  button.textContent = words.again;
  button.onclick = start;
  say(message, document.createElement("br"), button);
}

const events: LinkEvents = {
  ready(next, width, height) {
    link = next;
    size = { width, height };
    replace(screen, next.view);
  },
  picture() {
    retries = 0;
    say();
    if (!touchOnly) field.focus({ preventScroll: true });
    void unlockSound();
  },
  closed(message, retry) {
    link = undefined;
    soundOn = false;
    soundHint.hidden = true;
    if (retry && retries++ < MAX_RETRIES) {
      say(message);
      setTimeout(connect, RETRY_MS, events);
    } else {
      offerRetry(retry ? words.unreachable : message);
    }
  },
  compare(code) {
    const number = document.createElement("strong");
    number.textContent = code;
    say(words.compare, number, words.allow);
  },
};

function start(): void {
  retries = 0;
  say(words.connecting);
  void connect(events);
}

/** Tries to turn sound on, and keeps the hint on screen for as long as the browser refuses. */
async function unlockSound(): Promise<void> {
  const current = link;
  if (!current) return;
  const on = await current.allowSound();
  if (current === link) soundHint.hidden = soundOn = on;
}

// Browsers disagree on what counts as permission: a mouse press does, but for a finger only lifting it.
for (const type of ["pointerdown", "pointerup", "touchend", "click", "keydown"]) {
  window.addEventListener(type, () => {
    if (!soundOn) void unlockSound();
  }, true);
}

const send = (message: Uint8Array<ArrayBuffer>) => link?.send(message);
captureInput(screen, field, () => size, send);
const keyboard = captureKeyboard(field, send);

// The Deskwizer TV app opens this page with #tv and calls this for the buttons of the remote control.
if (new URLSearchParams(location.hash.slice(1)).has("tv")) {
  document.documentElement.classList.add("tv");
  const remote = remoteControl(screen, () => size, send);
  Object.assign(window, { deskwizerRemote: remote });
} else if (matchMedia("(any-pointer: coarse)").matches) {
  touchKeys(field, keyboard);
}

if (new URLSearchParams(location.hash.slice(1)).has("stats")) {
  let last = { frames: 0, bytes: 0 };
  setInterval(async () => {
    const now = (await link?.stats()) ?? { frames: 0, bytes: 0 };
    const frames = Math.max(0, now.frames - last.frames);
    const kbits = Math.max(0, Math.round(((now.bytes - last.bytes) * 8) / 1000));
    stats.textContent = `${frames} fps  ${kbits} kbit/s`;
    last = now;
  }, 1000);
}

document.documentElement.lang = language;
soundHint.textContent = words.sound;
screen.setAttribute("aria-label", words.desktop);
secret.hide();
start();
