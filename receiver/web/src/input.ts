import { encodePointer, encodeScroll, PointerAction, TOUCH } from "./protocol";

/** Turns mouse and touch events on `screen` into messages for the phone. `field` is what receives typing. */
export function captureInput(
  screen: HTMLElement,
  field: HTMLElement,
  size: () => { width: number; height: number },
  send: (message: Uint8Array<ArrayBuffer>) => void,
): void {
  function position(e: MouseEvent): [number, number] {
    const box = screen.getBoundingClientRect();
    const { width, height } = size();
    const scale = (value: number, length: number, limit: number) =>
      Math.max(0, Math.min(limit - 1, Math.round((value / length) * limit)));
    return [scale(e.clientX - box.left, box.width, width), scale(e.clientY - box.top, box.height, height)];
  }

  function pointer(action: PointerAction, e: PointerEvent): void {
    if (!e.isPrimary) return;
    send(encodePointer(action, e.buttons | (e.pointerType === "touch" ? TOUCH : 0), ...position(e)));
  }

  screen.addEventListener("pointermove", (e) => pointer(PointerAction.Move, e));
  screen.addEventListener("pointerdown", (e) => {
    // A finger must not open the on-screen keyboard; there is a button for that.
    if (e.pointerType !== "touch") field.focus({ preventScroll: true });
    screen.setPointerCapture(e.pointerId);
    pointer(PointerAction.Down, e);
  });
  screen.addEventListener("pointerup", (e) => pointer(PointerAction.Up, e));
  screen.addEventListener("pointercancel", (e) => pointer(PointerAction.Up, e));
  // Otherwise the click would take the focus away again.
  screen.addEventListener("mousedown", (e) => e.preventDefault());
  screen.addEventListener("contextmenu", (e) => e.preventDefault());
  screen.addEventListener("wheel", (e) => {
    e.preventDefault();
    const unit = e.deltaMode === WheelEvent.DOM_DELTA_LINE ? 1 / 3 : 1 / 100;
    send(encodeScroll(...position(e), -e.deltaX * unit, -e.deltaY * unit));
  }, { passive: false });
}
