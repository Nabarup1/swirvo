//! JNI glue for `app.swirvo.core.Native`:
//!
//! - `static native byte[] call(byte[] request)`: a JSON request for [`crate::api::handle`].
//! - `static byte[] ocr(ByteBuffer rgba, int width, int height)`: Kotlin's side, called by
//!   the engine whenever it needs text read from a picture. It returns JSON lines:
//!   `[{"w": [{"t": "word", "x": 0, "y": 0, "w": 0, "h": 0}, …]}, …]` in the picture's pixels.

use std::ffi::c_void;
use std::sync::{Mutex, OnceLock};

use jni_sys::{
    JNI_OK, JNI_VERSION_1_6, JNIEnv, JavaVM, jbyte, jbyteArray, jclass, jint, jlong, jmethodID,
    jsize, jvalue,
};
use serde_json::Value;
use swirvo_core::EngineError;
use swirvo_engines::ocr::{Line, Word};

/// What the OCR callback needs, captured while the library loads: only then does
/// `FindClass` see the app's own classes.
struct Bridge {
    vm: *mut JavaVM,
    class: jclass,
    ocr: jmethodID,
}

// SAFETY: a JavaVM pointer, a global class reference and a method id are valid on every
// thread for the life of the process.
unsafe impl Send for Bridge {}
// SAFETY: as above; nothing in it is mutated after loading.
unsafe impl Sync for Bridge {}

static BRIDGE: OnceLock<Bridge> = OnceLock::new();

/// Runs when Kotlin calls `System.loadLibrary("swirvo")`.
///
/// # Safety
/// Called by the JVM with a valid `JavaVM`.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn JNI_OnLoad(vm: *mut JavaVM, _reserved: *mut c_void) -> jint {
    // SAFETY: the JVM passes a valid VM; every result below is checked before use.
    unsafe {
        let mut env: *mut c_void = std::ptr::null_mut();
        if ((**vm).v1_4.GetEnv)(vm, &mut env, JNI_VERSION_1_6) != JNI_OK {
            return JNI_VERSION_1_6;
        }
        let env = env.cast::<JNIEnv>();
        let local = ((**env).v1_6.FindClass)(env, c"app/swirvo/core/Native".as_ptr());
        if local.is_null() {
            clear_exception(env);
            return JNI_VERSION_1_6;
        }
        let class = ((**env).v1_6.NewGlobalRef)(env, local);
        ((**env).v1_6.DeleteLocalRef)(env, local);
        let ocr = ((**env).v1_6.GetStaticMethodID)(
            env,
            class,
            c"ocr".as_ptr(),
            c"(Ljava/nio/ByteBuffer;II)[B".as_ptr(),
        );
        if ocr.is_null() {
            clear_exception(env);
            return JNI_VERSION_1_6;
        }
        if BRIDGE.set(Bridge { vm, class, ocr }).is_ok() {
            swirvo_engines::ocr::set_recognizer(Box::new(recognize));
        }
    }
    JNI_VERSION_1_6
}

/// `Native.call(byte[]) → byte[]`.
///
/// # Safety
/// Called by the JVM with a valid `env` and a `byte[]` (or null).
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_app_swirvo_core_Native_call(
    env: *mut JNIEnv,
    _class: jclass,
    request: jbyteArray,
) -> jbyteArray {
    // SAFETY: valid env and array from the JVM.
    unsafe {
        let req = read_bytes(env, request);
        let reply = crate::api::handle(&req);
        new_bytes(env, &reply)
    }
}

/// # Safety
/// `env` is valid on this thread.
unsafe fn clear_exception(env: *mut JNIEnv) {
    // SAFETY: valid env.
    unsafe {
        if ((**env).v1_6.ExceptionCheck)(env) {
            ((**env).v1_6.ExceptionClear)(env);
        }
    }
}

/// # Safety
/// `env` is valid on this thread and `arr` is a `byte[]` or null.
unsafe fn read_bytes(env: *mut JNIEnv, arr: jbyteArray) -> Vec<u8> {
    if arr.is_null() {
        return Vec::new();
    }
    // SAFETY: valid env and array; the buffer is exactly the array's length.
    unsafe {
        let n = ((**env).v1_6.GetArrayLength)(env, arr).max(0);
        let mut buf = vec![0u8; n as usize];
        ((**env).v1_6.GetByteArrayRegion)(env, arr, 0, n, buf.as_mut_ptr().cast::<jbyte>());
        buf
    }
}

/// # Safety
/// `env` is valid on this thread.
unsafe fn new_bytes(env: *mut JNIEnv, data: &[u8]) -> jbyteArray {
    let Ok(n) = jsize::try_from(data.len()) else {
        return std::ptr::null_mut();
    };
    // SAFETY: valid env; the region written is the array's full length.
    unsafe {
        let arr = ((**env).v1_6.NewByteArray)(env, n);
        if !arr.is_null() {
            ((**env).v1_6.SetByteArrayRegion)(env, arr, 0, n, data.as_ptr().cast::<jbyte>());
        }
        arr
    }
}

