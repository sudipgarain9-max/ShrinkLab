package com.example.domain.engine.format

import com.example.domain.model.DetectedImageFormat
import java.io.InputStream

data class ImageInspectionResult(
  val format: DetectedImageFormat,
  val width: Int = 0,
  val height: Int = 0,
  val hasAlpha: Boolean = false,
  val isAnimated: Boolean = false,
  val isValid: Boolean = format.isSupported,
  val errorReason: String? = null,
)

/**
 * Pure binary magic-byte and container inspector for JPEG, PNG, and WebP (static & animated).
 * Never trusts file extensions or MIME labels alone.
 */
object ImageFormatDetector {

  private const val MAX_HEADER_PROBE_BYTES = 64 * 1024

  fun inspect(stream: InputStream): ImageInspectionResult {
    val header = ByteArray(MAX_HEADER_PROBE_BYTES)
    var totalRead = 0
    while (totalRead < header.size) {
      val read = stream.read(header, totalRead, header.size - totalRead)
      if (read <= 0) break
      totalRead += read
    }
    if (totalRead == 0) {
      return ImageInspectionResult(
        format = DetectedImageFormat.UNSUPPORTED,
        isValid = false,
        errorReason = "Image stream is empty",
      )
    }
    return inspect(header.copyOf(totalRead))
  }

  fun inspect(bytes: ByteArray): ImageInspectionResult {
    if (bytes.size < 4) {
      return ImageInspectionResult(
        format = DetectedImageFormat.UNSUPPORTED,
        isValid = false,
        errorReason = "File is too small (${bytes.size} bytes) to be a valid image",
      )
    }

    // 1. JPEG: FF D8 FF
    if (isJpegHeader(bytes)) {
      val dims = parseJpegDimensions(bytes)
      return ImageInspectionResult(
        format = DetectedImageFormat.JPEG,
        width = dims?.first ?: 0,
        height = dims?.second ?: 0,
        hasAlpha = false,
        isAnimated = false,
        isValid = true,
      )
    }

    // 2. PNG: 89 50 4E 47 0D 0A 1A 0A
    if (isPngHeader(bytes)) {
      return inspectPng(bytes)
    }

    // 3. WebP: RIFF....WEBP
    if (isWebPHeader(bytes)) {
      return inspectWebP(bytes)
    }

    // 4. HEIC / HEIF: ISO BMFF 'ftyp' box with heic/heix/hevc/hevx/mif1/msf1 brands
    if (isHeifHeader(bytes)) {
      return ImageInspectionResult(
        format = DetectedImageFormat.HEIF,
        width = 0,
        height = 0,
        hasAlpha = false,
        isAnimated = false,
        isValid = true,
      )
    }

    return ImageInspectionResult(
      format = DetectedImageFormat.UNSUPPORTED,
      isValid = false,
      errorReason = "Unsupported image format. Supported inputs: JPEG, PNG, WebP, and HEIC/HEIF.",
    )
  }

  private fun isJpegHeader(bytes: ByteArray): Boolean {
    return bytes.size >= 3 &&
      (bytes[0].toInt() and 0xFF) == 0xFF &&
      (bytes[1].toInt() and 0xFF) == 0xD8 &&
      (bytes[2].toInt() and 0xFF) == 0xFF
  }

