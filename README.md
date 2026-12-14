<p align="center">
  <img src="app/src/main/res/drawable/shrinklab_icon_fg.png" alt="ShrinkLab App Icon" width="96" />
</p>

<h1 align="center">ShrinkLab</h1>

<p align="center">
  <strong>Offline-first Android image compressor powered by MozJPEG, OxiPNG, and libwebp.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%207.0%E2%80%9316-3DDC84?logo=android&logoColor=white" alt="Platform Android 7.0 to 16" />
  <img src="https://img.shields.io/badge/Min%20SDK-24-informational" alt="Min SDK 24" />
  <img src="https://img.shields.io/badge/Target%20SDK-36-informational" alt="Target SDK 36" />
  <img src="https://img.shields.io/badge/Codecs-MozJPEG%20%C2%B7%20OxiPNG%20%C2%B7%20libwebp-0A66C2" alt="Native Codecs" />
  <img src="https://img.shields.io/badge/Architecture-100%25%20Offline-2E7D32" alt="100% Offline" />
  <img src="https://img.shields.io/badge/ABIs-arm64--v8a%20%C2%B7%20armeabi--v7a%20%C2%B7%20x86__64-5C6BC0" alt="Supported ABIs" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT" /></a>
</p>

<p align="center">
  <a href="#overview--value-proposition">Overview</a> •
  <a href="#key-features">Features</a> •
  <a href="#native-compression-engines">Native Engines</a> •
  <a href="#architecture--module-overview">Architecture</a> •
  <a href="#user-guide">User Guide</a> •
  <a href="#local-build-instructions">Build</a> •
  <a href="#github-actions-cicd--release-automation">CI/CD</a> •
  <a href="#license--third-party-notices">License</a>
</p>

---

## Overview & Value Proposition

**ShrinkLab** is an open-source, 100% offline Android image compression application written in Kotlin with Jetpack Compose (Material 3) and native C++20 / Rust compression engines.

- **For Android users:** ShrinkLab makes it effortless to hit strict file-size limits on web forms, visa applications, email attachments, and messaging apps—offering real-time before/after comparisons, exact KB/MB target budgets, EXIF/GPS stripping, and batch processing without ever uploading photos to a cloud server.
- **For Android developers:** ShrinkLab demonstrates a memory-bounded, disk-backed image pipeline combining Android's modern Photo Picker and `MediaStore` Scoped Storage with JNI bridges to pinned upstream native codecs (**MozJPEG v4.1.5**, **OxiPNG v10.2.1**, and **libwebp v1.6.0**), complete with 16 KB ELF page alignment and automated GitHub Actions CI/CD.

---

## App Screenshots & Visual Preview

<table>
  <tr>
    <td align="center" width="33%">
      <strong>Home &amp; Batch Queue</strong><br />
      <img src="docs/screenshots/home.jpg" alt="ShrinkLab Home screen with queued photos and batch summary" width="230" /><br />
      <sub>Multi-photo picker, Recent strip &amp; batch summary</sub>
    </td>
    <td align="center" width="33%">
      <strong>Single Photo Editor</strong><br />
      <img src="docs/screenshots/editor.jpg" alt="ShrinkLab Single Photo Editor showing Split View and 95% exact native savings" width="230" /><br />
      <sub>Split View preview, exact native check &amp; Target KB</sub>
    </td>
    <td align="center" width="33%">
      <strong>Batch Compression</strong><br />
      <img src="docs/screenshots/batch.jpg" alt="ShrinkLab Batch Compress screen with per-photo MozJPEG exact estimates" width="230" /><br />
      <sub>Per-photo engine plan, Quality slider &amp; format bar</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <strong>Batch Completion</strong><br />
      <img src="docs/screenshots/batch_done.jpg" alt="ShrinkLab Batch Compression Done sheet auto-saving to Pictures/ShrinkLab" width="230" /><br />
      <sub>Auto-saved to <code>Pictures/ShrinkLab</code> &amp; Share All</sub>
    </td>
    <td align="center" width="33%">
      <strong>Metadata &amp; EXIF Editor</strong><br />
      <img src="docs/screenshots/metadata.jpg" alt="ShrinkLab Metadata and EXIF Editor screen" width="230" /><br />
      <sub>EXIF policies, GPS toggle &amp; IPTC/XMP tags</sub>
    </td>
    <td align="center" width="33%">
      <strong>Settings &amp; About</strong><br />
      <img src="docs/screenshots/settings.jpg" alt="ShrinkLab Settings screen with Material 3 palettes and native codec versions" width="230" /><br />
      <sub>Themes, M3 palettes, defaults &amp; codec versions</sub>
    </td>
  </tr>
</table>

---

## Key Features

### For Users

- **Real-Time Before & After Preview:** Inspect compression results using an interactive draggable **Split View** divider or **Tap Flip** toggle before saving.
- **Exact Target File-Size Budgets:** Specify an exact target in **KB** or **MB** (10 KB – 5,000 KB, with quick `50 KB`, `100 KB`, `200 KB`, `500 KB`, and `1 MB` chips) and let ShrinkLab search for the highest visual quality within budget.
- **Six Purpose-Built Modes:** Choose **Smart Auto**, **Target Size**, **Max Compression**, **Balanced**, **High Quality**, or **Lossless**, with an optional **10–100** quality fine-tune slider.
- **Batch Compression:** Select up to **20 photos** per Photo Picker session, inspect per-photo engine plans and live estimates, adjust shared metadata policies, and save or share all compressed files together.
- **Granular Privacy & EXIF Controls:** Strip GPS coordinates, strip camera make/model/exposure tags, edit IPTC/XMP fields (`Title`, `Author`, `Copyright`, `Date Taken`), or purge all metadata in one tap.
- **Auto-Save & Zero-Friction Export:** Compressed outputs automatically save to `Pictures/ShrinkLab` via `MediaStore` and can be shared individually or in bulk via a locked-down `FileProvider`.
- **Material 3 Personalization:** System/Light/Dark themes, four Material 3 color palettes (*Periwinkle Indigo*, *Sage Green*, *Terracotta Rose*, *Ocean Blue*), and Android 12+ Dynamic Color support.

