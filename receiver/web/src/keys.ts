// No imports, so that tests can load it as it is.

export function modifiers(e: KeyboardEvent): number {
  return (e.shiftKey ? 1 : 0) | (e.ctrlKey ? 2 : 0) | (e.altKey ? 4 : 0) | (e.metaKey ? 8 : 0)
    | (e.getModifierState("CapsLock") ? 16 : 0);
}

/** What a key press means for the phone. */
export type Press =
  | { text: string }
  /** `tap`: pressed and let go at once, because the browser will not say when it is let go. */
  | { code: string; mods: number; tap: boolean }
  /** The browser or its input method turns this into text; wait for that. */
  | "compose";

const SHIFTED: Record<string, string> = {
  Digit1: "1!", Digit2: "2@", Digit3: "3#", Digit4: "4$", Digit5: "5%", Digit6: "6^", Digit7: "7&", Digit8: "8*", Digit9: "9(", Digit0: "0)",
  Minus: "-_", Equal: "=+", BracketLeft: "[{", BracketRight: "]}", Backslash: "\\|", Semicolon: ";:", Quote: "'\"", Comma: ",<", Period: ".>", Slash: "/?", Backquote: "`~",
  Space: "  ",
};

/** The character a US keyboard has there. It is the only keyboard the phone's desktop knows. */
function onUsKeyboard(code: string, shift: boolean, caps: boolean): string | undefined {
  if (/^Key[A-Z]$/.test(code)) return shift !== caps ? code.slice(3) : code.slice(3).toLowerCase();
  if (/^Numpad\d$/.test(code)) return code.slice(6);
  return SHIFTED[code]?.[shift ? 1 : 0];
}

/**
 * Keys are sent as keys where the phone will make the same character of them, so that holding one
 * works in games. Everything else is sent as the character itself, whatever the keyboard.
 */
export function interpret(e: KeyboardEvent, mac: boolean): Press {
  if (e.isComposing || e.keyCode === 229 || e.key === "Dead" || e.key === "Process") return "compose";
  const mods = modifiers(e);
  const altGr = e.getModifierState("AltGraph");
  const printable = [...e.key].length === 1;
  if ((e.ctrlKey || e.metaKey) && !altGr) {
    // Shortcuts belong to the letter, which is elsewhere on a French or German keyboard. With Hindi or
    // Russian there is no such letter, so there the place counts.
    const code = /^[a-z]$/i.test(e.key) ? `Key${e.key.toUpperCase()}` : e.code || e.key;
    // Mac users reach for Cmd where Android expects Ctrl. And a Mac hides when letters are let go then.
    return mac && e.metaKey ? { code, mods: (mods & ~8) | 2, tap: true } : { code, mods, tap: false };
  }
  if (printable) {
    const same = e.key === onUsKeyboard(e.code, e.shiftKey, (mods & 16) !== 0);
    if (!same) return { text: e.key };
    if (e.altKey && (altGr || mac)) return { text: e.key };
  }
  // Keyboards on touch screens often leave out the code.
  return { code: e.code || e.key, mods, tap: false };
}
