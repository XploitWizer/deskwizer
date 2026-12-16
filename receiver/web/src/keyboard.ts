import { interpret, modifiers } from "./keys";
import { encodeKey, encodeText } from "./protocol";
import { TypingSync } from "./typing";

type Send = (message: Uint8Array<ArrayBuffer>) => void;

/**
 * Sends everything that is typed: on real keyboards of any layout, through input methods such as
 * those for Hindi or Chinese, by dictation, and on the keyboard of a touch screen.
 *
 * `field` is an invisible text field. Browsers offer input methods and on-screen keyboards only there.
 */
export function captureKeyboard(field: HTMLTextAreaElement, send: Send): { press(code: string): void; holdCtrl(on: boolean): void } {
  const mac = /Mac/.test(navigator.platform) && navigator.maxTouchPoints < 2;
  /** By `KeyboardEvent.code`, what was sent for it. A Mac may name the key differently when it is let go. */
  const held = new Map<string, string>();
  let ctrl = false;

  const tap = (code: string, mods = 0) => {
    send(encodeKey(true, mods, code));
    send(encodeKey(false, mods, code));
  };
  const text = (value: string) => encodeText(value).forEach(send);
  const typing = new TypingSync((count) => { for (let i = 0; i < count; i++) tap("Backspace"); }, text);

  /** What was written so far no longer changes. */
  function finish(): void {
    field.value = "";
    typing.forget();
  }

  document.addEventListener("keydown", (e) => {
    if (e.target instanceof HTMLButtonElement) return; // "Try again"
    const press = interpret(e, mac);
    if (press === "compose") return;
    e.preventDefault();
    finish();
    if ("text" in press) return ctrl ? shortcut(press.text) : text(press.text);
    const mods = press.mods | (ctrl ? 2 : 0);
    if (press.tap) return tap(press.code, mods);
    held.set(e.code, press.code);
    send(encodeKey(true, mods, press.code));
  });
  document.addEventListener("keyup", (e) => {
    const code = held.get(e.code);
    if (code === undefined) return;
    held.delete(e.code);
    send(encodeKey(false, modifiers(e), code));
  });

  function shortcut(letter: string): void {
    if (/^[a-z]$/i.test(letter)) tap(`Key${letter.toUpperCase()}`, 2);
    else text(letter);
  }

  field.addEventListener("input", (event) => {
    const e = event as InputEvent;
    if (ctrl && e.data) {
      shortcut(e.data.slice(-1));
      return finish();
    }
    // With an empty field there is nothing to compare, but a deletion is still meant for the desktop.
    if (field.value === "" && e.inputType?.startsWith("delete") && typing.empty) return tap("Backspace");
    typing.update(field.value, e.isComposing);
    if (!e.isComposing && field.value.length > 200) finish();
  });
  field.addEventListener("compositionend", () => typing.update(field.value, false));

  const release = () => {
    for (const code of held.values()) send(encodeKey(false, 0, code));
    held.clear();
    finish();
  };
  window.addEventListener("blur", release);
  document.addEventListener("visibilitychange", release);

  return {
    press: (code) => {
      finish();
      tap(code, ctrl ? 2 : 0);
    },
    holdCtrl: (on) => { ctrl = on; },
  };
}