### For Developers & Power Users

- **Real Native Codecs via JNI:** No `Bitmap.compress()` compromises for final output—JPEG uses **MozJPEG**, PNG uses **OxiPNG**, and static WebP uses **libwebp** directly from native memory/disk.
- **Memory-Bounded Pipeline:** Metadata-first header probing, `inSampleSize` power-of-two downsampling, scanline-by-scanline RGBA-to-RGB white-background alpha compositing, and disk-backed target-size search prevent OOM crashes on high-megapixel cameras.
- **Exact Native Estimation:** After a 250 ms debounce in the editor, ShrinkLab executes a real native pass and caches the output in a 10-entry LRU cache (`SmartCompressionManager`), so tapping **Compress Now** can reuse the already-measured artifact cleanly.
- **Zero Network Footprint:** No `INTERNET` permission, `android:allowBackup="false"`, zero analytics/crash SDKs, and no third-party cloud dependencies.
- **Android 15+ 16 KB Ready:** Both native libraries link with `-Wl,-z,max-page-size=16384` and package uncompressed inside the APK (`useLegacyPackaging = false`).

---

## Compression Modes & Format Support

### Compression Modes

`CompressionMode` defines six core modes in [`ImageModels.kt`](app/src/main/java/com/example/domain/model/ImageModels.kt) and translates them via [`QualityMapper.kt`](app/src/main/java/com/example/domain/engine/QualityMapper.kt). Turning on **Quality Fine-Tune** (`10–100`) overrides the default quality level for `SMART`, `BALANCED`, `HIGH_QUALITY`, and `MAXIMUM_COMPRESSION` (it is ignored in `TARGET_SIZE` and `LOSSLESS`).

| Mode | MozJPEG (JPEG) | OxiPNG (PNG, Always Lossless) | libwebp (Static WebP) |
| :--- | :--- | :--- | :--- |
| **Smart Auto** (`SMART`) | Adaptive **Q74–Q84** based on megapixels & bytes-per-pixel (`JCP_MAX_COMPRESSION`, trellis quant, progressive by default) | Strictly lossless **Level 3** (or inverse effort `L2`/`L3`/`L5` when fine-tuned) | Adaptive **Q74–Q86** (boosts small graphics with alpha to Q86; >=6 MP photos to Q74) |
| **Target Size** (`TARGET_SIZE`) | Bounded binary search (**Q12–Q95**, default up to 7 attempts) + optional 4-pass auto-scale (`*0.78`) | Lossless **Level 4** + optional 4-pass auto-scale (`*0.72`) when budget requires resizing | Bounded binary search (**Q12–Q95**) + optional 4-pass auto-scale (`*0.78`) |
| **Max Compression** (`MAXIMUM_COMPRESSION`) | **Q62**, `JCP_MAX_COMPRESSION`, trellis quantization | **Level 4** lossless filter & DEFLATE optimization | **Q60**, effort **>= 5** |
| **Balanced** (`BALANCED`) | **Q78**, `JCP_MAX_COMPRESSION`, trellis quantization | **Level 3** lossless optimization | **Q76**, configured effort (default **4**) |
| **High Quality** (`HIGH_QUALITY`) | **Q90**, `JCP_FASTEST` profile for maximum fidelity | **Level 2** lossless optimization | **Q90**, configured effort |
| **Lossless** (`LOSSLESS`) | **Lossless DCT Huffman + progressive transcode** (zero pixel decode for JPEG->JPEG; **Q95** for cross-format -> JPEG) | **Level 5 + Zopfli** exhaustive DEFLATE optimization | **Lossless exact mode** (`exact = 1`, effort **4–6**) |

### Format Support Matrix

| Format | Input Support | Default `Auto` Output | Native Engine Used | Notes & Constraints |
| :--- | :--- | :--- | :--- | :--- |
| **JPEG / JPG** | Yes | JPEG | **MozJPEG v4.1.5** | Supports lossless Huffman transcode (no resize) & full EXIF/IPTC/XMP editing |
| **PNG** | Yes | PNG | **OxiPNG v10.2.1** | Strictly lossless—no lossy palette quantization; preserves exact RGBA & transparency |
| **WebP (Static)** | Yes | WebP | **libwebp v1.6.0** | Lossy or lossless (`exact = 1`); EXIF written on Android 10+ (API 29+) |
| **HEIC / HEIF** | Yes (API 28+) | JPEG | Decoded via `ImageDecoder`, encoded via MozJPEG / OxiPNG / libwebp | Detected via `ftyp` box (`heic`, `heix`, `hevc`, `hevx`, `heim`, `heis`, `hevm`, `hevs`, `mif1`, `msf1`) |
| **Animated WebP** | **Rejected** | — | — | Explicitly detected (`ANIM` / `VP8X` animation bit) and rejected instead of silently flattening frames |
| **GIF** | **Rejected** | — | — | Detected as `UNSUPPORTED` during binary header inspection |

---

## Native Compression Engines

