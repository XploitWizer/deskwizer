import { reloadIfOutdated, secret, type Link, type LinkEvents } from "./link";
import { code, digest, formatCode, randomNonce, sign } from "./pairing";
import { words } from "./words";

type Reply =
  | { answer: string; signature: string }
  | { answer: string; nonce: string }
  | { error: "expired" | "unsupported" | "busy" | "refused" | "failed" };

/** For any screen on the same network. Everything after the handshake is encrypted by WebRTC. */
export async function connectWifi(events: LinkEvents): Promise<void> {
  if (!("RTCPeerConnection" in window)) return events.closed(words.unsupported, false);

  const video = document.createElement("video");
  video.muted = video.autoplay = video.playsInline = true;
  video.disablePictureInPicture = true;
  const peer = new RTCPeerConnection();
  const { receiver } = peer.addTransceiver("video", { direction: "recvonly" });
  // Show pictures the moment they arrive.
  if ("jitterBufferTarget" in receiver) receiver.jitterBufferTarget = 0;
  peer.addTransceiver("audio", { direction: "recvonly" });
  const audio = new Audio();
  audio.autoplay = true;
  const input = peer.createDataChannel("input");
  const socket = new WebSocket(`ws://${location.host}/pair`);
  const token = secret.get();
  const nonce = randomNonce();

  let closed = false;
  function close(message: string, retry: boolean): void {
    if (closed) return;
    closed = true;
    socket.close();
    peer.close();
    audio.srcObject = null;
    events.closed(message, retry);
  }

  const link: Link = {
    view: video,
    send: (message) => {
      if (input.readyState === "open") input.send(message);
    },
    allowSound: () => audio.play().then(() => true, () => false),
    async stats() {
      for (const report of (await receiver.getStats()).values()) {
        if (report.type === "inbound-rtp") return { frames: report.framesDecoded ?? 0, bytes: report.bytesReceived ?? 0 };
      }
      return { frames: 0, bytes: 0 };
    },
  };

  peer.ontrack = (e) => {
    // Two streams on purpose: within one, the browser would hold back the picture to match the sound.
    (e.track.kind === "audio" ? audio : video).srcObject = new MediaStream([e.track]);
  };
  video.onloadeddata = () => events.picture();
  peer.onconnectionstatechange = () => {
    if (peer.connectionState === "failed") close(words.reconnecting, true);
  };
  input.onmessage = ({ data }: MessageEvent<string>) => {
    // This arrives encrypted, unlike anything on the socket.
    const hello = JSON.parse(data) as { width: number; height: number; build: string; token: string | null };
    if (hello.token) secret.set(hello.token);
    if (reloadIfOutdated(hello.build)) return;
    events.ready(link, hello.width, hello.height);
  };

  const { sdp } = await peer.createOffer();
  // Browsers play Opus in mono unless told otherwise.
  await peer.setLocalDescription({ type: "offer", sdp: sdp!.replace(/(a=fmtp:\d+ .*useinbandfec=1)/, "$1;stereo=1") });
  const offer = peer.localDescription!.sdp;

  const hello = () => socket.send(JSON.stringify(
    token ? { offer, nonce, signature: sign(token, "receiver", nonce, offer) } : { offer, commitment: digest(nonce) },
  ));
  if (socket.readyState === WebSocket.OPEN) hello();
  else socket.onopen = hello;

  socket.onclose = () => close(words.reconnecting, true);
  socket.onmessage = async ({ data }: MessageEvent<string>) => {
    const reply = JSON.parse(data) as Reply;
    if ("error" in reply) {
      if (reply.error === "expired") secret.forget();
      return close(words[reply.error], false);
    }
    if ("signature" in reply) {
      if (!token || reply.signature !== sign(token, "phone", nonce, reply.answer)) return close(words.failed, false);
    } else {
      // A phone that was sent a secret must prove it knows the same one.
      if (token) return close(words.failed, false);
      socket.send(JSON.stringify({ nonce }));
      events.compare(formatCode(code(offer, reply.answer, nonce, reply.nonce)));
    }
    try {
      await peer.setRemoteDescription({ type: "answer", sdp: reply.answer });
    } catch {
      close(words.unsupported, false);
    }
  };
}
