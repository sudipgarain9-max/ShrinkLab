package com.example.domain.engine.codecs

import com.example.domain.engine.WebPParams
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.model.CompressionError
import java.io.File

/**
 * Exclusive static WebP encoding engine backed by native libwebp v1.6.0 via JNI.
 *
 * Supports:
 *  - Static lossy and lossless WebP with configurable quality (0..100) and effort (0..6).
 *  - Full alpha transparency preservation (`exact = 1` in lossless mode).
 *  - Direct-to-file encoding to minimize JVM heap allocations.
 *
 * Animated WebP inputs are rejected cleanly upstream at format inspection (never flattened).
 */
class WebPEncoder(
  private val nativeCodec: NativeCodecAdapter,
) {

  fun encodeStaticFromRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: WebPParams,
  ): ByteArray {
    if (width <= 0 || height <= 0) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Invalid WebP dimensions: ${width}x$height"),
      )
    }
    return try {
      nativeCodec.encodeWebPRgba(
        rgbaBytes = rgbaBytes,
        width = width,
        height = height,
        quality = params.quality.coerceIn(0f, 100f),
        lossless = params.lossless,
        effort = params.effort.coerceIn(0, 6),
      )
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during libwebp encoding", oom),
      )
    } catch (t: Throwable) {
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("libwebp encoding failed: ${t.message}", t),
      )
    }
  }

  fun encodeStaticFromRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: WebPParams,
    outputFile: File,
  ): Long {
    if (width <= 0 || height <= 0) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Invalid WebP dimensions: ${width}x$height"),
      )
    }
    return try {
      nativeCodec.encodeWebPRgbaToFile(
        rgbaBytes = rgbaBytes,
        width = width,
        height = height,
        quality = params.quality.coerceIn(0f, 100f),
        lossless = params.lossless,
        effort = params.effort.coerceIn(0, 6),
        outputFile = outputFile,
      )
    } catch (oom: OutOfMemoryError) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during libwebp file encoding", oom),
      )
    } catch (t: Throwable) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("libwebp file encoding failed: ${t.message}", t),
      )
    }
  }
}