ShrinkLab ships prebuilt stripped shared libraries in `app/src/main/jniLibs/` for **`arm64-v8a`**, **`armeabi-v7a`**, and **`x86_64`**, alongside complete reproducible build scripts.

| Shared Library | Upstream Engine & Version | Language / Build Stack | Key Native Optimizations & Guards |
| :--- | :--- | :--- | :--- |
| **`libshrinklab_codecs.so`** | **MozJPEG `v4.1.5`** | C++20 / CMake `3.31.6` / NDK `27.3.13750724` | `JCP_MAX_COMPRESSION` (except High Quality), `JBOOLEAN_TRELLIS_QUANT` + `JBOOLEAN_TRELLIS_QUANT_DC`, `optimize_coding = TRUE`, `JBOOLEAN_OPTIMIZE_SCANS` progressive scans, scanline-streamed RGBA->RGB alpha compositing (~28 KB row scratch for a 4,000 px row vs. ~36 MB full-frame RGB copy), direct-to-file encoding, and lossless DCT Huffman transcoding. Optional NASM SIMD on `x86_64` and NEON on ARM. |
| **`libshrinklab_codecs.so`** | **libwebp `v1.6.0`** | C++20 / CMake `3.31.6` / NDK `27.3.13750724` | Static encoder-only build (`WEBP_BUILD_LIBWEBPDEMUX=OFF`, `WEBP_BUILD_LIBWEBPMUX=OFF`, `WEBP_ENABLE_SIMD=ON`), `thread_level = 1`, `alpha_compression = 1`, `exact = 1` in lossless mode, and direct `FILE*` streaming writer (`nativeEncodeWebPRgbaToFile`). |
| **`liboxipng_jni.so`** | **OxiPNG `v10.2.1`** | Rust (`cdylib`) / `jni 0.21.1` / `zopfli` + `parallel` | Strictly lossless (`optimize_alpha = false`, `force = true`), `StripChunks::Safe` when stripping metadata (preserves `iCCP`/`sRGB`/`gAMA`/`cHRM` color profiles & `tRNS`), Zopfli support at `LOSSLESS` or effort `>= 5`/`6`, and a 100 MB input size guard. |

**Link & Packaging Hardening:**
- Both `.so` artifacts link with `-Wl,-z,max-page-size=16384` (verified via `llvm-readelf -l` in CI) for **Android 15+ 16 KB memory page** compatibility.
- `app/build.gradle.kts` sets `packaging.jniLibs.useLegacyPackaging = false` so `.so` libraries stay uncompressed (`ZIP_STORED`) inside the APK for direct `mmap` loading.
- Native exceptions never crash the app unchecked: C++ catches `std::exception` / `setjmp` errors and Rust wraps panics in `catch_unwind`, throwing structured Java `RuntimeException` errors back to `NativeCodecBridge`.

---

## Architecture & Module Overview

ShrinkLab follows **Clean Architecture + MVVM** with unidirectional state flow (`StateFlow` + `collectAsStateWithLifecycle`), type-safe `@Serializable` Compose Navigation routes, and manual constructor dependency injection via [`AppContainer`](app/src/main/java/com/example/di/AppContainer.kt).

```mermaid
flowchart TB
    subgraph UI["UI Layer (Jetpack Compose · Material 3)"]
        MA["MainActivity & ShrinkLabNavHost"]
        Screens["Home · CompressionEditor · BatchCompression · MetadataEditor · SettingsAbout"]
        VMs["Screen ViewModels (StateFlow)"]
        MA --> Screens --> VMs
    end

    subgraph Domain["Domain Layer (Pure Kotlin + Coroutines)"]
        UC["CompressImageUseCase & BatchCompressUseCase (1..3 Semaphore Workers)"]
        SCM["SmartCompressionManager (CompressionEngine)"]
        QM["QualityMapper & MemoryBudgetCalculator"]
        FMT["ImageFormatDetector & ImageMetadataInspector"]
        META["ImageMetadataProcessor (ExifInterface)"]
        CODECS["MozJpegCompressor · OxiPngOptimizer · WebPEncoder"]
        UC --> SCM
        SCM --> QM
        SCM --> FMT
        SCM --> META
        SCM --> CODECS
    end

    subgraph Data["Data & DI Layer"]
        DI["AppContainer & ShrinkLabViewModelFactory"]
        IR["ImageRepository (In-Memory Queue & Recent Sessions)"]
        PR["PreferencesRepository (Jetpack DataStore)"]
        MS["MediaStore / Photo Picker / FileProvider"]
    end

    subgraph Native["Native JNI Layer (.so · 16 KB Aligned)"]
        JNI["NativeCodecBridge"]
        SO1["libshrinklab_codecs.so (MozJPEG v4.1.5 + libwebp v1.6.0)"]
        SO2["liboxipng_jni.so (OxiPNG v10.2.1)"]
        JNI --> SO1
        JNI --> SO2
    end

    VMs --> UC
    VMs --> IR
    VMs --> PR
    DI -.wires.-> VMs
    DI -.wires.-> Domain
    DI -.wires.-> Data
    SCM --> MS
    CODECS --> JNI
```

<details>
<summary><strong>Repository Structure (Click to expand)</strong></summary>

