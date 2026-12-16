//! Proves that the two ends of a Wi-Fi connection are the ones the user meant.
//!
//! The page and the handshake travel over plain HTTP, because browsers accept HTTPS only with a
//! certificate no phone can have. WebRTC encrypts everything after the handshake, so what must be
//! protected is the handshake itself: each side's SDP contains the fingerprint of its encryption key.
//!
//! * **With the QR code** both sides know a secret and sign their SDP with it.
//! * **Without it** both sides derive a six-digit number from the two SDPs and the user compares
//!   them. The receiver commits to its random number before seeing the phone's, so someone in the
//!   middle cannot search for keys that happen to give the same digits.

use hmac::{Hmac, KeyInit, Mac};
use sha2::{Digest, Sha256};
use std::fmt::Write;

#[derive(Clone, Copy)]
pub enum Side {
    Receiver,
    Phone,
}

fn mac(secret: &str, side: Side, nonce: &str, sdp: &str) -> Hmac<Sha256> {
    let label = match side {
        Side::Receiver => "deskwizer receiver",
        Side::Phone => "deskwizer phone",
    };
    let mut mac = Hmac::<Sha256>::new_from_slice(secret.as_bytes()).expect("any key length works");
    // The digest has a fixed length, so the parts cannot be shifted into each other.
    for part in [label, &digest(nonce), sdp] {
        mac.update(part.as_bytes());
        mac.update(b"\n");
    }
    mac
}

pub fn sign(secret: &str, side: Side, nonce: &str, sdp: &str) -> String {
    hex(&mac(secret, side, nonce, sdp).finalize().into_bytes())
}

/// Takes the same time whether or not the signature is right.
pub fn verify(secret: &str, side: Side, nonce: &str, sdp: &str, signature: &str) -> bool {
    unhex(signature).is_some_and(|s| mac(secret, side, nonce, sdp).verify_slice(&s).is_ok())
}

pub fn digest(text: &str) -> String {
    hex(&Sha256::digest(text))
}

/// The number both screens show, 0 to 999 999.
pub fn code(offer: &str, answer: &str, receiver_nonce: &str, phone_nonce: &str) -> u32 {
    let parts = [offer, answer, receiver_nonce, phone_nonce]
        .map(digest)
        .join("\n");
    let hash = Sha256::digest(format!("deskwizer code\n{parts}"));
    u32::from_be_bytes([hash[0], hash[1], hash[2], hash[3]]) % 1_000_000
}

pub fn hex(bytes: &[u8]) -> String {
    bytes.iter().fold(String::new(), |mut s, b| {
        let _ = write!(s, "{b:02x}");
        s
    })
}

fn unhex(text: &str) -> Option<Vec<u8>> {
    if !text.len().is_multiple_of(2) || !text.is_ascii() {
        return None;
    }
    (0..text.len())
        .step_by(2)
        .map(|i| u8::from_str_radix(&text[i..i + 2], 16).ok())
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn signature_covers_everything() {
        let s = sign("secret", Side::Receiver, "n", "sdp");
        assert!(verify("secret", Side::Receiver, "n", "sdp", &s));
        assert!(!verify("other", Side::Receiver, "n", "sdp", &s));
        assert!(!verify("secret", Side::Phone, "n", "sdp", &s));
        assert!(!verify("secret", Side::Receiver, "m", "sdp", &s));
        assert!(!verify("secret", Side::Receiver, "n", "sdq", &s));
        for bad in ["", "zz", "abc", "é!", &s[2..]] {
            assert!(!verify("secret", Side::Receiver, "n", "sdp", bad), "{bad}");
        }
    }

    /// The same values are checked in receiver/web/test/pairing.test.ts.
    #[test]
    fn agrees_with_the_browser() {
        assert_eq!(
            sign("secret", Side::Phone, "nonce", "v=0\r\n"),
            "86e8e7325884e6f5ed7596159768ab2abd391916b56114a80c17e5d26c4c9094"
        );
        assert_eq!(code("offer", "answer", "a", "b"), 896_249);
    }
}
