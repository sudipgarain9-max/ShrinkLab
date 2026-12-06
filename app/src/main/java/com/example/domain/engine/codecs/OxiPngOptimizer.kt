package com.example.domain.engine.codecs

import com.example.domain.engine.OxiPngParams
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.model.CompressionError
import java.io.File

/**
 * Exclusive PNG optimization engine backed by native OxiPNG v10.2.1 (Rust JNI).
 *
 * Strictly lossless:
 *  - Optimizes PNG row filtering and DEFLATE/Zopfli compression.
 *  - Preserves exact RGBA pixel values and alpha transparency.
 *  - Never introduces lossy palette quantization.
 */
class OxiPngOptimizer(
  private val nativeCodec: NativeCodecAdapter,
) {

  fun optimizeLossless(
    pngBytes: ByteArray,
    params: OxiPngParams,
  ): ByteArray {
    if (pngBytes.isEmpty()) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Empty PNG input for OxiPNG optimization"),
      )
    }
    return try {
      nativeCodec.optimizePng(
        pngBytes = pngBytes,
        optimizationLevel = params.optimizationLevel.coerceIn(0, 6),
        stripMetadata = params.stripMetadata,
        useZopfli = params.useZopfli,
      )
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during OxiPNG optimization", oom),
      )
    } catch (t: Throwable) {
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("OxiPNG optimization failed: ${t.message}", t),
      )
    }
  }

  fun optimizeLosslessFile(
    inputFile: File,
    outputFile: File,
    params: OxiPngParams,
  ): Long {
    if (!inputFile.exists() || inputFile.length() == 0L) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Empty or missing PNG file for OxiPNG optimization"),
      )
    }
    return try {
      nativeCodec.optimizePngFile(
        inputFile = inputFile,
        outputFile = outputFile,
        optimizationLevel = params.optimizationLevel.coerceIn(0, 6),
        stripMetadata = params.stripMetadata,
        useZopfli = params.useZopfli,
      )
    } catch (oom: OutOfMemoryError) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during OxiPNG file optimization", oom),
      )
    } catch (t: Throwable) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("OxiPNG file optimization failed: ${t.message}", t),
      )
    }
  }
}
