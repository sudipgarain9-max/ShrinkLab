package com.example.domain.engine

import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.CodecEngineType
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionMode
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ExifMode
import com.example.domain.model.OutputFormat

data class MozJpegParams(
  val quality: Int,
  val progressive: Boolean,
  val losslessTranscode: Boolean,
  val useMaxCompressionProfile: Boolean,
  val stripMarkersInLossless: Boolean,
)

data class OxiPngParams(
  val optimizationLevel: Int,
  val stripMetadata: Boolean,
  val useZopfli: Boolean,
)

data class WebPParams(
  val quality: Float,
  val lossless: Boolean,
  val effort: Int,
  val preserveAnimation: Boolean,
)

data class ResolvedCodecPlan(
  val targetFormat: OutputFormat,
  val engine: CodecEngineType,
  val mozJpeg: MozJpegParams? = null,
  val oxiPng: OxiPngParams? = null,
  val webp: WebPParams? = null,
  val summaryLabel: String,
)

/**
 * Translates high-level Smart Compression Modes, user quality (0..100), and advanced codec overrides
 * into format-appropriate parameters for MozJPEG, OxiPNG, and libwebp.
 *
 * Notice that 0..100 quality does NOT blindly map identically across formats:
 * - MozJPEG: maps to perceptual JPEG quality + trellis quantization + progressive scans (or lossless Huffman transcode).
 * - OxiPNG: strictly lossless — maps quality/mode to lossless filter/DEFLATE optimization effort (0..6) without lossy quantization.
 * - libwebp: maps to lossy quality + effort (0..6) or lossless exact mode with effort tuning.
 */
object QualityMapper {

  fun resolveTargetFormat(
    detectedFormat: DetectedImageFormat,
    requestedFormat: OutputFormat,
  ): OutputFormat {
    if (requestedFormat != OutputFormat.AUTO) return requestedFormat
    return when (detectedFormat) {
      DetectedImageFormat.JPEG -> OutputFormat.JPEG
      DetectedImageFormat.PNG -> OutputFormat.PNG
      DetectedImageFormat.WEBP_STATIC, DetectedImageFormat.WEBP_ANIMATED -> OutputFormat.WEBP
      DetectedImageFormat.HEIF -> OutputFormat.JPEG
      DetectedImageFormat.UNSUPPORTED -> OutputFormat.JPEG
    }
  }

  fun resolveEngine(targetFormat: OutputFormat): CodecEngineType {
    return when (targetFormat) {
      OutputFormat.JPEG -> CodecEngineType.MOZJPEG
      OutputFormat.PNG -> CodecEngineType.OXIPNG
      OutputFormat.WEBP -> CodecEngineType.LIBWEBP
      OutputFormat.AUTO -> CodecEngineType.MOZJPEG
    }
  }

  fun buildPlan(
    detectedFormat: DetectedImageFormat,
    config: CompressionConfig,
    width: Int,
    height: Int,
    originalBytes: Long,
    hasAlpha: Boolean,
    isAnimated: Boolean,
  ): ResolvedCodecPlan {
    val targetFormat = resolveTargetFormat(detectedFormat, config.outputFormat)
    val adv = config.advanced

    return when (targetFormat) {
      OutputFormat.JPEG, OutputFormat.AUTO -> {
        val rawParams = mapMozJpeg(
          mode = config.compressionMode,
          userQuality = config.quality,
          width = width,
          height = height,
          originalBytes = originalBytes,
          exifMode = config.exifMode,
          adv = adv,
        )
        // Lossless Huffman transcode requires a JPEG bitstream; cross-format conversions (e.g. HEIF/PNG -> JPEG)
        // decode pixels and encode with MozJPEG at Q95 when Lossless mode is requested.
        val params = if (rawParams.losslessTranscode && detectedFormat != DetectedImageFormat.JPEG) {
          rawParams.copy(losslessTranscode = false, quality = 95)
        } else {
          rawParams
        }
        val detail = if (params.losslessTranscode) {
          "MozJPEG Lossless Huffman" + if (params.progressive) " • Progressive" else ""
        } else {
          "MozJPEG Q${params.quality}" + if (params.progressive) " • Progressive" else " • Baseline"
        }
        ResolvedCodecPlan(
          targetFormat = OutputFormat.JPEG,
          engine = CodecEngineType.MOZJPEG,
          mozJpeg = params,
          summaryLabel = detail,
        )
      }

      OutputFormat.PNG -> {
        val params = mapOxiPng(
          mode = config.compressionMode,
          userQuality = config.quality,
          exifMode = config.exifMode,
          adv = adv,
        )
        val detail = "OxiPNG Lossless L${params.optimizationLevel}" +
          if (params.useZopfli) " (Zopfli)" else ""
        ResolvedCodecPlan(
          targetFormat = OutputFormat.PNG,
          engine = CodecEngineType.OXIPNG,
          oxiPng = params,
          summaryLabel = detail,
        )
      }

      OutputFormat.WEBP -> {
        val params = mapWebP(
          mode = config.compressionMode,
          userQuality = config.quality,
          width = width,
          height = height,
          originalBytes = originalBytes,
          hasAlpha = hasAlpha,
          isAnimated = isAnimated,
          adv = adv,
        )
        val detail = buildString {
          append("libwebp ")
          append(if (params.lossless) "Lossless" else "Q${params.quality.toInt()}")
          append(" • E${params.effort}")
          if (isAnimated) append(" • Animated")
        }
        ResolvedCodecPlan(
          targetFormat = OutputFormat.WEBP,
          engine = CodecEngineType.LIBWEBP,
          webp = params,
          summaryLabel = detail,
        )
      }
    }
  }

