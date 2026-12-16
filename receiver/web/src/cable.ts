import { reloadIfOutdated, secret, type Link, type LinkEvents } from "./link";
import { SoundPlayer } from "./sound";
import { words } from "./words";

const FLAG_KEY = 1;
const FLAG_SOUND = 2;

/** For a computer attached by USB debugging: one WebSocket, decoded with WebCodecs. */
export function connectCable(events: LinkEvents): void {
  if (!("VideoDecoder" in window)) {
    events.closed(words.unsupportedCable, false);
    return;
  }
  const token = secret.get();
  if (!token) {
    events.closed(words.fullLink, false);
    return;
  }
  const canvas = document.createElement("canvas");
  const context = canvas.getContext("2d", { alpha: false, desynchronized: true })!;
  const socket = new WebSocket(`ws://${location.host}/session?token=${encodeURIComponent(token)}`);
  socket.binaryType = "arraybuffer";
  let decoder: VideoDecoder | undefined;
  const sound = new SoundPlayer();
  let frames = 0;
  let bytes = 0;

  const link: Link = {
    view: canvas,
    send: (message) => {
      if (socket.readyState === WebSocket.OPEN) socket.send(message);
    },
    allowSound: () => sound.resume(),
    stats: async () => ({ frames, bytes }),
  };

  function start(codec: string): void {
    if (decoder && decoder.state !== "closed") decoder.close();
    decoder = new VideoDecoder({
      output(frame) {
        context.drawImage(frame, 0, 0, canvas.width, canvas.height);
        frame.close();
        if (frames++ === 0) events.picture();
      },
      // Reconnecting makes the phone send a fresh keyframe.
      error: () => socket.close(),
    });
    decoder.configure({ codec, optimizeForLatency: true });
  }

  socket.onmessage = ({ data }: MessageEvent<string | ArrayBuffer>) => {
    if (typeof data === "string") {
      const { codec, width, height, build } = JSON.parse(data) as { codec: string; width: number; height: number; build: string };
      if (reloadIfOutdated(build)) return;
      canvas.width = width;
      canvas.height = height;
      start(codec);
      events.ready(link, width, height);
      return;
    }
    bytes += data.byteLength;
    const view = new DataView(data);
    const flags = view.getUint8(0);
    if (flags & FLAG_SOUND) return sound.play(Number(view.getBigUint64(1, true)), new Uint8Array(data, 9));
    if (decoder?.state !== "configured") return;
    decoder.decode(new EncodedVideoChunk({
      type: flags & FLAG_KEY ? "key" : "delta",
      timestamp: Number(view.getBigUint64(1, true)),
      data: new Uint8Array(data, 9),
    }));
  };
  socket.onclose = () => {
    sound.close();
    events.closed(words.reconnecting, true);
  };
}
