import { encodeKey, encodePointer, encodeScroll, PointerAction } from "./protocol";

/** What the TV app reports when a button on the remote control is pressed or released. */
export type RemoteKey = "up" | "down" | "left" | "right" | "ok" | "back" | "scrollUp" | "scrollDown";

const DIRECTIONS: Partial<Record<RemoteKey, [number, number]>> = { up: [0, -1], down: [0, 1], left: [-1, 0], right: [1, 0] };
/** In pixels of the desktop per second. A short press must be able to hit a small button. */
const SLOWEST = 220;
const FASTEST = 1500;
const SPEED_UP_MS = 900;
const HOLD_MS = 600;
const HIDE_MS = 5000;

/** Lets the buttons of a TV remote control move a mouse pointer, which is drawn here and so reacts at once. */
export function remoteControl(
  screen: HTMLElement,
  size: () => { width: number; height: number },
  send: (message: Uint8Array<ArrayBuffer>) => void,
): (key: RemoteKey, down: boolean) => void {
  const pointer = document.createElement("div");
  pointer.id = "pointer";
  pointer.innerHTML = '<svg viewBox="0 0 24 24" width="32" height="32"><path d="M1 1v17l4.3-3.8 2.8 6.6 3.1-1.3-2.8-6.5h5.6z" stroke="#fff" stroke-width="2.2" stroke-linejoin="round"/></svg>';
  pointer.hidden = true;
  document.body.append(pointer);

  let x = NaN;
  let y = NaN;
  const held = new Set<RemoteKey>();
  let since = 0;
  let last = 0;
  let hold = 0;
  let hide = 0;

  function show(): void {
    const box = screen.getBoundingClientRect();
    const { width, height } = size();
    if (Number.isNaN(x)) [x, y] = [width / 2, height / 2];
    pointer.style.transform = `translate(${box.left + (x / width) * box.width}px, ${box.top + (y / height) * box.height}px)`;
    pointer.hidden = false;
    clearTimeout(hide);
    hide = window.setTimeout(() => (pointer.hidden = true), HIDE_MS);
  }

  const at = (action: PointerAction, buttons: number) => send(encodePointer(action, buttons, Math.round(x), Math.round(y)));

  function click(button: number): void {
    show();
    at(PointerAction.Down, button);
    at(PointerAction.Up, 0);
  }

  function move(now: number): void {
    let dx = 0;
    let dy = 0;
    for (const key of held) {
      dx += DIRECTIONS[key]?.[0] ?? 0;
      dy += DIRECTIONS[key]?.[1] ?? 0;
    }
    if (dx === 0 && dy === 0) return;
    const { width, height } = size();
    const speed = SLOWEST + (FASTEST - SLOWEST) * Math.min(1, (now - since) / SPEED_UP_MS) ** 2;
    const step = (speed * Math.min(50, now - last)) / 1000;
    last = now;
    show();
    x = Math.max(0, Math.min(width - 1, x + dx * step));
    y = Math.max(0, Math.min(height - 1, y + dy * step));
    show();
    at(PointerAction.Move, 0);
    requestAnimationFrame(move);
  }

  return (key, down) => {
    if (DIRECTIONS[key]) {
      if (!down) return void held.delete(key);
      if (held.has(key)) return; // the remote repeats a key that is held
      held.add(key);
      if (held.size > 1) return;
      since = last = performance.now();
      requestAnimationFrame(move);
    } else if (key === "ok") {
      // A long press is the right mouse button.
      if (down && !hold) {
        hold = window.setTimeout(() => {
          hold = -1;
          click(2);
        }, HOLD_MS);
      } else if (!down) {
        if (hold > 0) {
          clearTimeout(hold);
          click(1);
        }
        hold = 0;
      }
    } else if (key === "back") {
      send(encodeKey(down, 0, "BrowserBack"));
    } else if (down) {
      show();
      send(encodeScroll(Math.round(x), Math.round(y), 0, key === "scrollUp" ? 1 : -1));
    }
  };
}
