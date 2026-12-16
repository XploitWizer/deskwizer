//! Messages a receiver sends to the phone. Compact binary, little-endian.
//!
//! | type | layout after the type byte                          |
//! |------|-----------------------------------------------------|
//! | 1    | pointer: action u8, buttons u8, x u16, y u16        |
//! |      | (button bit 8 marks a finger instead of a mouse)    |
//! | 2    | scroll: x u16, y u16, dx i16, dy i16 (1/100 notch)  |
//! | 3    | key: down u8, modifiers u8, `KeyboardEvent.code`    |
//! | 4    | text: UTF-8, in any language                        |

use crate::keymap;

pub const MAX_MESSAGE: usize = 1024;
/// The longest key name is far shorter.
const MAX_KEY: usize = 64;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Event {
    Pointer {
        action: PointerAction,
        buttons: u8,
        x: u16,
        y: u16,
    },
    Scroll {
        x: u16,
        y: u16,
        dx: i16,
        dy: i16,
    },
    Key {
        down: bool,
        modifiers: u8,
        keycode: i32,
    },
    /// Something to write where the cursor is, for letters that are not on a US keyboard.
    Text(String),
    /// Raised by the engine itself when a receiver needs a fresh starting picture.
    KeyframeNeeded,
    /// Raised when a receiver goes away, so held buttons and keys can be released.
    ReceiverLeft,
    /// The number of connected receivers changed.
    Receivers(u32),
    /// Someone without the QR code wants to connect. Both screens show `code`.
    ApprovalNeeded {
        id: u32,
        code: u32,
    },
    /// The request was answered or given up.
    ApprovalClosed {
        id: u32,
    },
    /// What the slowest connection can carry, in bits per second.
    Bitrate(u32),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PointerAction {
    Move = 0,
    Down = 1,
    Up = 2,
}

/// Returns `None` for anything malformed or unknown; callers ignore such messages.
pub fn parse(msg: &[u8]) -> Option<Event> {
    if msg.len() > MAX_MESSAGE {
        return None;
    }
    let (&kind, body) = msg.split_first()?;
    let word = |i: usize| Some(u16::from_le_bytes([*body.get(i)?, *body.get(i + 1)?]));
    match kind {
        1 if body.len() == 6 => Some(Event::Pointer {
            action: match body[0] {
                0 => PointerAction::Move,
                1 => PointerAction::Down,
                2 => PointerAction::Up,
                _ => return None,
            },
            buttons: body[1] & 0b1111,
            x: word(2)?,
            y: word(4)?,
        }),
        2 if body.len() == 8 => Some(Event::Scroll {
            x: word(0)?,
            y: word(2)?,
            dx: word(4)? as i16,
            dy: word(6)? as i16,
        }),
        3 if body.len() > 2 && msg.len() <= MAX_KEY => Some(Event::Key {
            down: body[0] != 0,
            modifiers: body[1] & 0b1_1111,
            keycode: keymap::android_keycode(std::str::from_utf8(&body[2..]).ok()?)?,
        }),
        4 => {
            let text: String = std::str::from_utf8(body)
                .ok()?
                .chars()
                .filter(|c| !c.is_control() || matches!(c, '\n' | '\t'))
                .collect();
            (!text.is_empty()).then_some(Event::Text(text))
        }
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_pointer_and_scroll() {
        assert_eq!(
            parse(&[1, 1, 1, 0x80, 0x07, 0x38, 0x04]),
            Some(Event::Pointer {
                action: PointerAction::Down,
                buttons: 1,
                x: 1920,
                y: 1080
            })
        );
        assert_eq!(
            parse(&[2, 1, 0, 2, 0, 0, 0, 0x9c, 0xff]),
            Some(Event::Scroll {
                x: 1,
                y: 2,
                dx: 0,
                dy: -100
            })
        );
    }

    #[test]
    fn parses_key() {
        let mut m = vec![3, 1, 1];
        m.extend(b"KeyA");
        assert_eq!(
            parse(&m),
            Some(Event::Key {
                down: true,
                modifiers: 1,
                keycode: 29
            })
        );
    }

    #[test]
    fn parses_text_in_any_language() {
        let text = |s: &str| parse(&[&[4], s.as_bytes()].concat());
        assert_eq!(text("नमस्ते é 😀\n"), Some(Event::Text("नमस्ते é 😀\n".into())));
        assert_eq!(text("a\u{1b}\u{7f}b"), Some(Event::Text("ab".into())));
        assert_eq!(text("\u{8}"), None);
        assert_eq!(text(&"x".repeat(1024)), None);
    }

    #[test]
    fn rejects_bad_input() {
        for m in [
            &[4][..],
            &[4, 0xff, 0xfe],
            &[],
            &[1],
            &[1, 9, 0, 0, 0, 0, 0],
            &[2, 0],
            &[3, 1, 0],
            &[3, 1, 0, 0xff],
            &[9, 9],
        ] {
            assert_eq!(parse(m), None, "{m:?}");
        }
        assert_eq!(parse(&[3; 200]), None);
    }
}