```text
ShrinkLab/
├── .github/
│   ├── workflows/
│   │   ├── android-ci.yml                  # Build native codecs, 16 KB check, Debug APK, tests, Lint
│   │   └── release.yml                     # Tagged/manual signed Release APK + GitHub Release
│   ├── ISSUE_TEMPLATE/                     # Structured bug report & feature request forms
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── dependabot.yml                      # Weekly Gradle, Cargo, and Actions updates
├── app/
│   ├── build.gradle.kts                    # Module :app build config, ABI filters, packaging, signing
│   ├── proguard-rules.pro                  # R8 keep rules for JNI bridges & Kotlinx Serialization
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml         # Zero INTERNET permission, allowBackup=false, FileProvider
│       │   ├── cpp/
│       │   │   ├── CMakeLists.txt          # C++20 native build for MozJPEG + libwebp
│       │   │   ├── shrinklab_codecs.cpp    # JNI bridge for MozJPEG & libwebp
│       │   │   └── third_party/            # Pinned MozJPEG v4.1.5 & libwebp v1.6.0 sources
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── ShrinkLabApplication.kt
│       │   │   ├── data/                   # ImageRepository, PreferencesRepository, Formatters
│       │   │   ├── di/                     # AppContainer
│       │   │   ├── domain/
│       │   │   │   ├── engine/             # SmartCompressionManager, QualityMapper, MemoryBudgetCalculator,
│       │   │   │   │                       # AndroidPixelDecoder, codecs/, format/, metadata/, nativecodec/
│       │   │   │   ├── model/              # ImageModels.kt
│       │   │   │   └── usecase/            # CompressImageUseCase, BatchCompressUseCase
│       │   │   └── ui/
│       │   │       ├── components/         # BeforeAfterPreview, CommonComponents
│       │   │       ├── navigation/         # ShrinkLabRoutes, ShrinkLabNavHost
│       │   │       ├── screens/            # home/, editor/, batch/, metadata/, settings/
│       │   │       ├── theme/              # Material 3 Color, Theme, Type, ShrinkLabIcons
│       │   │       └── util/               # ShareHelper
│       │   ├── jniLibs/                    # Prebuilt arm64-v8a, armeabi-v7a, x86_64 .so binaries
│       │   └── res/                        # Drawables, bundled TTF fonts, XML backup/file_paths rules
│       ├── test/java/com/example/          # JVM unit & Robolectric pipeline tests
│       └── androidTest/java/com/example/   # On-device JNI instrumented codec tests
├── docs/
│   └── screenshots/                        # App screenshots embedded in README.md
├── native/oxipng_jni/                      # Rust crate building liboxipng_jni.so (OxiPNG 10.2.1)
├── scripts/
│   ├── build_codecs.sh                     # Reproducible CMake/NDK build for libshrinklab_codecs.so
│   └── build_oxipng.sh                     # Reproducible Cargo/NDK build for liboxipng_jni.so
├── gradle/libs.versions.toml               # Centralized version catalog
├── NATIVE_BUILD.md                         # Step-by-step native codec build guide
├── SECURITY.md                             # Offline threat model & vulnerability reporting
├── CONTRIBUTING.md                         # Engineering guidelines & PR checklist
├── THIRD_PARTY_LICENSES                    # MozJPEG, libwebp, OxiPNG & 36 Rust crate licenses
└── LICENSE                                 # MIT License
```

</details>

---

## Image Processing Pipeline

Every compression job executed by [`SmartCompressionManager`](app/src/main/java/com/example/domain/engine/SmartCompressionManager.kt) follows a strict, disk-backed pipeline designed to minimize RAM spikes and guarantee safe outputs:

```mermaid
flowchart LR
    A["1. Validate Input<br/>(<= 100 MB, <= 16,384 px)"] --> B["2. Metadata-First Inspection<br/>(Magic bytes, bounds, EXIF orientation, animated check)"]
    B -->|GIF / Animated WebP| X["Reject cleanly<br/>(No silent frame drop)"]
    B -->|Target Size already met<br/>without resize/convert| P["Fast Passthrough<br/>Copy original to output"]
    B -->|JPEG Lossless & No Resize| J["MozJPEG Lossless<br/>Huffman Transcode (0 pixel decode)"]
    B -->|PNG & No Resize| O["OxiPNG Direct<br/>Lossless Optimization"]
    B -->|Lossy / Resize / Cross-Format| D["3. Memory-Budget Decode<br/>(inSampleSize + RGB_565/ARGB_8888)"]
    D --> R["4. Single-Pass Normalize<br/>EXIF upright rotate + exact target resize"]
    R --> E["5. Native File Encode<br/>MozJPEG / OxiPNG / libwebp<br/>(or bounded Target-Size binary search)"]
    J --> M
    O --> M
    E --> M["6. Format-Aware EXIF Policy<br/>(Keep All / Safe Strip / Strip All<br/>& ORIENTATION_NORMAL reset)"]
    M --> G{"7. Oversize Guard<br/>Output > Input?"}
    G -->|Yes & Guard Enabled| K["Retain original bytes<br/>(flagged in result)"]
    G -->|No| S["8. Finalize Output<br/>Save to cache / Pictures/ShrinkLab<br/>& purge transient work files"]
```

**Pipeline Safeguards:**
- **100 MB & 16,384 px Caps:** Prevents malformed or multi-hundred-megapixel inputs from exhausting device RAM or scratch storage.
- **No Double Rotation:** Decoded pixels are rotated upright once and output EXIF orientation is normalized to `ExifInterface.ORIENTATION_NORMAL`.
- **Target-Size EXIF Reserve:** When metadata preservation is active alongside a KB/MB budget, `SmartCompressionManager` reserves estimated EXIF bytes (capped at 25% of target budget) before running the native quality search so the final file stays under the requested limit.
- **Oversize Guard:** Unless **Allow Larger Output** is explicitly toggled on (or cross-format/resize/mandatory metadata stripping requires the newly encoded file), ShrinkLab avoids replacing an already compact file with a larger output.
- **Automatic Scratch Cleanup:** Work files inside `shrinklab_work` and stale files in `shrinklab_outputs` are deleted in `finally` blocks and on startup/cancellation.

