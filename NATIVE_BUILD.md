# ShrinkLab Native Compression Engine — Build & Integration Guide

ShrinkLab compiles and ships three dedicated open-source native image codecs directly inside the Android APK/AAB (no external CLI binaries, no root access, 100% offline):

| Format | Native Engine | Pinned Version | Native Shared Library | Build Toolchain |
| :--- | :--- | :--- | :--- | :--- |
| **JPEG / JPG** | **MozJPEG** | `v4.1.5` | `libshrinklab_codecs.so` | Android NDK + CMake |
| **PNG** | **OxiPNG** | `v10.2.1` | `liboxipng_jni.so` | Rust (`cargo`) + Android NDK |
| **WebP (static)** | **libwebp** | `v1.6.0` | `libshrinklab_codecs.so` | Android NDK + CMake |

Supported Android ABIs: **`arm64-v8a`**, **`armeabi-v7a`**, **`x86_64`** (all stripped and 16 KB ELF page-aligned for Android 15+ devices).

Prebuilt shared libraries are bundled in `app/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/` so standard Gradle builds succeed without requiring CMake or Rust on the host machine.

---

## 1. Required Toolchain Versions (When Rebuilding Native Libraries)

- **Android Gradle Plugin**: `9.1.1`
- **Gradle**: `9.3.1`
- **Kotlin**: `2.4.21`
- **Android SDK**: `compileSdk 36.1`, `targetSdk 36`, `minSdk 24`
- **Android NDK**: `27.3.13750724` (r27d LTS)
- **CMake**: `3.31.6`
- **Rust**: `stable` (`rustc >= 1.85`) with targets:
  - `aarch64-linux-android`
  - `armv7-linux-androideabi`
  - `x86_64-linux-android`
- **Optional (for `x86_64` MozJPEG SIMD)**: `nasm` (if unavailable, `CMakeLists.txt` cleanly falls back to scalar C on `x86_64` while keeping NEON SIMD active on `arm64-v8a` and `armeabi-v7a`).

---

## 2. Reproducible Setup & Build Steps

### Step 1: Install NDK, CMake, and Rust Targets

```bash
sdkmanager "ndk;27.3.13750724" "cmake;3.31.6"
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
```

### Step 2: Verify or Fetch Pinned Native C/C++ Sources

Upstream sources are vendored under `app/src/main/cpp/third_party/{mozjpeg,libwebp}`. If rebuilding from a clean checkout without vendored sources:

```bash
mkdir -p app/src/main/cpp/third_party
curl -fsSL https://github.com/mozilla/mozjpeg/archive/refs/tags/v4.1.5.tar.gz \
  | tar -xz -C app/src/main/cpp/third_party
mv app/src/main/cpp/third_party/mozjpeg-4.1.5 app/src/main/cpp/third_party/mozjpeg

curl -fsSL https://github.com/webmproject/libwebp/archive/refs/tags/v1.6.0.tar.gz \
  | tar -xz -C app/src/main/cpp/third_party
mv app/src/main/cpp/third_party/libwebp-1.6.0 app/src/main/cpp/third_party/libwebp
```

### Step 3: Build OxiPNG (`liboxipng_jni.so`) for All 3 ABIs

```bash
bash scripts/build_oxipng.sh
```

This compiles `native/oxipng_jni` and installs stripped, 16 KB-aligned shared libraries into:
- `app/src/main/jniLibs/arm64-v8a/liboxipng_jni.so`
- `app/src/main/jniLibs/armeabi-v7a/liboxipng_jni.so`
- `app/src/main/jniLibs/x86_64/liboxipng_jni.so`

### Step 4: Build MozJPEG + libwebp (`libshrinklab_codecs.so`) for All 3 ABIs

```bash
bash scripts/build_codecs.sh
```

This compiles `app/src/main/cpp/CMakeLists.txt` in an isolated temporary directory, strips the output binaries, verifies 16 KB (`0x4000`) ELF `LOAD` alignment and exported JNI symbols, and installs them into:
- `app/src/main/jniLibs/arm64-v8a/libshrinklab_codecs.so`
- `app/src/main/jniLibs/armeabi-v7a/libshrinklab_codecs.so`
- `app/src/main/jniLibs/x86_64/libshrinklab_codecs.so`

### Step 5: Build the Android APK

```bash
gradle :app:assembleDebug
```

*(For release builds with R8 minification and resource shrinking, configure signing environment variables `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` and run `gradle :app:assembleRelease`.)*

---

## 3. Running Tests

### JVM & Robolectric Tests (Metadata Inspection, Downsampling, EXIF, Target Size, Path Traversal, Batch Pipeline)

```bash
gradle :app:testDebugUnitTest
```

### Android Lint

```bash
gradle :app:lintDebug
```

### On-Device / Emulator Instrumented JNI Tests (Real MozJPEG, OxiPNG, libwebp Bitstreams)

Because headless container environments do not include an Android Emulator or ADB runtime, execute the instrumented JNI test suite on a physical Android device or Android Studio emulator:

```bash
gradle :app:connectedDebugAndroidTest
```

This runs `NativeCompressionEngineInstrumentedTest`, which verifies:
1. Both `libshrinklab_codecs.so` and `liboxipng_jni.so` load cleanly via JNI.
2. MozJPEG lossy compression shrinks JPEG outputs and lossless Huffman transcoding succeeds.
3. OxiPNG preserves exact RGBA pixel & alpha values losslessly without palette quantization.
4. libwebp encodes static and alpha WebP outputs natively.
