//! Hands encoded video and sound to every receiver without ever letting a slow one build up delay.
//!
//! A receiver that falls behind is skipped until the next keyframe instead of being
//! fed stale pictures. Sound has its own queue, so neither ever waits for the other.

use bytes::{BufMut, Bytes, BytesMut};
use std::sync::Mutex;
use tokio::sync::mpsc;

/// Encoded frames that may wait for one receiver (about 130 ms at 60 fps).
const QUEUE: usize = 8;
/// Sound packets of 20 ms that may wait for one receiver.
const SOUND_QUEUE: usize = 10;
const FLAG_KEY: u8 = 1;
const FLAG_SOUND: u8 = 2;
/// flags u8, timestamp u64
const HEADER: usize = 9;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Packet {
    /// Codec name a browser decoder understands, e.g. `avc1.42c029`.
    Config(String),
    /// flags u8, timestamp u64 (microseconds, little-endian), H.264 data
    Frame(Bytes),
}

/// What one receiver gets.
pub struct Subscription {
    pub video: mpsc::Receiver<Packet>,
    /// flags u8, timestamp u64 (microseconds, little-endian), one Opus packet
    pub sound: mpsc::Receiver<Bytes>,
}

#[derive(Default)]
pub struct Hub {
    state: Mutex<State>,
}

#[derive(Default)]
struct State {
    parameter_sets: Bytes,
    codec: Option<String>,
    receivers: Vec<Receiver>,
    keyframe_requested: bool,
}

struct Receiver {
    tx: mpsc::Sender<Packet>,
    sound: mpsc::Sender<Bytes>,
    waiting_for_key: bool,
}

impl Hub {
    /// The caller must request a keyframe afterwards; a receiver starts on one.
    pub fn subscribe(&self) -> Subscription {
        let (tx, video) = mpsc::channel(QUEUE);
        let (sound_tx, sound) = mpsc::channel(SOUND_QUEUE);
        let mut s = self.state.lock().unwrap();
        if let Some(codec) = &s.codec {
            let _ = tx.try_send(Packet::Config(codec.clone()));
        }
        s.receivers.push(Receiver {
            tx,
            sound: sound_tx,
            waiting_for_key: true,
        });
        s.keyframe_requested = true;
        Subscription { video, sound }
    }

    /// Stores SPS/PPS, which are repeated in front of every keyframe.
    pub fn set_parameter_sets(&self, data: &[u8]) {
        let mut s = self.state.lock().unwrap();
        s.parameter_sets = Bytes::copy_from_slice(data);
        s.codec = codec_name(data);
        if let Some(codec) = s.codec.clone() {
            s.receivers.retain(|r| {
                !matches!(
                    r.tx.try_send(Packet::Config(codec.clone())),
                    Err(mpsc::error::TrySendError::Closed(_))
                )
            });
        }
    }

    /// Returns true when the encoder should produce a keyframe soon.
    pub fn push(&self, data: &[u8], key: bool, pts_us: u64) -> bool {
        let mut s = self.state.lock().unwrap();
        s.receivers.retain(|r| !r.tx.is_closed());
        if s.receivers.is_empty() {
            return false;
        }
        let headers: &[u8] = if key { &s.parameter_sets } else { &[] };
        let flags = if key { FLAG_KEY } else { 0 };
        let packet = Packet::Frame(message(flags, pts_us, &[headers, data]));

        let mut fell_behind = false;
        for r in &mut s.receivers {
            if r.waiting_for_key && !key {
                continue;
            }
            r.waiting_for_key = r.tx.try_send(packet.clone()).is_err();
            fell_behind |= r.waiting_for_key;
        }
        if key {
            s.keyframe_requested = false;
        }
        let ask = fell_behind && !s.keyframe_requested;
        s.keyframe_requested |= ask;
        ask
    }

