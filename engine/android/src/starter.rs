//! `com.xploitwizer.deskwizer.start.DebuggingClient`

use deskwizer_starter::Failure;
use jni::{
    JNIEnv,
    objects::{JClass, JString},
    sys::{jint, jstring},
};
use std::path::PathBuf;

fn throw(env: &mut JNIEnv, failure: Failure) {
    let (class, message) = match failure {
        Failure::WrongCode => (
            "com/xploitwizer/deskwizer/start/WrongCodeException",
            String::new(),
        ),
        Failure::NotPaired => (
            "com/xploitwizer/deskwizer/start/NotPairedException",
            String::new(),
        ),
        Failure::Unreachable => ("java/net/ConnectException", String::new()),
        Failure::Other(message) => ("java/io/IOException", message),
    };
    let _ = env.throw_new(class, message);
}

fn arguments(
    env: &mut JNIEnv,
    key_file: &JString,
    port: jint,
    text: &JString,
) -> Result<(PathBuf, u16, String), Failure> {
    let mut get = |s: &JString| {
        env.get_string(s)
            .map(String::from)
            .map_err(|e| Failure::Other(e.to_string()))
    };
    let port = u16::try_from(port).map_err(|e| Failure::Other(e.to_string()))?;
    Ok((get(key_file)?.into(), port, get(text)?))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_start_DebuggingClient_pair(
    mut env: JNIEnv,
    _: JClass,
    key_file: JString,
    port: jint,
    code: JString,
) {
    let result = arguments(&mut env, &key_file, port, &code)
        .and_then(|(key, port, code)| deskwizer_starter::pair(&key, port, &code));
    if let Err(failure) = result {
        throw(&mut env, failure);
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_xploitwizer_deskwizer_start_DebuggingClient_run(
    mut env: JNIEnv,
    _: JClass,
    key_file: JString,
    port: jint,
    command: JString,
) -> jstring {
    let result = arguments(&mut env, &key_file, port, &command)
        .and_then(|(key, port, command)| deskwizer_starter::run(&key, port, &command));
    match result {
        Ok(output) => env
            .new_string(output)
            .map_or(std::ptr::null_mut(), |s| s.into_raw()),
        Err(failure) => {
            throw(&mut env, failure);
            std::ptr::null_mut()
        }
    }
}