---

## Privacy, Security & Offline Architecture

ShrinkLab treats user photography as strictly local private data:

- **Zero Network Access:** `AndroidManifest.xml` declares **no `INTERNET` or `ACCESS_NETWORK_STATE` permissions**. There are no analytics SDKs, telemetry pings, crash reporters, or cloud upload endpoints anywhere in the codebase.
- **Zero Cloud Backup Leakage:** `android:allowBackup="false"`, `res/xml/backup_rules.xml`, and `res/xml/data_extraction_rules.xml` exclude all app storage domains (`root`, `file`, `database`, `sharedpref`, `external`) from Google Auto Backup and device-to-device transfers.
- **Scoped Output Sharing:** `FileProvider` (`${applicationId}.fileprovider`, `exported="false"`) grants temporary read URIs strictly to the `shrinklab_outputs/` cache directory.
- **Path Traversal Protection:** Sanitized output filenames strip path separators, null bytes, and directory traversal segments before creating cache or `MediaStore` entries.
- **In-Memory Session Scope:** Picked photo lists, batch queues, and up to 10 recent compression summaries live only in RAM (`ImageRepository`) for the current session; only user preferences (theme, palette, default target size/format, and engine toggles) persist in Jetpack DataStore (`shrinklab_settings`).

For full threat model details and responsible vulnerability reporting, see [`SECURITY.md`](SECURITY.md).

---

## User Guide

1. **Pick Photos on Home:**
   - Tap **Select Images** to pick up to **20 photos** at once via the Android Photo Picker, or tap **Single Photo Editor** for an individual photo.
   - Selected photos appear in the **Recent** strip (tap a thumbnail to include/exclude it from the batch queue; long-press to jump straight into the single-photo editor), then tap **Compress N Images**.
2. **Fine-Tune a Single Photo (`CompressionEditor`):**
   - Switch between **Split View** (drag the divider) and **Tap Flip** to inspect artifacts side-by-side.
   - Pick a **Compression Mode** (`Smart Auto`, `Target Size`, `Max Compression`, `Balanced`, `High Quality`, or `Lossless`), optionally toggle **Quality Fine-Tune** (`10–100`), choose an **Output Format** (`Auto`, `JPEG`, `PNG`, `WebP`), or resize pixels with aspect-ratio lock (`100%`, `75%`, `50%`, `25%`, or custom `64–16,000 px`).
   - Expand **Advanced Codec Options** to control MozJPEG progressive scans, OxiPNG optimization level (`0–6`), libwebp effort (`0–6`), libwebp lossless mode, or **Allow Larger Output**.
   - Tap **Compress Now**; completed images auto-save to **`Pictures/ShrinkLab`** and can be shared immediately via **Share**.
3. **Process a Batch (`BatchCompression`):**
   - Review the **Per-Photo Engine Plan** list (tap any item to customize it individually, or tap remove to drop it from the queue).
   - Open the shared **Metadata** sheet to apply one-tap presets (`Strip All for Forms`, `Keep All`, `Remove GPS & Camera`) or individual switches, then start batch compression and share all outputs from the completion sheet.
4. **Edit Photo Metadata (`MetadataEditor`):**
   - Select `Keep All`, `Safe Strip`, or `Strip All`, toggle GPS removal or camera/exposure spec stripping, edit `Title`, `Author`, `Copyright`, or `Date Taken`, and watch the live EXIF byte footprint update in real time.
5. **Customize Defaults (`Settings & About`):**
   - Configure app theme, Material 3 palette, Dynamic Color, default KB target size, default output format, and batch engine defaults (`Auto-scale`, `Auto-strip in Target Size`, `Keep Original Images`, `Preserve Image Date`).

---

## Download & Installation

### Option 1: Install Prebuilt APK from GitHub Releases

1. Open the repository's **Releases** page on GitHub and download `ShrinkLab-<version>-release-universal.apk` along with its `.sha256` checksum file.
2. Verify checksum integrity (optional, recommended):
   ```bash
   sha256sum -c ShrinkLab-<version>-release-universal.apk.sha256
   ```
3. Transfer the APK to your Android device (Android 7.0+) and open it to install (grant **Install unknown apps** permission for your browser or file manager if prompted).

### Option 2: Download CI Debug Build Artifact

For testing unreleased commits on `main`, download the `ShrinkLab-debug-apk-run<number>-<sha>` artifact from any completed **Android CI** workflow run under **Actions**.

### Option 3: Build from Source

