# Security Policy

## Supported Versions

Security fixes are applied to the latest minor release on the default branch.

| Version | Supported |
| :--- | :--- |
| `1.2.x` (latest) | Yes |
| `< 1.2` | No |

## Threat Model & Attack Surface

ShrinkLab operates 100% offline and requests no network permissions. Its primary security boundary is **untrusted local media inputs** passed from Android's Photo Picker or `ContentResolver` into:

1. Kotlin/Android binary header inspection (`ImageFormatDetector`, `ImageMetadataInspector`, `ExifInterface`, `BitmapFactory`).
2. Native C/C++ JNI bindings (`app/src/main/cpp/shrinklab_codecs.cpp`) wrapping **MozJPEG v4.1.5** and **libwebp v1.6.0**.
3. Native Rust JNI bindings (`native/oxipng_jni/src/lib.rs`) wrapping **OxiPNG v10.2.1**.
4. Local file persistence (`MediaStore`, legacy API 24–28 file writes, and `FileProvider` sharing).

Key safeguards include:
- Streaming 100 MB input size caps on URI import, file resolution, and native codec entry points.
- Dimension and pixel-budget validation prior to decoding and native buffer allocation.
- Filename sanitization and canonical path containment on gallery saves.
- `android:allowBackup="false"`, explicit backup/data-extraction exclusions, and `FileProvider` restricted to verified compressed outputs.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for suspected security vulnerabilities (especially native memory safety bugs, crashes on crafted image files, or file/permission bypasses).

Instead, please report them privately using one of the following channels:

1. **GitHub Security Advisories** (preferred): Open a private vulnerability report via the repository's **Security → Advisories → Report a vulnerability** tab.
2. **Direct Maintainer Contact**: If GitHub Private Vulnerability Reporting is unavailable on a fork, contact the repository maintainer privately with the details below.

### What to Include

- Affected ShrinkLab version, Android API level, and device ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- Clear reproduction steps and, if applicable, a minimal proof-of-concept image or logcat stack trace.
- Potential impact (e.g., native crash/memory corruption, path traversal, metadata leak, DoS).

### Response Expectations

- Acknowledgement of receipt within **72 hours**.
- Initial triage and severity assessment within **7 days**.
- Coordinated disclosure once a fix is verified and released.
