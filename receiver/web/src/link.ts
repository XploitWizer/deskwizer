/** A live connection to the phone. */
export interface Link {
  /** Shows the desktop; placed on the page by the caller. */
  readonly view: HTMLElement;
  send(message: Uint8Array<ArrayBuffer>): void;
  /** Browsers allow sound only after a click, tap or key press. Resolves to whether it is on now. */
  allowSound(): Promise<boolean>;
  stats(): Promise<{ frames: number; bytes: number }>;
}

export interface LinkEvents {
  /** The desktop has this size and can be shown. */
  ready(link: Link, width: number, height: number): void;
  /** The first picture is on screen. */
  picture(): void;
  /** Connection lost or refused. `retry` is false when trying again by itself is pointless. */
  closed(message: string, retry: boolean): void;
  /** The user has to compare this number with the phone. */
  compare(code: string): void;
}

/**
 * A page that stays open reconnects after Deskwizer was updated, but still runs its old code.
 * Returns true if it has to be, and is being, loaded again.
 */
export function reloadIfOutdated(build: string): boolean {
  if (build === document.documentElement.dataset.build) return false;
  location.reload();
  return true;
}

/** Remembers the phone's secret for this tab, so a reload or a short dropout reconnects by itself. */
export const secret = {
  get: (): string | undefined =>
    new URLSearchParams(location.hash.slice(1)).get("token") ?? sessionStorage.getItem("token") ?? undefined,
  set: (token: string): void => sessionStorage.setItem("token", token),
  /** Leaves the secret out of the address bar and browser history. */
  hide(): void {
    const params = new URLSearchParams(location.hash.slice(1));
    const token = params.get("token");
    if (!token) return;
    this.set(token);
    params.delete("token");
    history.replaceState(null, "", location.pathname + ([...params].length ? `#${params}` : ""));
  },
  forget(): void {
    sessionStorage.removeItem("token");
  },
};
