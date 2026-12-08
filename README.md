# ShrinkLab

**ShrinkLab** is an open-source, 100% offline Android image compression application built with Kotlin, Jetpack Compose (Material 3), and native C/C++/Rust image codecs.

It compresses JPEG, PNG, and static WebP photos directly on-device with fine-grained quality, exact target file-size budgets (KB/MB), metadata/EXIF privacy controls, and bounded concurrent batch processing—without uploading user images to any server.

---

## Features

- **Native Multi-Format Compression Engine**
  - **JPEG / JPG** — **MozJPEG v4.1.5** (`libshrinklab_codecs.so`) with trellis quantization, progressive scan optimization, scanline-streamed RGBA-to-RGB conversion, and lossless DCT Huffman transcoding.
  - **PNG** — **OxiPNG v10.2.1** (`liboxipng_jni.so`) for strictly lossless PNG optimization (preserving exact RGBA pixel & alpha values without lossy palette quantization).
  - **WebP (Static)** — **libwebp v1.6.0** (`libshrinklab_codecs.so`) for static lossy and lossless WebP encoding with direct-to-disk streaming output.
- **Compression Modes**
  - **Smart Auto**, **High Quality**, **Balanced**, **Maximum Compression**, **Custom Quality**, and **Exact Target Size** (KB/MB binary search with optional dimension scaling and oversize protection).
- **Memory-Efficient Pipeline**
  - Metadata-first inspection (`inJustDecodeBounds`, binary header magic detection, EXIF orientation parsing) before decoding pixels.
  - Downsampled decoding (`inSampleSize`) and single-pass EXIF orientation normalization to avoid OOM crashes on high-megapixel photos.
  - Disk-backed temporary outputs with immediate work-file cleanup and 100 MB input stream size guards.
- **EXIF & Privacy Controls**
  - Choose between **Strip All**, **Strip Sensitive** (GPS, camera make/model), or **Preserve Metadata**, plus per-photo metadata inspection/editing.
  - Offline-first by design: no `INTERNET` permission, `allowBackup="false"`, and `FileProvider` restricted strictly to compressed output files.
- **Batch Processing & History**
  - Bounded concurrent batch compression with per-item progress, isolated error handling, and one-tap save/share.

---

## Supported Platforms & ABIs

- **Minimum Android Version**: Android 7.0 Nougat (`minSdk 24`)
- **Target / Compile SDK**: Android 16 (`targetSdk 36`, `compileSdk 36.1`)
- **Native ABIs**: `arm64-v8a`, `armeabi-v7a`, `x86_64` (stripped and 16 KB ELF page-aligned for Android 15+)

### Storage & Permissions Model

- **Android 10+ (API 29–36)**: **Zero storage permissions required.** Uses the Android Photo Picker (`PickVisualMedia`) for input selection and Scoped Storage `MediaStore` (`Pictures/ShrinkLab`) for saving compressed images.
- **Android 7–9 (API 24–28)**: Requests `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) at runtime only when saving compressed outputs to `Pictures/ShrinkLab`.

---

## Requirements & Setup

- **JDK**: 17 or 21 (bytecode targets Java 11)
- **Android SDK**: Platform `android-36` / `36.1` and Build Tools `36.0.0`
- **Gradle**: `9.3.1` (AGP `9.1.1`, Kotlin `2.4.21`)
- **Optional (only if rebuilding native `.so` libraries)**: Android NDK `27.3.13750724`, CMake `3.31.6`, and Rust stable (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`).

### Build & Run

Prebuilt native shared libraries are included in `app/src/main/jniLibs/`, so you can build the Android app immediately without installing CMake or Rust:

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run JVM & Robolectric unit tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug
```

> **Note:** For release builds (`:app:assembleRelease`, with R8 minification and resource shrinking enabled), provide your release signing credentials via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`). Never commit `.jks` / `.keystore` files or `.env` secrets to Git.

### GitHub Actions CI & Tagged Releases

- **CI Debug APK (`.github/workflows/android-ci.yml`)**: Runs automatically on pushes/PRs to `main` and manually via **Actions → Android CI → Run workflow**. Rebuilds all native codecs (`arm64-v8a`, `armeabi-v7a`, `x86_64`), verifies 16 KB ELF alignment, runs `:app:assembleDebug`, `:app:testDebugUnitTest`, and `:app:lintDebug`, and uploads the universal Debug APK (`ShrinkLab-debug-apk-run<run>-<sha>`) for 14 days. Requires no repository secrets.
- **Tagged Release APK (`.github/workflows/release.yml`)**: Runs when pushing a version tag (`v*.*.*`) or manually via **Actions → Release APK → Run workflow**. Because `app/build.gradle.kts` requires a release keystore with key alias `upload`, configure these repository secrets under **Settings → Secrets and variables → Actions** before creating a release:
  - `RELEASE_KEYSTORE_BASE64`: Base64-encoded JKS/PKCS12 keystore containing key alias `upload` (e.g. `base64 -w 0 my-upload-key.jks`)
  - `RELEASE_STORE_PASSWORD`: Keystore password
  - `RELEASE_KEY_PASSWORD`: Private key password for alias `upload` (not the alias name itself; for PKCS12 keystores this must match `RELEASE_STORE_PASSWORD`, or you may omit this secret to reuse `RELEASE_STORE_PASSWORD`)

### Rebuilding Native Codecs

See [`NATIVE_BUILD.md`](NATIVE_BUILD.md) for complete instructions to reproducibly rebuild `libshrinklab_codecs.so` (`scripts/build_codecs.sh`) and `liboxipng_jni.so` (`scripts/build_oxipng.sh`) from pinned upstream sources.

---

## Known Limitations

- **Animated WebP / GIF**: Animated WebP inputs are explicitly detected and rejected during header inspection rather than flattened silently; only static JPEG, PNG, and WebP images are compressed.
- **On-Device JNI Testing**: Local JVM/Robolectric tests validate format detection, EXIF policies, downsampling, path sanitization, and pipeline orchestration using deterministic codec doubles. Real native `.so` bitstream tests (`NativeCompressionEngineInstrumentedTest`) must be run on a physical Android device or emulator via `./gradlew :app:connectedDebugAndroidTest`.
- **Android Package / Namespace**: The internal Kotlin namespace remains `com.example` (matching JNI symbol bindings) while the default `applicationId` is configured in `app/build.gradle.kts`. If you fork or publish to Google Play, update `applicationId` to your own reverse-domain identifier.
- **Input Size Cap**: Individual imported files are capped at 100 MB to prevent cache exhaustion and out-of-memory failures on mobile devices.

---

## Security & Privacy

ShrinkLab runs 100% offline with no network permissions or telemetry. Please review [`SECURITY.md`](SECURITY.md) for our threat model and instructions on reporting security vulnerabilities.

---

## Contributing

Contributions are welcome! Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request.

---

## License

ShrinkLab is licensed under the **MIT License** — see [`LICENSE`](LICENSE) for details.

Third-party native codec licenses (MozJPEG, OxiPNG + Rust transitive crates, libwebp) and AndroidX/Kotlin notices are documented in [`THIRD_PARTY_LICENSES`](THIRD_PARTY_LICENSES).
