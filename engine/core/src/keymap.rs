//! Physical key names (W3C `KeyboardEvent.code`) to Android key codes.

pub fn android_keycode(code: &str) -> Option<i32> {
    let last = || code.bytes().last().unwrap_or(0) as i32;
    if code.len() == 4 && code.starts_with("Key") && code.as_bytes()[3].is_ascii_uppercase() {
        return Some(29 + last() - b'A' as i32);
    }
    if code.len() == 6 && code.starts_with("Digit") && code.as_bytes()[5].is_ascii_digit() {
        return Some(7 + last() - b'0' as i32);
    }
    if code.len() == 7 && code.starts_with("Numpad") && code.as_bytes()[6].is_ascii_digit() {
        return Some(144 + last() - b'0' as i32);
    }
    if let Some(n) = code.strip_prefix('F').and_then(|n| n.parse::<i32>().ok()) {
        return (1..=12).contains(&n).then_some(130 + n);
    }
    Some(match code {
        "ArrowUp" => 19,
        "ArrowDown" => 20,
        "ArrowLeft" => 21,
        "ArrowRight" => 22,
        "Comma" => 55,
        "Period" => 56,
        "AltLeft" => 57,
        "AltRight" => 58,
        "ShiftLeft" => 59,
        "ShiftRight" => 60,
        "Tab" => 61,
        "Space" => 62,
        "Enter" => 66,
        "Backspace" => 67,
        "Backquote" => 68,
        "Minus" => 69,
        "Equal" => 70,
        "BracketLeft" => 71,
        "BracketRight" => 72,
        "Backslash" => 73,
        "Semicolon" => 74,
        "Quote" => 75,
        "Slash" => 76,
        "PageUp" => 92,
        "PageDown" => 93,
        "Escape" => 111,
        "BrowserBack" => 4,
        "Delete" => 112,
        "ControlLeft" => 113,
        "ControlRight" => 114,
        "CapsLock" => 115,
        "Home" => 122,
        "End" => 123,
        "Insert" => 124,
        "NumpadDivide" => 154,
        "NumpadMultiply" => 155,
        "NumpadSubtract" => 156,
        "NumpadAdd" => 157,
        "NumpadDecimal" => 158,
        "NumpadEnter" => 160,
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::android_keycode as k;

    #[test]
    fn maps_ranges_and_names() {
        assert_eq!((k("KeyA"), k("KeyZ")), (Some(29), Some(54)));
        assert_eq!((k("Digit0"), k("Digit9")), (Some(7), Some(16)));
        assert_eq!(
            (k("Numpad0"), k("F1"), k("F12")),
            (Some(144), Some(131), Some(142))
        );
        assert_eq!(k("Enter"), Some(66));
        for bad in ["", "Keya", "F13", "F0", "Power", "Digit"] {
            assert_eq!(k(bad), None, "{bad}");
        }
    }
}
