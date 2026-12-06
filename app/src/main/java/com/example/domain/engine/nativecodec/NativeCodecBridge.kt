package com.example.domain.engine.nativecodec

import android.os.Build
import java.io.File
import java.io.FileOutputStream

/**
 * JNI bridge to ShrinkLab's two native shared libraries:
 *  - `libshrinklab_codecs.so` (MozJPEG v4.1.5 + libwebp v1.6.0 static encoder via Android NDK/CMake)
 *  - `liboxipng_jni.so`       (OxiPNG v10.2.1 via Rust + Android NDK)
 */
object NativeCodecBridge : NativeCodecAdapter {

  private var codecsLoaded: Boolean = false
  private var oxipngLoaded: Boolean = false
  private var codecsLoadError: Throwable? = null
  private var oxipngLoadError: Throwable? = null

  init {
    try {
      System.loadLibrary("shrinklab_codecs")
      codecsLoaded = true
    } catch (t: Throwable) {
      codecsLoadError = t
    }

    try {
      System.loadLibrary("oxipng_jni")
      oxipngLoaded = true
    } catch (t: Throwable) {
      oxipngLoadError = t
    }
  }

  override val isCodecsLibraryLoaded: Boolean
    get() = codecsLoaded

  override val isOxiPngLibraryLoaded: Boolean
    get() = oxipngLoaded