  private fun isPngHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 8) return false
    val sig = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    for (i in sig.indices) {
      if ((bytes[i].toInt() and 0xFF) != sig[i]) return false
    }
    return true
  }

  private fun isWebPHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    return bytes[0] == 'R'.code.toByte() &&
      bytes[1] == 'I'.code.toByte() &&
      bytes[2] == 'F'.code.toByte() &&
      bytes[3] == 'F'.code.toByte() &&
      bytes[8] == 'W'.code.toByte() &&
      bytes[9] == 'E'.code.toByte() &&
      bytes[10] == 'B'.code.toByte() &&
      bytes[11] == 'P'.code.toByte()
  }

  private fun isHeifHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    // ISO Base Media File Format: [size:4][ftyp:4][majorBrand:4][minorVersion:4][compatBrands...]
    if (bytes[4] != 'f'.code.toByte() ||
      bytes[5] != 't'.code.toByte() ||
      bytes[6] != 'y'.code.toByte() ||
      bytes[7] != 'p'.code.toByte()
    ) {
      return false
    }
    val boxSize = readInt32BE(bytes, 0).let { raw ->
      if (raw in 12..bytes.size) raw else minOf(bytes.size, 64)
    }
    val heifBrands = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1")
    val majorBrand = String(bytes, 8, 4, Charsets.US_ASCII)
    if (majorBrand in heifBrands) return true
    var offset = 16
    while (offset + 4 <= boxSize) {
      val brand = String(bytes, offset, 4, Charsets.US_ASCII)
      if (brand in heifBrands) return true
      offset += 4
    }
    return false
  }

  private fun inspectPng(bytes: ByteArray): ImageInspectionResult {
    // IHDR chunk starts at offset 8: [length:4][IHDR:4][width:4][height:4][bitDepth:1][colorType:1]
    if (bytes.size < 26) {
      return ImageInspectionResult(
        format = DetectedImageFormat.PNG,
        isValid = false,
        errorReason = "Truncated PNG header (missing IHDR chunk)",
      )
    }
    val isIhdr = bytes[12] == 'I'.code.toByte() &&
      bytes[13] == 'H'.code.toByte() &&
      bytes[14] == 'D'.code.toByte() &&
      bytes[15] == 'R'.code.toByte()
    if (!isIhdr) {
      return ImageInspectionResult(
        format = DetectedImageFormat.PNG,
        isValid = false,
        errorReason = "Corrupt PNG: IHDR chunk not found at offset 12",
      )
    }

    val width = readInt32BE(bytes, 16)
    val height = readInt32BE(bytes, 20)
    val colorType = bytes[25].toInt() and 0xFF
    // Color types 4 (Grayscale+Alpha) and 6 (RGBA) have explicit alpha; also scan for tRNS chunk
    val hasExplicitAlpha = colorType == 4 || colorType == 6
    val hasTrns = !hasExplicitAlpha && containsAsciiChunk(bytes, "tRNS")

    if (width <= 0 || height <= 0) {
      return ImageInspectionResult(
        format = DetectedImageFormat.PNG,
        isValid = false,
        errorReason = "Invalid PNG dimensions (${width}x$height)",
      )
    }

    return ImageInspectionResult(
      format = DetectedImageFormat.PNG,
      width = width,
      height = height,
      hasAlpha = hasExplicitAlpha || hasTrns,
      isAnimated = false,
      isValid = true,
    )
  }

  private fun inspectWebP(bytes: ByteArray): ImageInspectionResult {
    if (bytes.size < 16) {
      return ImageInspectionResult(
        format = DetectedImageFormat.WEBP_STATIC,
        isValid = false,
        errorReason = "Truncated WebP container",
      )
    }

    val fourCC = String(bytes, 12, 4, Charsets.US_ASCII)
    var hasAlpha = false
    var isAnimated = false
    var width = 0
    var height = 0

    when (fourCC) {
      "VP8X" -> {
        if (bytes.size < 30) {
          return ImageInspectionResult(
            format = DetectedImageFormat.WEBP_STATIC,
            isValid = false,
            errorReason = "Truncated WebP VP8X header",
          )
        }
        val flags = bytes[20].toInt() and 0xFF
        isAnimated = (flags and 0x02) != 0
        hasAlpha = (flags and 0x10) != 0
        width = 1 + readUInt24LE(bytes, 24)
        height = 1 + readUInt24LE(bytes, 27)
        if (!isAnimated && containsAsciiChunk(bytes, "ANIM")) {
          isAnimated = true
        }
      }
      "VP8L" -> {
        if (bytes.size >= 25 && (bytes[20].toInt() and 0xFF) == 0x2F) {
          val b0 = bytes[21].toInt() and 0xFF
          val b1 = bytes[22].toInt() and 0xFF
          val b2 = bytes[23].toInt() and 0xFF
          val b3 = bytes[24].toInt() and 0xFF
          val bits = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
          width = (bits and 0x3FFF) + 1
          height = ((bits ushr 14) and 0x3FFF) + 1
          hasAlpha = ((bits ushr 28) and 0x01) != 0
        }
      }
      "VP8 " -> {
        if (bytes.size >= 30 &&
          (bytes[23].toInt() and 0xFF) == 0x9D &&
          (bytes[24].toInt() and 0xFF) == 0x01 &&
          (bytes[25].toInt() and 0xFF) == 0x2A
        ) {
          width = readUInt16LE(bytes, 26) and 0x3FFF
          height = readUInt16LE(bytes, 28) and 0x3FFF
        }
      }
      else -> {
        if (containsAsciiChunk(bytes, "ANIM")) {
          isAnimated = true
        }
      }
    }

    return ImageInspectionResult(
      format = if (isAnimated) DetectedImageFormat.WEBP_ANIMATED else DetectedImageFormat.WEBP_STATIC,
      width = width,
      height = height,
      hasAlpha = hasAlpha,
      isAnimated = isAnimated,
      isValid = true,
    )
  }

  private fun parseJpegDimensions(bytes: ByteArray): Pair<Int, Int>? {
    var i = 2
    while (i + 4 < bytes.size) {
      if ((bytes[i].toInt() and 0xFF) != 0xFF) {
        i++
        continue
      }
      while (i < bytes.size && (bytes[i].toInt() and 0xFF) == 0xFF) i++
      if (i >= bytes.size) break
      val marker = bytes[i].toInt() and 0xFF
      i++
      if (marker == 0xD9 || marker == 0xDA) break // EOI / SOS
      // Standalone markers without length payload (TEM, RST0..RST7, SOI)
      if (marker == 0x00 || marker == 0x01 || marker in 0xD0..0xD8) continue
      if (i + 2 > bytes.size) break
      val segLen = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
      if (segLen < 2 || i + segLen > bytes.size) break

      // SOF0..SOF3, SOF5..SOF7, SOF9..SOF11, SOF13..SOF15
      val isSof = (marker in 0xC0..0xC3) ||
        (marker in 0xC5..0xC7) ||
        (marker in 0xC9..0xCB) ||
        (marker in 0xCD..0xCF)
      if (isSof && i + 7 < bytes.size) {
        val h = ((bytes[i + 3].toInt() and 0xFF) shl 8) or (bytes[i + 4].toInt() and 0xFF)
        val w = ((bytes[i + 5].toInt() and 0xFF) shl 8) or (bytes[i + 6].toInt() and 0xFF)
        if (w > 0 && h > 0) return w to h
      }
      i += segLen
    }
    return null
  }

  private fun containsAsciiChunk(bytes: ByteArray, fourCC: String): Boolean {
    val target = fourCC.toByteArray(Charsets.US_ASCII)
    val limit = minOf(bytes.size, MAX_HEADER_PROBE_BYTES) - target.size
    for (i in 12..limit) {
      if (bytes[i] == target[0] &&
        bytes[i + 1] == target[1] &&
        bytes[i + 2] == target[2] &&
        bytes[i + 3] == target[3]
      ) {
        return true
      }
    }
    return false
  }

  private fun readInt32BE(b: ByteArray, offset: Int): Int {
    return ((b[offset].toInt() and 0xFF) shl 24) or
      ((b[offset + 1].toInt() and 0xFF) shl 16) or
      ((b[offset + 2].toInt() and 0xFF) shl 8) or
      (b[offset + 3].toInt() and 0xFF)
  }

  private fun readUInt24LE(b: ByteArray, offset: Int): Int {
    return (b[offset].toInt() and 0xFF) or
      ((b[offset + 1].toInt() and 0xFF) shl 8) or
      ((b[offset + 2].toInt() and 0xFF) shl 16)
  }

  private fun readUInt16LE(b: ByteArray, offset: Int): Int {
    return (b[offset].toInt() and 0xFF) or
      ((b[offset + 1].toInt() and 0xFF) shl 8)
  }
}