Follow the [Local Build Instructions](#local-build-instructions) below to compile and install `:app:assembleDebug` locally.

---

## Android Compatibility & Requirements

| Property | Value | Source of Truth |
| :--- | :--- | :--- |
| **Application Name** | `ShrinkLab` | `app/src/main/res/values/strings.xml` |
| **Default Application ID** | `com.aistudio.shrinklab.xkrmqz` | `app/build.gradle.kts` |
| **Kotlin Package Namespace** | `com.example` | `app/build.gradle.kts` |
| **Current Version** | `1.2` (`versionCode = 3`) | `app/build.gradle.kts` |
| **Minimum Android SDK** | **API 24** (Android 7.0 Nougat) | `app/build.gradle.kts` |
| **Target / Compile SDK** | **API 36** (`targetSdk = 36`, `compileSdk = 36.1`) | `app/build.gradle.kts` |
| **Supported Native ABIs** | `arm64-v8a`, `armeabi-v7a`, `x86_64` | `app/build.gradle.kts` |
| **16 KB Page Alignment** | Supported (ELF `max-page-size=16384`, uncompressed `.so`) | `CMakeLists.txt`, `build_oxipng.sh`, `app/build.gradle.kts` |

> **Forking / Publishing Note:** The Kotlin namespace remains `com.example` to match JNI native symbol names (`Java_com_example_domain_engine_nativecodec_NativeCodecBridge_*`). If you publish a fork to Google Play, change `applicationId` in `app/build.gradle.kts` without renaming the JNI symbol namespace unless you update both C++ and Rust bindings together.

---

## Permissions & Storage Model

ShrinkLab adheres to Google Play Photo Picker and Scoped Storage best practices:

| Android Version | Declared Permissions | Input Selection | Output Saving (`Pictures/ShrinkLab`) |
| :--- | :--- | :--- | :--- |
| **Android 10 – 16** (API 29–36) | **None** | Android Photo Picker (`PickVisualMedia` / `PickMultipleVisualMedia(maxItems = 20)`) | Scoped Storage `MediaStore.Images.Media` (`RELATIVE_PATH = Pictures/ShrinkLab`) |
| **Android 7.0 – 9** (API 24–28) | `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) | Photo Picker / System Picker (`GetContent` fallback via Activity Result contract) | `MediaStore` / public `Pictures/ShrinkLab` (requests `WRITE_EXTERNAL_STORAGE` at runtime only when saving) |

**Explicitly Absent Permissions:** ShrinkLab never declares `INTERNET`, `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `MANAGE_EXTERNAL_STORAGE`, or `ACCESS_MEDIA_LOCATION`.

---

## Developer Prerequisites & Environment Setup

### Standard App Development (Uses Prebuilt `jniLibs/`)

Because compiled `.so` binaries for `arm64-v8a`, `armeabi-v7a`, and `x86_64` are already checked into `app/src/main/jniLibs/` and `externalNativeBuild` is commented out in `app/build.gradle.kts`, standard Kotlin/Compose builds do **not** require CMake, the Android NDK, or Rust:

- **JDK:** JDK 17 or JDK 21 (bytecode targets Java 11; CI uses Temurin JDK 21)
- **Android SDK:** `platforms;android-36`, `platforms;android-36.1`, `build-tools;36.0.0`
- **Gradle Wrapper:** Included (`Gradle 9.3.1`, AGP `9.1.1`, Kotlin `2.4.21`)

### Optional Native Codec Toolchain (Only When Rebuilding `.so` Files)

To rebuild MozJPEG, libwebp, or OxiPNG from source, install the exact versions pinned in CI and [`NATIVE_BUILD.md`](NATIVE_BUILD.md):

- **Android NDK:** `27.3.13750724` (r27d LTS)
- **CMake:** `3.31.6` (with `ninja`)
- **NASM:** Optional assembler for `x86_64` MozJPEG SIMD acceleration (falls back to scalar C if absent)
- **Rust Toolchain:** `stable` with Android targets:
  ```bash
  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
  ```

---

## Local Build Instructions

```bash
# 1. Clone the repository
git clone https://github.com/<owner>/ShrinkLab.git
cd ShrinkLab

# 2. Build universal Debug APK (uses prebuilt app/src/main/jniLibs/*.so)
./gradlew :app:assembleDebug

# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Rebuilding Native Codecs (Optional)

Before running the build scripts, export `ANDROID_SDK_ROOT` / `ANDROID_NDK_HOME` (or ensure NDK `27.3.13750724` and CMake `3.31.6` are installed in your SDK directory):

```bash
# Rebuild libshrinklab_codecs.so (MozJPEG v4.1.5 + libwebp v1.6.0)
bash scripts/build_codecs.sh

# Rebuild liboxipng_jni.so (OxiPNG v10.2.1)
bash scripts/build_oxipng.sh

# Rebuild the Android APK with updated .so libraries
./gradlew :app:assembleDebug
```

> See [`NATIVE_BUILD.md`](NATIVE_BUILD.md) for standalone verification commands (`llvm-readelf` 16 KB alignment checks and environment overrides).

### Building a Signed Release APK Locally

`app/build.gradle.kts` configures R8 minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and release signing via environment variables (with key alias **`upload`**):

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

---

## GitHub Actions CI/CD & Release Automation

ShrinkLab includes two production-hardened workflows under `.github/workflows/`:

| Workflow | File | Triggers | Permissions & Secrets | Outputs & Checks |
| :--- | :--- | :--- | :--- | :--- |
| **Android CI** | [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) | Push / PR to `main`, plus manual `workflow_dispatch` | `contents: read` · **Zero secrets needed** | Runs `repo-hygiene` (blocks committed APKs, keystores, `.env`, `google-services.json`, or scratch assets), rebuilds all native `.so` binaries for 3 ABIs, verifies 16 KB ELF alignment, creates an ephemeral `debug.keystore` (deleted in `always()`), builds `:app:assembleDebug` + `:app:compileDebugAndroidTestKotlin`, verifies all 6 `.so` entries are `ZIP_STORED` inside the APK, runs `:app:testDebugUnitTest` & `:app:lintDebug`, and uploads `ShrinkLab-debug-apk-run<num>-<sha>` (14-day retention). |
| **Release APK** | [`.github/workflows/release.yml`](.github/workflows/release.yml) | Tag push `v*.*.*` or manual `workflow_dispatch` (`version` input) | `contents: read` (build) / `contents: write` (publish) · **3 signing secrets** | Validates semantic version, checks signing secrets *before* compiling, rebuilds & checks 16 KB ELF alignment, runs `:app:testDebugUnitTest` & `:app:lintDebug`, builds `:app:assembleRelease`, deletes decoded keystore in `always()`, verifies APK + generates `.sha256`, uploads `ShrinkLab-release-apk-<version>`, and publishes `ShrinkLab-<version>-release-universal.apk` + `.sha256` to GitHub Releases. |

### Required Repository Secrets for `release.yml`

Configure under **Settings -> Secrets and variables -> Actions**:

| Secret Name | Required | Description |
| :--- | :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Yes | Base64-encoded JKS or PKCS12 keystore containing key alias `upload` (`base64 -w 0 my-upload-key.jks`) |
| `RELEASE_STORE_PASSWORD` | Yes | Password protecting the release keystore |
| `RELEASE_KEY_PASSWORD` | Optional | Password for private key alias `upload`; if omitted, `release.yml` reuses `RELEASE_STORE_PASSWORD` |

---

## Testing & Quality Assurance

ShrinkLab separates fast JVM/Robolectric verification from real on-device JNI bitstream tests:

```bash
# Run JVM unit tests + Robolectric pipeline tests
./gradlew :app:testDebugUnitTest

# Run Android Lint checks
./gradlew :app:lintDebug

# Compile Android instrumented tests (no emulator required)
./gradlew :app:compileDebugAndroidTestKotlin

# Run real native JNI tests on a connected Android device or emulator
./gradlew :app:connectedDebugAndroidTest
```

### Test Suite Inventory

- **[`ExampleUnitTest.kt`](app/src/test/java/com/example/ExampleUnitTest.kt):** Verifies byte/savings formatters and `MemoryBudgetCalculator` invariants.
- **[`SmartCompressionManagerTest.kt`](app/src/test/java/com/example/SmartCompressionManagerTest.kt):** JVM unit suite using `RecordingFakeNativeCodec` + `FakePixelBridge` covering format detection, `QualityMapper` routing, animated WebP rejection, HEIF routing, oversize guard, error handling, bounded batch concurrency/cancellation, exact-estimate LRU caching, and Target Size binary search.
- **[`MemoryEfficientPipelineRobolectricTest.kt`](app/src/test/java/com/example/MemoryEfficientPipelineRobolectricTest.kt):** Robolectric SDK 36 suite using real `BitmapFactory` & `ExifInterface` covering metadata-first inspection, downsampled decode + orientation normalization (no double rotation), EXIF policies, disk-backed target-size search, `shrinklab_work` cleanup, batch failure isolation, repeatable pipeline diagnostics (`phase10_repeatablePipelineBenchmarkReport`), and path-traversal filename sanitization.
- **[`ExampleRobolectricTest.kt`](app/src/test/java/com/example/ExampleRobolectricTest.kt):** Verifies app resource wiring (`ShrinkLab`).
- **[`NativeCompressionEngineInstrumentedTest.kt`](app/src/androidTest/java/com/example/NativeCompressionEngineInstrumentedTest.kt):** On-device Android test loading live `libshrinklab_codecs.so` and `liboxipng_jni.so` binaries to verify real MozJPEG, OxiPNG, and libwebp bitstreams.

---

## Performance & Memory Benchmarks

> **Status:** Verified real-device compression ratio and millisecond latency benchmarks have **not yet been captured** on physical hardware in this repository. No synthetic numbers are reported below.

ShrinkLab includes a deterministic diagnostic pipeline check (`phase10_repeatablePipelineBenchmarkReport` in [`MemoryEfficientPipelineRobolectricTest.kt`](app/src/test/java/com/example/MemoryEfficientPipelineRobolectricTest.kt)) that logs pipeline step counts, downsampling dimensions, and scratch usage under Robolectric, as well as live JNI instrumentation in [`NativeCompressionEngineInstrumentedTest.kt`](app/src/androidTest/java/com/example/NativeCompressionEngineInstrumentedTest.kt).

Once real-device runs are measured on physical ARM64 hardware, populate this table with verified measurements:

| Test Scenario | Input Specs | Mode & Format | Output Size | Savings (%) | Elapsed Time | Peak Native/JVM Heap |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 12 MP Camera Photo | *Pending device run* | `Smart Auto` · JPEG | — | — | — | — |
| UI Screenshot w/ Alpha | *Pending device run* | `Lossless` · PNG | — | — | — | — |
| Form Upload Cap (100 KB) | *Pending device run* | `Target Size` · JPEG | — | — | — | — |
| 10-Photo Batch Queue | *Pending device run* | `Balanced` · Auto | — | — | — | — |

---

## Known Limitations & Edge Cases

- **Animated Images Not Compressed:** Animated WebP (`ANIM` / `VP8X`) and GIF inputs are explicitly rejected during header inspection so multi-frame animations are never silently flattened into a single static frame.
- **HEIC / HEIF Requires Android 9+:** Decoding HEIC/HEIF inputs relies on `android.graphics.ImageDecoder` introduced in API 28 (with OEM `BitmapFactory` fallback where supported); output is encoded as JPEG (for `Auto`), PNG, or WebP.
- **PNG Is Strictly Lossless:** ShrinkLab does **not** perform lossy PNG palette quantization (`pngquant`-style); when targeting a very small KB budget on a large PNG, either enable **Auto-scale dimensions** or select **JPEG** / **WebP**.
- **WebP EXIF Support:** Writing EXIF metadata blocks into WebP outputs requires Android 10+ (API 29+) `ExifInterface` WebP write support; PNG outputs delegate safe chunk stripping (`iCCP`/`sRGB`/`gAMA`/`cHRM` preserved) to OxiPNG.
- **100 MB & 16,384 px Limits:** Files exceeding `100 MB` or `16,384 px` on either edge are rejected up front to protect memory and cache storage.
- **Session-Only History:** The Recent thumbnail strip and compression savings counter live in memory for the active session (`ImageRepository`); compressed files themselves persist on disk in `Pictures/ShrinkLab`.
- **On-Device JNI Test Requirement:** `./gradlew :app:testDebugUnitTest` validates orchestration using deterministic doubles; actual MozJPEG/OxiPNG/libwebp binary execution requires `./gradlew :app:connectedDebugAndroidTest` on a device or emulator.

---

## Troubleshooting Guide

<details>
<summary><strong>Gradle build fails looking for NDK, CMake, or Rust</strong></summary>

Standard builds do **not** need NDK, CMake, or Rust because `app/src/main/jniLibs/` already contains prebuilt `.so` binaries and `externalNativeBuild` is commented out in `app/build.gradle.kts`. Ensure you are running `./gradlew :app:assembleDebug` without uncommenting `externalNativeBuild`, and confirm Android SDK Platform `36.1` + Build Tools `36.0.0` are installed.

</details>

<details>
<summary><strong>Target Size compression reports "target ... unreachable"</strong></summary>

If an image cannot physically fit inside the requested KB/MB budget even at `Q12` (or because PNG is strictly lossless):
1. Enable **Auto-scale dimensions** in Settings or Batch options so ShrinkLab can step dimensions down.
2. Switch Output Format from **PNG** to **JPEG** or **WebP** for lossy compression.
3. Increase the target KB budget or enable **Strip All** metadata so EXIF headers do not consume your budget.

</details>

<details>
<summary><strong>Target Size output kept original file ("Already ≤ target")</strong></summary>

When the input file is already smaller than or equal to the requested target size and no resize or format conversion is requested, ShrinkLab performs an intentional lossless passthrough so quality is not degraded unnecessarily.

</details>

<details>
<summary><strong>GitHub Actions `Release APK` fails on missing keystore secrets</strong></summary>

`release.yml` validates `RELEASE_KEYSTORE_BASE64` and `RELEASE_STORE_PASSWORD` before starting Gradle. Confirm both secrets are added in **Settings -> Secrets and variables -> Actions**, and ensure the keystore contains key alias **`upload`**.

</details>

<details>
<summary><strong>`scripts/build_codecs.sh` or `scripts/build_oxipng.sh` cannot find NDK or `llvm-strip`</strong></summary>

Set `ANDROID_SDK_ROOT` (or `ANDROID_NDK_HOME`) to a directory containing NDK `27.3.13750724` and CMake `3.31.6`, verify `rustup target list --installed` includes all three Android targets, and check [`NATIVE_BUILD.md`](NATIVE_BUILD.md) for host toolchain flags.

</details>

---

## Contributing

Contributions are welcome! Before opening a pull request:

1. Read [`CONTRIBUTING.md`](CONTRIBUTING.md) for coding standards (Clean Architecture/MVVM, Material 3, 48 dp touch targets, memory/storage safety, and the strict 100% offline policy).
2. Run local checks:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:lintDebug
   ```
3. Use the repository's `.github/ISSUE_TEMPLATE/` forms for bug reports or feature proposals and `.github/PULL_REQUEST_TEMPLATE.md` when submitting PRs.

---

## Roadmap

The items below represent **planned / aspirational enhancements** rather than shipped capabilities:

- [ ] Capture and record real-device hardware benchmark metrics into the README performance table.
- [ ] Evaluate persisted compression history / saved presets across app restarts while preserving zero-cloud privacy.
- [ ] Explore AVIF output encoding and animated WebP / GIF frame-aware compression support.
- [ ] Add optional GitHub Actions emulator step (`connectedDebugAndroidTest`) for automated native `.so` bitstream regression checks.

---

## License & Third-Party Notices

ShrinkLab is open-source software licensed under the **MIT License** — see [`LICENSE`](LICENSE).

Third-party native codec licenses (**MozJPEG v4.1.5** IJG / BSD-3-Clause / zlib, **libwebp v1.6.0** BSD-3-Clause, **OxiPNG v10.2.1** MIT + audited permissive Rust crates) and AndroidX / Kotlin / Coil notices are documented in full in [`THIRD_PARTY_LICENSES`](THIRD_PARTY_LICENSES). ShrinkLab contains **zero GPL, AGPL, or proprietary dependencies**.

---

## Acknowledgements & Related Documentation

- [**MozJPEG**](https://github.com/mozilla/mozjpeg) — Mozilla's improved JPEG encoder
- [**OxiPNG**](https://github.com/shssoichiro/oxipng) — Multithreaded lossless PNG optimizer written in Rust
- [**libwebp**](https://chromium.googlesource.com/webm/libwebp) — Google's WebP reference codec

### Project Documentation

| Document | Purpose |
| :--- | :--- |
| [`NATIVE_BUILD.md`](NATIVE_BUILD.md) | Reproducible CMake, NDK, and Cargo instructions for rebuilding `libshrinklab_codecs.so` and `liboxipng_jni.so` |
| [`SECURITY.md`](SECURITY.md) | Offline threat model, supported versions, and vulnerability disclosure process |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Architecture guidelines, offline invariants, and PR verification checklist |
| [`THIRD_PARTY_LICENSES`](THIRD_PARTY_LICENSES) | Full license notices for MozJPEG, libwebp, OxiPNG, Rust crates, and Android libraries |
| [`LICENSE`](LICENSE) | ShrinkLab MIT License |
