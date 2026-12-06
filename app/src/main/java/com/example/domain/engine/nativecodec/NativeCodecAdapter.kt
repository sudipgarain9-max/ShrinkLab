package com.example.domain.engine.nativecodec

import java.io.File
import java.io.FileOutputStream

/**
 * Abstraction over ShrinkLab's native JNI codec libraries (MozJPEG, OxiPNG, libwebp)
 * so compression orchestration, routing, and direct-to-disk pipelines can be unit-tested
 * cleanly on the JVM and executed natively via JNI on Android devices.
 */
interface NativeCodecAdapter {
  val isCodecsLibraryLoaded: Boolean
  val isOxiPngLibraryLoaded: Boolean

  fun encodeMozJpegRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
  ): ByteArray

  fun encodeMozJpegRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Int,
    progressive: Boolean,
    useMaxCompressionProfile: Boolean,
    outputFile: File,
  ): Long {
    val bytes = encodeMozJpegRgba(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      progressive = progressive,
      useMaxCompressionProfile = useMaxCompressionProfile,
    )
    FileOutputStream(outputFile).use { it.write(bytes) }
    return bytes.size.toLong()
  }

  fun losslessTranscodeMozJpeg(
    jpegBytes: ByteArray,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): ByteArray

  fun losslessTranscodeMozJpegFile(
    inputFile: File,
    outputFile: File,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): Long {
    val bytes = losslessTranscodeMozJpeg(
      jpegBytes = inputFile.readBytes(),
      progressive = progressive,
      stripMarkers = stripMarkers,
    )
    FileOutputStream(outputFile).use { it.write(bytes) }
    return bytes.size.toLong()
  }

  fun optimizePng(
    pngBytes: ByteArray,
    optimizationLevel: Int,
    stripMetadata: Boolean,
    useZopfli: Boolean,
  ): ByteArray

  fun optimizePngFile(
    inputFile: File,
    outputFile: File,
    optimizationLevel: Int,
    stripMetadata: Boolean,
    useZopfli: Boolean,
  ): Long {
    val optimized = optimizePng(
      pngBytes = inputFile.readBytes(),
      optimizationLevel = optimizationLevel,
      stripMetadata = stripMetadata,
      useZopfli = useZopfli,
    )
    FileOutputStream(outputFile).use { it.write(optimized) }
    return optimized.size.toLong()
  }

  fun encodeWebPRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
  ): ByteArray

  fun encodeWebPRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    quality: Float,
    lossless: Boolean,
    effort: Int,
    outputFile: File,
  ): Long {
    val bytes = encodeWebPRgba(
      rgbaBytes = rgbaBytes,
      width = width,
      height = height,
      quality = quality,
      lossless = lossless,
      effort = effort,
    )
    FileOutputStream(outputFile).use { it.write(bytes) }
    return bytes.size.toLong()
  }

  fun getNativeVersionSummary(): String
}
