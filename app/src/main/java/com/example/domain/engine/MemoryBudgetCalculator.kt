package com.example.domain.engine

import android.graphics.Bitmap
import com.example.domain.model.CompressionMode
import com.example.domain.model.OutputFormat
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class DecodePlan(
  val targetWidth: Int,
  val targetHeight: Int,
  val inSampleSize: Int,
  val useRgb565: Boolean,
  val estimatedDecodeBytes: Long,
  val clampedByMemoryBudget: Boolean,
)

/**
 * Overflow-safe memory budget, power-of-two downsampling, and Bitmap configuration planner.
 * Pure Kotlin (no native calls) so every edge case (panoramas, 50MP+ photos, integer overflow,
 * low-RAM devices) is deterministically unit-testable on the JVM.
 */
object MemoryBudgetCalculator {

  const val MIN_BUDGET_BYTES: Long = 12L * 1024L * 1024L // 12 MB floor
  const val MAX_BUDGET_BYTES: Long = 64L * 1024L * 1024L // 64 MB per-image ceiling
  const val MAX_SAFE_DIMENSION: Int = 16_384

  /**
   * Computes pixel count using 64-bit arithmetic to avoid 32-bit integer overflow on huge images.
   * Returns -1L if dimensions are invalid or exceed safe bounds.
   */
  fun safePixelCount(width: Int, height: Int): Long {
    if (width <= 0 || height <= 0) return -1L
    val w = width.toLong()
    val h = height.toLong()
    if (w > Long.MAX_VALUE / h) return -1L
    return w * h
  }

  /**
   * Estimates decoded pixel buffer bytes using overflow-safe 64-bit multiplication.
   * Returns Long.MAX_VALUE on overflow.
   */
  fun estimateDecodeBytes(width: Int, height: Int, bytesPerPixel: Int = 4): Long {
    val pixels = safePixelCount(width, height)
    if (pixels <= 0L || bytesPerPixel <= 0) return 0L
    val bpp = bytesPerPixel.toLong()
    if (pixels > Long.MAX_VALUE / bpp) return Long.MAX_VALUE
    return pixels * bpp
  }

  /**
   * Calculates the single-image decode memory budget based on available JVM heap.
   * Uses 25% of max heap clamped to [12 MB, 64 MB] so batch workers and UI remain responsive.
   */
  fun resolveDecodeBudgetBytes(
    maxHeapBytes: Long = Runtime.getRuntime().maxMemory(),
  ): Long {
    if (maxHeapBytes <= 0L) return MIN_BUDGET_BYTES
    val quarterHeap = maxHeapBytes / 4L
    return quarterHeap.coerceIn(MIN_BUDGET_BYTES, MAX_BUDGET_BYTES)
  }

  /**
   * Determines whether RGB_565 (2 bytes/pixel) is safe and beneficial for decoding.
   * RGB_565 is NEVER enabled automatically for every image:
   *  - Never used if the image has alpha transparency.
   *  - Never used for lossless output or PNG output.
   *  - Only used when opaque AND either Maximum Compression mode is active or
   *    ARGB_8888 decode would exceed 85% of the per-image memory budget.
   */
  fun shouldUseRgb565(
    hasAlpha: Boolean,
    outputFormat: OutputFormat,
    mode: CompressionMode,
    estimatedArgbBytes: Long,
    memoryBudgetBytes: Long,
  ): Boolean {
    if (hasAlpha) return false
    if (outputFormat == OutputFormat.PNG) return false
    if (mode == CompressionMode.LOSSLESS || mode == CompressionMode.HIGH_QUALITY) return false
    if (mode == CompressionMode.MAXIMUM_COMPRESSION) return true
    return estimatedArgbBytes > (memoryBudgetBytes * 85L) / 100L
  }

  /**
   * Fits target dimensions within both [MAX_SAFE_DIMENSION] and [memoryBudgetBytes]
   * while preserving aspect ratio (handles 50 MP+ photos and ultra-wide panoramas).
   */
  fun fitDimensionsWithinBudget(
    requestedWidth: Int,
    requestedHeight: Int,
    bytesPerPixel: Int,
    memoryBudgetBytes: Long,
  ): Triple<Int, Int, Boolean> {
    var w = requestedWidth.coerceIn(1, MAX_SAFE_DIMENSION)
    var h = requestedHeight.coerceIn(1, MAX_SAFE_DIMENSION)
    var clamped = (w != requestedWidth || h != requestedHeight)

    val safeBudget = memoryBudgetBytes.coerceAtLeast(1L * 1024L * 1024L)
    val maxPixels = (safeBudget / bytesPerPixel.coerceAtLeast(2).toLong()).coerceAtLeast(1L)
    val currentPixels = safePixelCount(w, h)
    if (currentPixels > maxPixels) {
      val scale = sqrt(maxPixels.toDouble() / currentPixels.toDouble())
      w = max(1, floor(w * scale).toInt())
      h = max(1, floor(h * scale).toInt())
      clamped = true
    }
    return Triple(w, h, clamped)
  }

