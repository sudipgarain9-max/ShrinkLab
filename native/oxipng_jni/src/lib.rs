use jni::objects::{JByteArray, JClass};
use jni::sys::{jboolean, jint, jstring, JNI_TRUE};
use jni::JNIEnv;
use oxipng::{Deflater, Options, StripChunks, ZopfliOptions};

/// Losslessly optimizes PNG image bytes using OxiPNG.
///
/// Guarantees:
/// - Exact pixel values and alpha transparency are preserved (no lossy palette quantization).
/// - `optimize_alpha` is kept `false` so RGBA channels remain strictly identical.
/// - Only lossless PNG filtering and DEFLATE / Zopfli compression are applied.
#[no_mangle]
pub extern "system" fn Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeOptimizePng<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JByteArray<'local>,
    optimization_level: jint,
    strip_metadata: jboolean,
    use_zopfli: jboolean,
) -> JByteArray<'local> {
    const MAX_PNG_INPUT_BYTES: usize = 100 * 1024 * 1024;

    if input.is_null() {
        let _ = env.throw_new("java/lang/IllegalArgumentException", "PNG input array is null");
        return JByteArray::default();
    }

    let input_len = match env.get_array_length(&input) {
        Ok(len) if len > 0 && (len as usize) <= MAX_PNG_INPUT_BYTES => len as usize,
        Ok(len) if len <= 0 => {
            let _ = env.throw_new("java/lang/IllegalArgumentException", "PNG input bytes are empty");
            return JByteArray::default();
        }
        Ok(_) => {
            let _ = env.throw_new(
                "java/lang/IllegalArgumentException",
                "PNG input exceeds maximum 100 MB limit",
            );
            return JByteArray::default();
        }
        Err(err) => {
            let _ = env.throw_new(
                "java/lang/IllegalArgumentException",
                format!("Failed to inspect PNG input length: {err}"),
            );
            return JByteArray::default();
        }
    };

    let input_bytes = match env.convert_byte_array(&input) {
        Ok(bytes) if bytes.len() == input_len => bytes,
        Ok(bytes) => bytes,
        Err(err) => {
            let _ = env.throw_new(
                "java/lang/IllegalArgumentException",
                format!("Failed to read PNG input bytes: {err}"),
            );
            return JByteArray::default();
        }
    };

    let level = optimization_level.clamp(0, 6) as u8;
    let mut options = Options::from_preset(level);

    // Strictly lossless preservation of exact RGBA pixels and alpha channel.
    // Never introduce lossy palette quantization or alpha-channel RGB zeroing.
    options.optimize_alpha = false;
    options.force = true;

    // Strip non-essential ancillary metadata chunks only when requested;
    // StripChunks::Safe always keeps color profile (iCCP, sRGB, gAMA, cHRM) and transparency (tRNS).
    options.strip = if strip_metadata == JNI_TRUE {
        StripChunks::Safe
    } else {
        StripChunks::None
    };

    if use_zopfli == JNI_TRUE && level >= 5 {
        options.deflater = Deflater::Zopfli(ZopfliOptions::default());
    }

    match oxipng::optimize_from_memory(&input_bytes, &options) {
        Ok(optimized) => match env.byte_array_from_slice(&optimized) {
            Ok(out_array) => out_array,
            Err(err) => {
                let _ = env.throw_new(
                    "java/lang/RuntimeException",
                    format!("Failed to allocate JNI output byte array: {err}"),
                );
                JByteArray::default()
            }
        },
        Err(err) => {
            let _ = env.throw_new(
                "java/lang/IllegalStateException",
                format!("OxiPNG optimization failed: {err}"),
            );
            JByteArray::default()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_domain_engine_nativecodec_NativeCodecBridge_nativeOxiPngVersion<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    match env.new_string("OxiPNG 10.2.1") {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}