/// The engine's recognizer on Android: hand the picture to Kotlin (ML Kit), one at a time
/// so a big document never holds several full pages in memory.
fn recognize(img: &image::RgbaImage) -> Result<Vec<Line>, EngineError> {
    static ONE_AT_A_TIME: Mutex<()> = Mutex::new(());
    let _one = ONE_AT_A_TIME.lock().unwrap_or_else(|p| p.into_inner());
    let b = BRIDGE
        .get()
        .ok_or_else(|| EngineError::Invalid("text recognition isn't ready".into()))?;
    let (w, h) = img.dimensions();
    let (Ok(w), Ok(h), Ok(len)) = (
        jint::try_from(w),
        jint::try_from(h),
        jlong::try_from(img.as_raw().len()),
    ) else {
        return Err(EngineError::Invalid(
            "the picture is too big to read".into(),
        ));
    };
    // SAFETY: the VM, class and method come from JNI_OnLoad. The direct buffer points at
    // `img`, which outlives the call; Kotlin only reads it. A thread attached here is
    // detached again before returning, as Android requires.
    let json = unsafe {
        let vm = b.vm;
        let mut env: *mut c_void = std::ptr::null_mut();
        let attached_here = if ((**vm).v1_4.GetEnv)(vm, &mut env, JNI_VERSION_1_6) == JNI_OK {
            false
        } else if ((**vm).v1_4.AttachCurrentThreadAsDaemon)(vm, &mut env, std::ptr::null_mut())
            == JNI_OK
        {
            true
        } else {
            return Err(EngineError::Invalid("can't reach text recognition".into()));
        };
        let env = env.cast::<JNIEnv>();
        let buf =
            ((**env).v1_6.NewDirectByteBuffer)(env, img.as_ptr().cast_mut().cast::<c_void>(), len);
        let mut out_bytes = None;
        if buf.is_null() {
            clear_exception(env);
        } else {
            let args = [jvalue { l: buf }, jvalue { i: w }, jvalue { i: h }];
            let out = ((**env).v1_6.CallStaticObjectMethodA)(env, b.class, b.ocr, args.as_ptr());
            if ((**env).v1_6.ExceptionCheck)(env) {
                ((**env).v1_6.ExceptionClear)(env);
            } else if !out.is_null() {
                out_bytes = Some(read_bytes(env, out));
            }
            if !out.is_null() {
                ((**env).v1_6.DeleteLocalRef)(env, out);
            }
            ((**env).v1_6.DeleteLocalRef)(env, buf);
        }
        if attached_here {
            ((**vm).v1_4.DetachCurrentThread)(vm);
        }
        out_bytes
    };
    let json = json.ok_or_else(|| EngineError::Invalid("text recognition failed".into()))?;
    parse_lines(&json)
}

/// Kotlin's JSON lines → the engine's lines.
fn parse_lines(json: &[u8]) -> Result<Vec<Line>, EngineError> {
    let v: Value = serde_json::from_slice(json)
        .map_err(|e| EngineError::Invalid(format!("text recognition: {e}")))?;
    let num = |w: &Value, k: &str| w.get(k).and_then(Value::as_f64).unwrap_or(0.0) as f32;
    let lines = v.as_array().map(Vec::as_slice).unwrap_or_default();
    Ok(lines
        .iter()
        .map(|l| Line {
            words: l
                .get("w")
                .and_then(Value::as_array)
                .map(Vec::as_slice)
                .unwrap_or_default()
                .iter()
                .filter_map(|w| {
                    let text = w.get("t")?.as_str()?.trim();
                    (!text.is_empty()).then(|| Word {
                        text: text.to_string(),
                        x: num(w, "x"),
                        y: num(w, "y"),
                        w: num(w, "w"),
                        h: num(w, "h"),
                    })
                })
                .collect(),
        })
        .filter(|l: &Line| !l.words.is_empty())
        .collect())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_kotlins_lines() {
        let json = br#"[{"w":[{"t":"Hello","x":10,"y":20,"w":50,"h":12},{"t":"world","x":64,"y":20,"w":48,"h":12}]},{"w":[{"t":"  "}]},{"w":[]}]"#;
        let lines = parse_lines(json).expect("parses");
        assert_eq!(lines.len(), 1);
        assert_eq!(lines[0].words.len(), 2);
        assert_eq!(lines[0].words[1].text, "world");
        assert_eq!(lines[0].words[1].x, 64.0);
        assert!(parse_lines(b"{oops").is_err());
    }
}
