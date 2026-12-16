const RATE = 48_000;
/** How far ahead sound is scheduled: enough to ride out small delays, too little to notice. */
const LEAD = 0.05;
/** More than this means sound arrived in a burst; skipping keeps it in step with the picture. */
const MAX_LEAD = 0.2;

/** Packets this short only say that the phone is silent. */
const SILENCE_BYTES = 2;

/** Plays Opus packets for the USB connection. Over Wi-Fi the browser does this itself. */
export class SoundPlayer {
  private readonly context = new AudioContext({ sampleRate: RATE, latencyHint: "interactive" });
  private readonly decoder: AudioDecoder;
  private next = 0;

  constructor() {
    this.decoder = new AudioDecoder({
      output: (data) => this.schedule(data),
      error: (e) => console.warn("No sound:", e.message),
    });
    this.decoder.configure({ codec: "opus", sampleRate: RATE, numberOfChannels: 2 });
  }

  async resume(): Promise<boolean> {
    // While blocked, resume() stays pending instead of failing.
    void this.context.resume();
    await new Promise((done) => setTimeout(done, 100));
    return this.context.state === "running";
  }

  play(timestamp: number, data: Uint8Array<ArrayBuffer>): void {
    if (data.length <= SILENCE_BYTES) return;
    if (this.context.state !== "running" || this.decoder.state !== "configured") return;
    this.decoder.decode(new EncodedAudioChunk({ type: "key", timestamp, data }));
  }

  close(): void {
    if (this.decoder.state !== "closed") this.decoder.close();
    void this.context.close();
  }

  private schedule(data: AudioData): void {
    const now = this.context.currentTime;
    if (this.next < now) this.next = now + LEAD;
    if (this.next < now + MAX_LEAD) {
      const buffer = this.context.createBuffer(data.numberOfChannels, data.numberOfFrames, data.sampleRate);
      for (let c = 0; c < data.numberOfChannels; c++) {
        const samples = new Float32Array(data.numberOfFrames);
        data.copyTo(samples, { planeIndex: c, format: "f32-planar" });
        buffer.copyToChannel(samples, c);
      }
      const source = this.context.createBufferSource();
      source.buffer = buffer;
      source.connect(this.context.destination);
      source.start(this.next);
      this.next += buffer.duration;
    }
    data.close();
  }
}