  /**
   * Computes the largest power-of-two BitmapFactory.Options.inSampleSize that keeps decoded
   * dimensions at or above [targetWidth] x [targetHeight], guarding against integer overflow.
   */
  fun calculateInSampleSize(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
  ): Int {
    if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return 1
    var sampleSize = 1
    val reqW = targetWidth.coerceAtLeast(1)
    val reqH = targetHeight.coerceAtLeast(1)
    while (sampleSize <= 512) {
      val next = sampleSize * 2
      if ((sourceWidth / next) >= reqW && (sourceHeight / next) >= reqH) {
        sampleSize = next
      } else {
        break
      }
    }
    return sampleSize
  }

  /**
   * Builds a complete, memory-safe [DecodePlan] for decoding an image to [requestedWidth] x [requestedHeight].
   */
  fun buildDecodePlan(
    orientedSourceWidth: Int,
    orientedSourceHeight: Int,
    requestedWidth: Int,
    requestedHeight: Int,
    hasAlpha: Boolean,
    outputFormat: OutputFormat,
    mode: CompressionMode,
    memoryBudgetBytes: Long = resolveDecodeBudgetBytes(),
  ): DecodePlan {
    val safeSrcW = orientedSourceWidth.coerceAtLeast(1)
    val safeSrcH = orientedSourceHeight.coerceAtLeast(1)
    val initialReqW = requestedWidth.coerceIn(1, safeSrcW)
    val initialReqH = requestedHeight.coerceIn(1, safeSrcH)

    val rawArgbEstimate = estimateDecodeBytes(initialReqW, initialReqH, 4)
    val useRgb565 = shouldUseRgb565(
      hasAlpha = hasAlpha,
      outputFormat = outputFormat,
      mode = mode,
      estimatedArgbBytes = rawArgbEstimate,
      memoryBudgetBytes = memoryBudgetBytes,
    )
    // Native encoders still require RGBA8888 output buffer (4 B/px), so keep final pixel count
    // within budget for the RGBA buffer while allowing RGB_565 to halve intermediate Bitmap RAM.
    val (fitW, fitH, clamped) = fitDimensionsWithinBudget(
      requestedWidth = initialReqW,
      requestedHeight = initialReqH,
      bytesPerPixel = 4,
      memoryBudgetBytes = memoryBudgetBytes,
    )
    val sampleSize = calculateInSampleSize(safeSrcW, safeSrcH, fitW, fitH)
    val decodeBpp = if (useRgb565) 2 else 4
    val estimatedDecodeBytes = estimateDecodeBytes(
      width = max(1, safeSrcW / sampleSize),
      height = max(1, safeSrcH / sampleSize),
      bytesPerPixel = decodeBpp,
    )
    return DecodePlan(
      targetWidth = fitW,
      targetHeight = fitH,
      inSampleSize = sampleSize,
      useRgb565 = useRgb565,
      estimatedDecodeBytes = estimatedDecodeBytes,
      clampedByMemoryBudget = clamped,
    )
  }

  fun preferredBitmapConfig(plan: DecodePlan): Bitmap.Config {
    return if (plan.useRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
  }

  /**
   * Recommends bounded batch worker concurrency (1..3) based on device heap and CPU cores
   * so simultaneous full-res decodes never exhaust memory on budget devices.
   */
  fun recommendedBatchConcurrency(
    maxHeapBytes: Long = Runtime.getRuntime().maxMemory(),
    availableProcessors: Int = Runtime.getRuntime().availableProcessors(),
  ): Int {
    val cpuCap = max(1, min(3, availableProcessors / 2))
    val memCap = when {
      maxHeapBytes < 192L * 1024L * 1024L -> 1
      maxHeapBytes < 384L * 1024L * 1024L -> 2
      else -> 3
    }
    return min(cpuCap, memCap).coerceIn(1, 3)
  }
}
