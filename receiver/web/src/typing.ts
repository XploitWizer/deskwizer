/**
 * Works out what to erase and write so that the desktop has the same text as a field in the browser.
 * The same idea as TypingSync in the phone app.
 */
export class TypingSync {
  private sent: string[] = [];

  private readonly erase: (count: number) => void;
  private readonly write: (text: string) => void;

  constructor(erase: (count: number) => void, write: (text: string) => void) {
    this.erase = erase;
    this.write = write;
  }

  get empty(): boolean {
    return this.sent.length === 0;
  }

  update(text: string, unfinished: boolean): void {
    const now = [...text];
    let same = 0;
    while (same < now.length && now[same] === this.sent[same]) same++;
    const added = now.slice(same).join("");
    const gone = this.sent.slice(same).join("");
    // Scripts such as Devanagari combine letters, so they are sent as whole words. Erasing part of a
    // combined letter would depend on the app.
    if (unfinished && !(isPlain(added) && isPlain(gone))) return;
    if (gone) this.erase(this.sent.length - same);
    if (added) this.write(added);
    this.sent = now;
  }

  forget(): void {
    this.sent = [];
  }
}

const isPlain = (text: string) => /^[ -~\n]*$/.test(text);
