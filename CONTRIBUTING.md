# Contributing to ShrinkLab

Thank you for your interest in contributing to ShrinkLab!

## Getting Started

1. Fork the repository and create a feature or bugfix branch from `main`.
2. Ensure you have JDK 17+ and Android SDK Platform 36 installed.
3. Build and run the local test suite before making changes:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

## Code Style & Architecture Guidelines

- **Kotlin & Jetpack Compose**: Follow Clean Architecture / MVVM (`ui` → `domain` → `data`). Keep screens stateless where possible and manage UI state with `ViewModel` and `StateFlow`.
- **Material Design 3**: Use `MaterialTheme.colorScheme` and centralized theme definitions rather than hardcoded colors. Keep interactive touch targets at least `48.dp` and provide accessibility `contentDescription` values.
- **Memory & Storage Safety**:
  - Never decode full-resolution bitmaps merely to read dimensions or EXIF metadata.
  - Bound all untrusted input streams and pixel buffers, and clean up temporary work files in `finally` blocks.
  - Do not request broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`). Use Android Photo Picker (`PickVisualMedia`) and Scoped Storage `MediaStore` on API 29+.
- **Offline Privacy**: ShrinkLab must remain 100% offline. Do not introduce analytics SDKs, ad networks, or unnecessary `INTERNET` permissions.

## Modifying Native Codecs (C/C++ or Rust)

If your change touches `app/src/main/cpp/` or `native/oxipng_jni/`:

1. Follow [`NATIVE_BUILD.md`](NATIVE_BUILD.md) to rebuild all three supported ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) with 16 KB ELF alignment:
   - `bash scripts/build_codecs.sh` for MozJPEG + libwebp (`libshrinklab_codecs.so`).
   - `bash scripts/build_oxipng.sh` for OxiPNG (`liboxipng_jni.so`).
2. Verify all native libraries remain stripped and have permissive open-source licenses documented in `THIRD_PARTY_LICENSES`.
3. Run `./gradlew :app:connectedDebugAndroidTest` on a physical Android device or emulator to verify real JNI bitstream encoding.

## Pull Request Checklist

- [ ] `./gradlew :app:assembleDebug` succeeds cleanly.
- [ ] `./gradlew :app:lintDebug` reports **0 errors**.
- [ ] `./gradlew :app:testDebugUnitTest` passes with new tests covering your changes.
- [ ] No private screenshots, crash logs, keystores, `.env` secrets, or prebuilt `.apk`/`.aab` files are included in the diff.
- [ ] Documentation (`README.md`, `NATIVE_BUILD.md`, `THIRD_PARTY_LICENSES`) is updated if behavior, versions, or dependencies changed.
