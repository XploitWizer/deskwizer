//! JNI surface used by the Kotlin helper (`com.xploitwizer.deskwizer.helper.Engine`) and, in
//! [`starter`], by the app itself.

mod starter;

use deskwizer_core::protocol::Event;
use deskwizer_transport::{Session, WifiServer, serve_cable};
use jni::{
    JNIEnv,
    objects::{JByteBuffer, JClass, JIntArray, JString},
    sys::{jboolean, jint, jlong, jstring},
};
use std::sync::{
    Mutex, OnceLock,
    mpsc::{self, Receiver},
};
use tokio::{net::TcpListener, runtime::Runtime};

struct Engine {
    session: Session,
    events: Mutex<Receiver<Event>>,
    /// The text of the last text event, until it is fetched.
    text: Mutex<String>,
    wifi: Mutex<WifiServer>,
    runtime: Runtime,
}

static ENGINE: OnceLock<Engine> = OnceLock::new();

const BUFFER_FLAG_KEY_FRAME: jint = 1;
const BUFFER_FLAG_CODEC_CONFIG: jint = 2;

/// Serves a computer attached by USB. Wi-Fi stays off until `setWifiNetworks`.
/// Throws `IOException` on failure.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_start(
    mut env: JNIEnv,
    _: JClass,
    port: jint,
    token: JString,
    width: jint,
    height: jint,
) {
    let result = (|| -> Result<(), Box<dyn std::error::Error>> {
        let token: String = env.get_string(&token)?.into();
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()?;
        let port = u16::try_from(port)?;
        let listener = runtime.block_on(TcpListener::bind(("127.0.0.1", port)))?;
        let (tx, rx) = mpsc::channel();
        let session = Session::new(tx, token, (width as u32, height as u32));
        runtime.spawn(serve_cable(listener, session.clone()));
        ENGINE
            .set(Engine {
                wifi: Mutex::new(WifiServer::new(session.clone(), port)),
                session,
                events: Mutex::new(rx),
                text: Mutex::default(),
                runtime,
            })
            .map_err(|_| "engine already started".into())
    })();
    if let Err(e) = result {
        let _ = env.throw_new("java/io/IOException", e.to_string());
    }
}

/// Returns true when the encoder should produce a keyframe.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_pushVideo(
    env: JNIEnv,
    _: JClass,
    buffer: JByteBuffer,
    offset: jint,
    size: jint,
    flags: jint,
    pts_us: jlong,
) -> jboolean {
    // SAFETY: MediaCodec keeps the buffer valid until the caller releases it after this call returns.
    let (Some(engine), Some(data)) = (ENGINE.get(), unsafe { slice(&env, &buffer, offset, size) })
    else {
        return 0;
    };
    if flags & BUFFER_FLAG_CODEC_CONFIG != 0 {
        engine.session.hub().set_parameter_sets(data);
        return 0;
    }
    engine
        .session
        .hub()
        .push(data, flags & BUFFER_FLAG_KEY_FRAME != 0, pts_us as u64)
        .into()
}

/// One Opus packet in a direct buffer.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_pushSound(
    env: JNIEnv,
    _: JClass,
    buffer: JByteBuffer,
    offset: jint,
    size: jint,
    pts_us: jlong,
) {
    // SAFETY: see `pushVideo`; the same rules hold for this call.
    if let (Some(engine), Some(data)) =
        (ENGINE.get(), unsafe { slice(&env, &buffer, offset, size) })
    {
        engine.session.hub().push_sound(data, pts_us as u64);
    }
}

/// Part of a direct buffer, or `None` if the range lies outside it.
///
/// # Safety
/// The buffer must stay valid and unchanged for as long as the result is used. MediaCodec
/// guarantees that until the caller releases the buffer, which it does after our call returns.
unsafe fn slice<'a>(
    env: &JNIEnv,
    buffer: &JByteBuffer,
    offset: jint,
    size: jint,
) -> Option<&'a [u8]> {
    let base = env.get_direct_buffer_address(buffer).ok()?;
    let capacity = env.get_direct_buffer_capacity(buffer).ok()?;
    let (offset, size) = (usize::try_from(offset).ok()?, usize::try_from(size).ok()?);
    let inside = offset.checked_add(size).is_some_and(|end| end <= capacity);
    // SAFETY: the range was just checked; validity is the caller's promise.
    inside.then(|| unsafe { std::slice::from_raw_parts(base.add(offset), size) })
}

/// Blocks for the next event and writes it to `out` (at least 5 ints). Returns false when closed.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_nextEvent(
    env: JNIEnv,
    _: JClass,
    out: JIntArray,
) -> jboolean {
    let Some(engine) = ENGINE.get() else { return 0 };
    let Ok(event) = engine.events.lock().unwrap().recv() else {
        return 0;
    };
    let values: [jint; 5] = match event {
        Event::Pointer {
            action,
            buttons,
            x,
            y,
        } => [1, action as jint, buttons.into(), x.into(), y.into()],
        Event::Scroll { x, y, dx, dy } => [2, x.into(), y.into(), dx.into(), dy.into()],
        Event::Key {
            down,
            modifiers,
            keycode,
        } => [3, down.into(), modifiers.into(), keycode, 0],
        Event::KeyframeNeeded => [4, 0, 0, 0, 0],
        Event::ReceiverLeft => [5, 0, 0, 0, 0],
        Event::Receivers(count) => [6, count as jint, 0, 0, 0],
        Event::ApprovalNeeded { id, code } => [7, id as jint, code as jint, 0, 0],
        Event::ApprovalClosed { id } => [8, id as jint, 0, 0, 0],
        Event::Bitrate(bits) => [9, bits as jint, 0, 0, 0],
        Event::Text(text) => {
            *engine.text.lock().unwrap() = text;
            [10, 0, 0, 0, 0]
        }
    };
    env.set_int_array_region(&out, 0, &values).is_ok().into()
}

/// The text of the event that `nextEvent` just returned.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_text(
    env: JNIEnv,
    _: JClass,
) -> jstring {
    let text = ENGINE.get().map_or_else(String::new, |engine| {
        std::mem::take(&mut *engine.text.lock().unwrap())
    });
    env.new_string(text)
        .map_or(std::ptr::null_mut(), |s| s.into_raw())
}

/// Serves exactly these comma-separated networks, like `192.168.1.5%wlan0`. Returns the addresses
/// that work, comma-separated.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_setWifiNetworks(
    mut env: JNIEnv,
    _: JClass,
    networks: JString,
) -> jstring {
    let wanted: String = env
        .get_string(&networks)
        .map(Into::into)
        .unwrap_or_default();
    let wanted: Vec<_> = wanted.split(',').filter_map(|a| a.parse().ok()).collect();
    let working = ENGINE.get().map_or_else(Vec::new, |engine| {
        let mut wifi = engine.wifi.lock().unwrap();
        engine.runtime.block_on(wifi.set_networks(&wanted))
    });
    let working: Vec<_> = working.iter().map(ToString::to_string).collect();
    env.new_string(working.join(","))
        .map_or(std::ptr::null_mut(), |s| s.into_raw())
}

/// The user's answer to an approval request.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_helper_Engine_decide(
    _: JNIEnv,
    _: JClass,
    id: jint,
    allow: jboolean,
) {
    if let Some(engine) = ENGINE.get() {
        engine.session.decide(id as u32, allow != 0);
    }
}
