import { words } from "./words";

/** Keys that keyboards on touch screens lack. Ctrl stays down for the next letter. */
const EXTRA: [label: string, code: string][] = [
  ["Esc", "Escape"], ["Tab", "Tab"], ["Ctrl", ""], ["←", "ArrowLeft"], ["↑", "ArrowUp"], ["↓", "ArrowDown"], ["→", "ArrowRight"],
];

/**
 * A button that opens the tablet's own keyboard, with a row of extra keys above it. The desktop
 * shrinks to the space that is left, so what is being typed stays in sight.
 */
export function touchKeys(field: HTMLTextAreaElement, keyboard: { press(code: string): void; holdCtrl(on: boolean): void }): void {
  const root = document.documentElement;
  const button = document.createElement("button");
  button.id = "keys";
  button.setAttribute("aria-label", words.keyboard);
  button.innerHTML = '<svg viewBox="0 0 24 24" width="26" height="26"><path fill="currentColor" d="M20 5H4a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2zm-9 3h2v2h-2zm0 3h2v2h-2zM8 8h2v2H8zm0 3h2v2H8zm-1 2H5v-2h2zm0-3H5V8h2zm9 7H8v-2h8zm0-4h-2v-2h2zm0-3h-2V8h2zm3 3h-2v-2h2zm0-3h-2V8h2z"/></svg>';
  const row = document.createElement("div");
  row.id = "extra";
  row.hidden = true;
  document.body.append(button, row);

  // A press must not take the focus from the field, or the keyboard would close.
  const onPress = (element: HTMLElement, action: () => void) => element.addEventListener("pointerdown", (e) => {
    e.preventDefault();
    action();
  });

  let ctrl: HTMLButtonElement | undefined;
  function setCtrl(on: boolean): void {
    ctrl?.classList.toggle("on", on);
    keyboard.holdCtrl(on);
  }
  for (const [label, code] of EXTRA) {
    const key = document.createElement("button");
    key.textContent = label;
    if (code) onPress(key, () => { keyboard.press(code); setCtrl(false); });
    else {
      ctrl = key;
      onPress(key, () => setCtrl(!key.classList.contains("on")));
    }
    row.append(key);
  }
  field.addEventListener("input", () => setCtrl(false));

  /** The user asked for the keyboard. Focus alone says little: next to a real keyboard the field always has it. */
  let wanted = false;
  /** It has appeared since then. */
  let appeared = false;
  let tallest = 0;

  // Browsers open a keyboard only while handling a finished tap.
  button.addEventListener("click", () => {
    if (wanted) return field.blur();
    if (document.activeElement !== field) {
      field.focus({ preventScroll: true });
    } else {
      // Only a new focus opens it, and browsers do not notice one that leaves and returns at once.
      field.blur();
      setTimeout(() => field.focus({ preventScroll: true }), 60);
    }
    setTimeout(() => {
      wanted = document.activeElement === field;
      appeared = false;
      fit();
    }, 80);
  });
  onPress(button, () => {});

  function fit(): void {
    const view = window.visualViewport;
    const height = view ? view.height : window.innerHeight;
    // Browsers do not say that a keyboard is open, but it takes away a good part of the page.
    tallest = Math.max(tallest, height);
    if (height < tallest * 0.85) appeared = true;
    else if (appeared) wanted = false; // closed with the system's own gesture
    row.hidden = !wanted;
    root.classList.toggle("typing", wanted);
    root.style.setProperty("--height", `${height - (wanted ? row.offsetHeight : 0)}px`);
    root.style.setProperty("--top", `${view?.offsetTop ?? 0}px`);
    row.style.top = `${(view?.offsetTop ?? 0) + height - row.offsetHeight}px`;
  }
  field.addEventListener("blur", () => {
    setCtrl(false);
    wanted = false;
    fit();
  });
  window.visualViewport?.addEventListener("resize", fit);
  window.visualViewport?.addEventListener("scroll", fit);
  window.addEventListener("resize", fit);
  window.addEventListener("orientationchange", () => (tallest = 0));
  fit();
}