    /// One Opus packet. A receiver that cannot keep up misses it rather than hearing it late.
    pub fn push_sound(&self, data: &[u8], pts_us: u64) {
        let s = self.state.lock().unwrap();
        if s.receivers.is_empty() {
            return;
        }
        let packet = message(FLAG_SOUND, pts_us, &[data]);
        for r in &s.receivers {
            let _ = r.sound.try_send(packet.clone());
        }
    }
}

fn message(flags: u8, pts_us: u64, parts: &[&[u8]]) -> Bytes {
    let size: usize = parts.iter().map(|p| p.len()).sum();
    let mut b = BytesMut::with_capacity(HEADER + size);
    b.put_u8(flags);
    b.put_u64_le(pts_us);
    parts.iter().for_each(|p| b.put_slice(p));
    b.freeze()
}

/// Takes apart a frame or sound packet: timestamp in microseconds, then the encoded data.
pub fn split(packet: &Bytes) -> (u64, &[u8]) {
    let (header, data) = packet.split_at(HEADER);
    let pts = header[1..].try_into().expect("the header has a fixed size");
    (u64::from_le_bytes(pts), data)
}

/// Builds the RFC 6381 codec string from the first SPS in an Annex B buffer.
fn codec_name(data: &[u8]) -> Option<String> {
    let sps = data
        .windows(4)
        .position(|w| w[..3] == [0, 0, 1] && w[3] & 0x1f == 7)?;
    let p = data.get(sps + 4..sps + 7)?;
    Some(format!("avc1.{:02x}{:02x}{:02x}", p[0], p[1], p[2]))
}

#[cfg(test)]
mod tests {
    use super::*;

    const SPS: [u8; 10] = [0, 0, 0, 1, 0x67, 0x42, 0xc0, 0x29, 1, 2];

    fn is_key(p: Packet) -> bool {
        matches!(p, Packet::Frame(b) if b[0] == FLAG_KEY)
    }

    #[test]
    fn new_receiver_starts_with_config_then_keyframe() {
        let hub = Hub::default();
        hub.set_parameter_sets(&SPS);
        let mut rx = hub.subscribe().video;
        hub.push(b"delta", false, 1);
        hub.push(b"key", true, 2);
        assert_eq!(rx.try_recv().unwrap(), Packet::Config("avc1.42c029".into()));
        let Packet::Frame(b) = rx.try_recv().unwrap() else {
            panic!()
        };
        assert_eq!(
            (b[0], &b[1..9], &b[9..19], &b[19..]),
            (1, &2u64.to_le_bytes()[..], &SPS[..], &b"key"[..])
        );
        assert!(rx.try_recv().is_err());
    }

    #[test]
    fn slow_receiver_skips_to_next_keyframe_and_asks_once() {
        let hub = Hub::default();
        let mut rx = hub.subscribe().video;
        assert!(!hub.push(b"k", true, 0));
        let asks = (0..50).filter(|_| hub.push(b"d", false, 0)).count();
        assert_eq!(asks, 1);
        while rx.try_recv().is_ok() {}
        hub.push(b"d", false, 0);
        assert!(rx.try_recv().is_err(), "stale delta frame was delivered");
        hub.push(b"k", true, 0);
        assert!(is_key(rx.try_recv().unwrap()));
    }

    #[test]
    fn sound_flows_without_waiting_for_video() {
        let hub = Hub::default();
        let mut rx = hub.subscribe();
        for i in 0..50 {
            hub.push_sound(b"opus", i);
        }
        let first = rx.sound.try_recv().unwrap();
        assert_eq!((first[0], split(&first)), (FLAG_SOUND, (0, &b"opus"[..])));
        let rest = std::iter::from_fn(|| rx.sound.try_recv().ok()).count();
        assert_eq!(
            rest,
            SOUND_QUEUE - 1,
            "a stalled receiver must not collect old sound"
        );
        assert!(rx.video.try_recv().is_err());
    }

    #[test]
    fn closed_receivers_are_forgotten() {
        let hub = Hub::default();
        drop(hub.subscribe());
        hub.push(b"k", true, 0);
        assert!(hub.state.lock().unwrap().receivers.is_empty());
    }
}