  override fun encodeMozJpegRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
  ): ByteArray {
    ensureCodecsLoaded()
    return nativeEncodeMozJpegRgba(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      progressive = progressive,
      useMaxCompressionProfile = useMaxCompressionProfile,
    ) ?: throw IllegalStateException("MozJPEG native encoder returned null output")
  }

  override fun encodeMozJpegRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
    outputFile: File,
  ): Long {
    ensureCodecsLoaded()
    val written = nativeEncodeMozJpegRgbaToFile(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      progressive = progressive,
      useMaxCompressionProfile = useMaxCompressionProfile,
      outputPath = outputFile.absolutePath,
    )
    if (written <= 0L) {
      throw IllegalStateException("MozJPEG native file encoder wrote $written bytes")
    }
    return written
  }

  override fun losslessTranscodeMozJpeg(
    jpegBytes: ByteArray,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): ByteArray {
    ensureCodecsLoaded()
    return nativeLosslessTranscodeMozJpeg(
      inputJpeg = jpegBytes,
      progressive = progressive,
      stripMarkers = stripMarkers,
    ) ?: throw IllegalStateException("MozJPEG lossless transcoder returned null output")
  }

  override fun losslessTranscodeMozJpegFile(
    inputFile: File,
    outputFile: File,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): Long {
    ensureCodecsLoaded()
    val written = nativeLosslessTranscodeMozJpegFile(
      inputPath = inputFile.absolutePath,
      outputPath = outputFile.absolutePath,
      progressive = progressive,
      stripMarkers = stripMarkers,
    )
    if (written <= 0L) {
      throw IllegalStateException("MozJPEG lossless file transcoder wrote $written bytes")
    }
    return written
  }

  override fun optimizePng(
    pngBytes: ByteArray,
    optimizationLevel: Int,
    stripMetadata: Boolean,
    useZopfli: Boolean,
  ): ByteArray {
    ensureOxiPngLoaded()
    return nativeOptimizePng(
      inputPng = pngBytes,
      optimizationLevel = optimizationLevel,
      stripMetadata = stripMetadata,
      useZopfli = useZopfli,
    ) ?: throw IllegalStateException("OxiPNG native optimizer returned null output")
  }

  override fun optimizePngFile(
    inputFile: File,
    outputFile: File,
    optimizationLevel: Int,
    stripMetadata: Boolean,
    useZopfli: Boolean,
  ): Long {
    ensureOxiPngLoaded()
    val length = inputFile.length()
    if (!inputFile.exists() || length <= 0L) {
      throw IllegalArgumentException("PNG input file is missing or empty")
    }
    if (length > MAX_NATIVE_INPUT_BYTES) {
      throw IllegalArgumentException("PNG input file exceeds maximum 100 MB native limit")
    }
    val inputBytes = inputFile.readBytes()
    val optimized = nativeOptimizePng(
      inputPng = inputBytes,
      optimizationLevel = optimizationLevel,
      stripMetadata = stripMetadata,
      useZopfli = useZopfli,
    ) ?: throw IllegalStateException("OxiPNG native optimizer returned null output")
    if (optimized.isEmpty()) {
      throw IllegalStateException("OxiPNG native optimizer returned empty output")
    }
    FileOutputStream(outputFile).use { it.write(optimized) }
    return optimized.size.toLong()
  }

  private const val MAX_NATIVE_INPUT_BYTES = 100L * 1024L * 1024L

  override fun encodeWebPRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
  ): ByteArray {
    ensureCodecsLoaded()
    return nativeEncodeWebPRgba(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      lossless = lossless,
      effort = effort,
    ) ?: throw IllegalStateException("libwebp native encoder returned null output")
  }

  override fun encodeWebPRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
    outputFile: File,
  ): Long {
    ensureCodecsLoaded()
    val written = nativeEncodeWebPRgbaToFile(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      lossless = lossless,
      effort = effort,
      outputPath = outputFile.absolutePath,
    )
    if (written <= 0L) {
      throw IllegalStateException("libwebp native file encoder wrote $written bytes")
    }
    return written
  }

  override fun getNativeVersionSummary(): String {
    val cPart = if (codecsLoaded) {
      runCatching { nativeCodecVersions() }.getOrDefault("MozJPEG 4.1.5, libwebp 1.6.0")
    } else {
      "MozJPEG 4.1.5 / libwebp 1.6.0 (native .so unavailable on host)"
    }
    val rustPart = if (oxipngLoaded) {
      runCatching { nativeOxiPngVersion() }.getOrDefault("OxiPNG 10.2.1")
    } else {
      "OxiPNG 10.2.1 (native .so unavailable on host)"
    }
    return "$cPart • $rustPart"
  }

  private fun ensureCodecsLoaded() {
    if (!codecsLoaded) {
      val abis = runCatching { Build.SUPPORTED_ABIS?.joinToString() }.getOrNull().orEmpty()
      val detail = codecsLoadError?.let { "${it::class.simpleName}: ${it.message}" } ?: "unknown error"
      throw IllegalStateException(
        "Native library libshrinklab_codecs.so failed to load ($detail; device ABIs: $abis)",
        codecsLoadError,
      )
    }
  }

  private fun ensureOxiPngLoaded() {
    if (!oxipngLoaded) {
      val abis = runCatching { Build.SUPPORTED_ABIS?.joinToString() }.getOrNull().orEmpty()
      val detail = oxipngLoadError?.let { "${it::class.simpleName}: ${it.message}" } ?: "unknown error"
      throw IllegalStateException(
        "Native library liboxipng_jni.so failed to load ($detail; device ABIs: $abis)",
        oxipngLoadError,
      )
    }
  }

  @JvmStatic
  private external fun nativeEncodeMozJpegRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
    outputPath: String,
  ): Long

  @JvmStatic
  private external fun nativeEncodeMozJpegRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
  ): ByteArray?

  @JvmStatic
  private external fun nativeLosslessTranscodeMozJpegFile(
    inputPath: String,
    outputPath: String,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): Long

  @JvmStatic
  private external fun nativeLosslessTranscodeMozJpeg(
    inputJpeg: ByteArray,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): ByteArray?

  @JvmStatic
  private external fun nativeEncodeWebPRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
    outputPath: String,
  ): Long

  @JvmStatic
  private external fun nativeEncodeWebPRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
  ): ByteArray?

  @JvmStatic
  private external fun nativeCodecVersions(): String

  @JvmStatic
  private external fun nativeOptimizePng(
    inputPng: ByteArray,
    optimizationLevel: Int,
    stripMetadata: Boolean,
    useZopfli: Boolean,
  ): ByteArray?

  @JvmStatic
  private external fun nativeOxiPngVersion(): String
}
