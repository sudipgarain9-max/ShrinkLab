package com.example.domain.engine.codecs

import com.example.domain.engine.MozJpegParams
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.model.CompressionError
import java.io.File

/**
 * Exclusive JPEG/JPG compression engine backed by native MozJPEG v4.1.5 via JNI.
 *
 * Supports:
 *  - High-efficiency lossy compression (trellis quantization, DC trellis, progressive scans)
 *    with row-by-row native RGBA->RGB streaming and direct-to-file output.
 *  - Lossless Huffman table & progressive scan transcoding directly from file to file.
 */
class MozJpegCompressor(
  private val nativeCodec: NativeCodecAdapter,
) {

  fun encodeFromRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: MozJpegParams,
  ): ByteArray {
    if (width <= 0 || height <= 0) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Invalid JPEG target dimensions: ${width}x$height"),
      )
    }
    return try {
      nativeCodec.encodeMozJpegRgba(
        rgbaBytes = rgbaBytes,
        width = width,
        height = height,
        quality = params.quality.coerceIn(1, 100),
        progressive = params.progressive,
        useMaxCompressionProfile = params.useMaxCompressionProfile,
      )
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during MozJPEG encoding", oom),
      )
    } catch (t: Throwable) {
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("MozJPEG encoding failed: ${t.message}", t),
      )
    }
  }

  fun encodeFromRgbaToFile(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: MozJpegParams,
    outputFile: File,
  ): Long {
    if (width <= 0 || height <= 0) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Invalid JPEG target dimensions: ${width}x$height"),
      )
    }
    return try {
      nativeCodec.encodeMozJpegRgbaToFile(
        rgbaBytes = rgbaBytes,
        width = width,
        height = height,
        quality = params.quality.coerceIn(1, 100),
        progressive = params.progressive,
        useMaxCompressionProfile = params.useMaxCompressionProfile,
        outputFile = outputFile,
      )
    } catch (oom: OutOfMemoryError) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during MozJPEG file encoding", oom),
      )
    } catch (t: Throwable) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("MozJPEG file encoding failed: ${t.message}", t),
      )
    }
  }

  fun optimizeLossless(
    jpegBytes: ByteArray,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): ByteArray {
    if (jpegBytes.isEmpty()) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Empty JPEG input for lossless transcoding"),
      )
    }
    return try {
      nativeCodec.losslessTranscodeMozJpeg(
        jpegBytes = jpegBytes,
        progressive = progressive,
        stripMarkers = stripMarkers,
      )
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during MozJPEG lossless transcode", oom),
      )
    } catch (t: Throwable) {
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("MozJPEG lossless transcode failed: ${t.message}", t),
      )
    }
  }

  fun optimizeLosslessFile(
    inputFile: File,
    outputFile: File,
    progressive: Boolean,
    stripMarkers: Boolean,
  ): Long {
    if (!inputFile.exists() || inputFile.length() == 0L) {
      throw CodecFailureException(
        CompressionError.CorruptImage("Empty or missing JPEG file for lossless transcoding"),
      )
    }
    return try {
      nativeCodec.losslessTranscodeMozJpegFile(
        inputFile = inputFile,
        outputFile = outputFile,
        progressive = progressive,
        stripMarkers = stripMarkers,
      )
    } catch (oom: OutOfMemoryError) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Out of memory during MozJPEG lossless file transcode", oom),
      )
    } catch (t: Throwable) {
      runCatching { outputFile.delete() }
      throw CodecFailureException(
        CompressionError.NativeCodecFailure("MozJPEG lossless file transcode failed: ${t.message}", t),
      )
    }
  }
}

class CodecFailureException(val compressionError: CompressionError) : RuntimeException(
  compressionError.userMessage,
  compressionError.cause,
)