  fun mapMozJpeg(
    mode: CompressionMode,
    userQuality: Int,
    width: Int,
    height: Int,
    originalBytes: Long,
    exifMode: ExifMode,
    adv: AdvancedCodecSettings,
  ): MozJpegParams {
    val clampedUserQ = userQuality.coerceIn(10, 100)
    if (mode == CompressionMode.LOSSLESS) {
      return MozJpegParams(
        quality = 100,
        progressive = adv.jpegProgressive,
        losslessTranscode = true,
        useMaxCompressionProfile = true,
        stripMarkersInLossless = exifMode == ExifMode.STRIP_ALL,
      )
    }

    val effectiveQ = if (adv.useCustomQualityOverride && mode != CompressionMode.TARGET_SIZE) {
      clampedUserQ
    } else {
      when (mode) {
        CompressionMode.MAXIMUM_COMPRESSION -> 62
        CompressionMode.BALANCED -> 78
        CompressionMode.HIGH_QUALITY -> 90
        CompressionMode.TARGET_SIZE -> clampedUserQ
        CompressionMode.SMART -> {
          val pixels = width.toLong() * height.toLong()
          val bytesPerPixel = if (pixels > 0L) originalBytes.toDouble() / pixels.toDouble() else 0.5
          when {
            pixels >= 8_000_000L && bytesPerPixel > 0.35 -> 74
            pixels >= 4_000_000L -> 78
            bytesPerPixel < 0.18 -> 84 // Already heavily compressed; avoid double artifacts
            else -> 80
          }
        }
        CompressionMode.LOSSLESS -> 100
      }
    }

    return MozJpegParams(
      quality = effectiveQ.coerceIn(10, 100),
      progressive = adv.jpegProgressive,
      losslessTranscode = false,
      useMaxCompressionProfile = mode != CompressionMode.HIGH_QUALITY,
      stripMarkersInLossless = false,
    )
  }

  fun mapOxiPng(
    mode: CompressionMode,
    userQuality: Int,
    exifMode: ExifMode,
    adv: AdvancedCodecSettings,
  ): OxiPngParams {
    val baseLevel = when (mode) {
      CompressionMode.MAXIMUM_COMPRESSION -> 4
      CompressionMode.BALANCED -> 3
      CompressionMode.HIGH_QUALITY -> 2
      CompressionMode.LOSSLESS -> 5
      CompressionMode.TARGET_SIZE -> 4
      CompressionMode.SMART -> {
        // Map user quality slider inversely to compression effort (still 100% lossless)
        if (adv.useCustomQualityOverride) {
          when {
            userQuality <= 40 -> 5
            userQuality <= 75 -> 3
            else -> 2
          }
        } else {
          adv.pngOptimizationLevel.coerceIn(0, 6)
        }
      }
    }

    val level = if (adv.pngOptimizationLevel != 3 && mode != CompressionMode.LOSSLESS) {
      adv.pngOptimizationLevel.coerceIn(0, 6)
    } else {
      baseLevel.coerceIn(0, 6)
    }

    return OxiPngParams(
      optimizationLevel = level,
      stripMetadata = exifMode == ExifMode.STRIP_ALL,
      useZopfli = mode == CompressionMode.LOSSLESS || level >= 6,
    )
  }

  fun mapWebP(
    mode: CompressionMode,
    userQuality: Int,
    width: Int,
    height: Int,
    originalBytes: Long,
    hasAlpha: Boolean,
    isAnimated: Boolean,
    adv: AdvancedCodecSettings,
  ): WebPParams {
    val clampedUserQ = userQuality.coerceIn(10, 100).toFloat()
    val lossless = mode == CompressionMode.LOSSLESS || (adv.webpLossless && mode != CompressionMode.MAXIMUM_COMPRESSION)

    if (lossless) {
      return WebPParams(
        quality = 100f,
        lossless = true,
        effort = adv.webpEffort.coerceIn(4, 6),
        preserveAnimation = isAnimated,
      )
    }

    val effectiveQ = if (adv.useCustomQualityOverride && mode != CompressionMode.TARGET_SIZE) {
      clampedUserQ
    } else {
      when (mode) {
        CompressionMode.MAXIMUM_COMPRESSION -> 60f
        CompressionMode.BALANCED -> 76f
        CompressionMode.HIGH_QUALITY -> 90f
        CompressionMode.TARGET_SIZE -> clampedUserQ
        CompressionMode.SMART -> {
          val pixels = width.toLong() * height.toLong()
          val bytesPerPixel = if (pixels > 0L) originalBytes.toDouble() / pixels.toDouble() else 0.4
          when {
            hasAlpha && pixels <= 1_500_000L && bytesPerPixel < 0.5 -> 86f
            pixels >= 6_000_000L -> 74f
            else -> 78f
          }
        }
        CompressionMode.LOSSLESS -> 100f
      }
    }

    val effort = when (mode) {
      CompressionMode.MAXIMUM_COMPRESSION -> maxOf(adv.webpEffort, 5).coerceIn(0, 6)
      CompressionMode.HIGH_QUALITY -> adv.webpEffort.coerceIn(0, 6)
      else -> adv.webpEffort.coerceIn(0, 6)
    }

    return WebPParams(
      quality = effectiveQ.coerceIn(10f, 100f),
      lossless = false,
      effort = effort,
      preserveAnimation = isAnimated,
    )
  }
}
