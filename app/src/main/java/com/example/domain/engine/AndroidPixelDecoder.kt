package com.example.domain.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.domain.engine.codecs.CodecFailureException
import com.example.domain.engine.format.ImageFormatDetector
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionMode
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.OutputFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

data class DecodedRgbaImage(
  val rgbaBytes: ByteArray,
  val width: Int,
  val height: Int,
  val hasAlpha: Boolean,
)

/**
 * Memory-safe pixel decode / raw PNG encode bridge supporting both file-backed (preferred,
 * zero full-file ByteArray in heap) and byte-array paths (for JVM unit tests and small buffers).
 */
interface PixelImageBridge {
  fun probeOrientedBounds(sourceBytes: ByteArray): Pair<Int, Int>? = null

  fun probeOrientedBounds(sourceFile: File): Pair<Int, Int>? =
    probeOrientedBounds(sourceFile.readBytes())

  fun decodeToRgba(
    sourceBytes: ByteArray,
    targetWidth: Int,
    targetHeight: Int,
    hasAlphaHint: Boolean = false,
    outputFormat: OutputFormat = OutputFormat.JPEG,
    mode: CompressionMode = CompressionMode.SMART,
  ): DecodedRgbaImage

  fun decodeFileToRgba(
    sourceFile: File,
    targetWidth: Int,
    targetHeight: Int,
    hasAlphaHint: Boolean = false,
    outputFormat: OutputFormat = OutputFormat.JPEG,
    mode: CompressionMode = CompressionMode.SMART,
  ): DecodedRgbaImage = decodeToRgba(
    sourceBytes = sourceFile.readBytes(),
    targetWidth = targetWidth,
    targetHeight = targetHeight,
    hasAlphaHint = hasAlphaHint,
    outputFormat = outputFormat,
    mode = mode,
  )

  fun encodeRgbaToRawPng(rgba: DecodedRgbaImage): ByteArray

  fun encodeRgbaToRawPngFile(rgba: DecodedRgbaImage, outputFile: File): Long {
    val bytes = encodeRgbaToRawPng(rgba)
    FileOutputStream(outputFile).use { it.write(bytes) }
    return bytes.size.toLong()
  }
}

/**
 * Phase 3 Memory-Efficient Android Pixel Decoder:
 *  - Decodes directly from File (no full-file ByteArray in JVM heap).
 *  - Computes overflow-safe decode plan bounded by [MemoryBudgetCalculator].
 *  - Uses ImageDecoder.setTargetSize() on Android API 28+ (single native decode pass with
 *    built-in EXIF orientation & scaling).
 *  - Falls back cleanly on pre-API 28 to power-of-two BitmapFactory.inSampleSize + selective
 *    RGB_565/ARGB_8888 + single-pass combined orientation & exact scale transform.
 *  - Recycles all intermediate Bitmaps deterministically inside try/finally blocks.
 */
class AndroidPixelImageBridge(
  private val metadataProcessor: ImageMetadataProcessor,
) : PixelImageBridge {

  override fun probeOrientedBounds(sourceFile: File): Pair<Int, Int>? {
    if (!sourceFile.exists() || sourceFile.length() == 0L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      val swapped = metadataProcessor.isOrientationSwappingDimensions(sourceFile)
      return if (swapped) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      var probedW = 0
      var probedH = 0
      runCatching {
        val source = ImageDecoder.createSource(sourceFile)
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          probedW = info.size.width
          probedH = info.size.height
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          decoder.setTargetSize(probedW.coerceIn(1, 16), probedH.coerceIn(1, 16))
        }
        bmp.recycle()
      }
      if (probedW > 0 && probedH > 0) {
        val swapped = metadataProcessor.isOrientationSwappingDimensions(sourceFile)
        return if (swapped) probedH to probedW else probedW to probedH
      }
    }
    return null
  }

  override fun probeOrientedBounds(sourceBytes: ByteArray): Pair<Int, Int>? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      val swapped = metadataProcessor.isOrientationSwappingDimensions(sourceBytes)
      return if (swapped) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      var probedW = 0
      var probedH = 0
      runCatching {
        val source = ImageDecoder.createSource(ByteBuffer.wrap(sourceBytes))
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          probedW = info.size.width
          probedH = info.size.height
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          decoder.setTargetSize(probedW.coerceIn(1, 16), probedH.coerceIn(1, 16))
        }
        bmp.recycle()
      }
      if (probedW > 0 && probedH > 0) {
        val swapped = metadataProcessor.isOrientationSwappingDimensions(sourceBytes)
        return if (swapped) probedH to probedW else probedW to probedH
      }
    }
    return null
  }

  override fun decodeFileToRgba(
    sourceFile: File,
    targetWidth: Int,
    targetHeight: Int,
    hasAlphaHint: Boolean,
    outputFormat: OutputFormat,
    mode: CompressionMode,
  ): DecodedRgbaImage {
    if (!sourceFile.exists() || sourceFile.length() == 0L) {
      throw CodecFailureException(CompressionError.CorruptImage("Source image file is missing or empty"))
    }
    val header = sourceFile.inputStream().use { ImageFormatDetector.inspect(it) }
    val hasAlpha = hasAlphaHint || header.hasAlpha
    val orientationTag = metadataProcessor.readOrientationTag(sourceFile)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
    val swapped = ImageMetadataProcessor.isDimensionSwappingOrientation(orientationTag)
    val orientedSrcW = when {
      bounds.outWidth > 0 && bounds.outHeight > 0 -> if (swapped) bounds.outHeight else bounds.outWidth
      header.width > 0 && header.height > 0 -> if (swapped) header.height else header.width
      else -> targetWidth.coerceAtLeast(1)
    }
    val orientedSrcH = when {
      bounds.outWidth > 0 && bounds.outHeight > 0 -> if (swapped) bounds.outWidth else bounds.outHeight
      header.width > 0 && header.height > 0 -> if (swapped) header.width else header.height
      else -> targetHeight.coerceAtLeast(1)
    }

    val plan = MemoryBudgetCalculator.buildDecodePlan(
      orientedSourceWidth = orientedSrcW,
      orientedSourceHeight = orientedSrcH,
      requestedWidth = targetWidth,
      requestedHeight = targetHeight,
      hasAlpha = hasAlpha,
      outputFormat = outputFormat,
      mode = mode,
    )

    val decodedBitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
      (header.format == DetectedImageFormat.HEIF || plan.targetWidth < orientedSrcW || plan.targetHeight < orientedSrcH)
    ) {
      decodeFileViaImageDecoderOrFallback(sourceFile, plan, orientationTag, bounds)
    } else {
      decodeFileViaBitmapFactory(sourceFile, plan, orientationTag, bounds)
    }

    return extractRgbaAndRecycle(decodedBitmap, plan.targetWidth, plan.targetHeight)
  }

  override fun decodeToRgba(
    sourceBytes: ByteArray,
    targetWidth: Int,
    targetHeight: Int,
    hasAlphaHint: Boolean,
    outputFormat: OutputFormat,
    mode: CompressionMode,
  ): DecodedRgbaImage {
    val header = ImageFormatDetector.inspect(sourceBytes)
    val hasAlpha = hasAlphaHint || header.hasAlpha
    val orientationTag = metadataProcessor.readOrientationTag(sourceBytes)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, bounds)
    val swapped = ImageMetadataProcessor.isDimensionSwappingOrientation(orientationTag)
    val orientedSrcW = when {
      bounds.outWidth > 0 && bounds.outHeight > 0 -> if (swapped) bounds.outHeight else bounds.outWidth
      header.width > 0 && header.height > 0 -> if (swapped) header.height else header.width
      else -> targetWidth.coerceAtLeast(1)
    }
    val orientedSrcH = when {
      bounds.outWidth > 0 && bounds.outHeight > 0 -> if (swapped) bounds.outWidth else bounds.outHeight
      header.width > 0 && header.height > 0 -> if (swapped) header.width else header.height
      else -> targetHeight.coerceAtLeast(1)
    }

    val plan = MemoryBudgetCalculator.buildDecodePlan(
      orientedSourceWidth = orientedSrcW,
      orientedSourceHeight = orientedSrcH,
      requestedWidth = targetWidth,
      requestedHeight = targetHeight,
      hasAlpha = hasAlpha,
      outputFormat = outputFormat,
      mode = mode,
    )

    val decodedBitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
      (header.format == DetectedImageFormat.HEIF || plan.targetWidth < orientedSrcW || plan.targetHeight < orientedSrcH)
    ) {
      decodeBytesViaImageDecoderOrFallback(sourceBytes, plan, orientationTag, bounds)
    } else {
      decodeBytesViaBitmapFactory(sourceBytes, plan, orientationTag, bounds)
    }

    return extractRgbaAndRecycle(decodedBitmap, plan.targetWidth, plan.targetHeight)
  }

  private fun decodeFileViaImageDecoderOrFallback(
    sourceFile: File,
    plan: DecodePlan,
    orientationTag: Int,
    bounds: BitmapFactory.Options,
  ): Bitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      return decodeFileViaBitmapFactory(sourceFile, plan, orientationTag, bounds)
    }
    return try {
      val source = ImageDecoder.createSource(sourceFile)
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = false
        if (plan.useRgb565) {
          decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
        }
        val srcW = info.size.width.coerceAtLeast(1)
        val srcH = info.size.height.coerceAtLeast(1)
        if (plan.targetWidth < srcW || plan.targetHeight < srcH) {
          decoder.setTargetSize(plan.targetWidth, plan.targetHeight)
        }
      }
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Image exceeds available decoding memory", oom),
      )
    } catch (_: Throwable) {
      // Fallback to BitmapFactory on devices/environments (e.g. Robolectric) where ImageDecoder is partial
      decodeFileViaBitmapFactory(sourceFile, plan, orientationTag, bounds)
    }
  }

  private fun decodeBytesViaImageDecoderOrFallback(
    sourceBytes: ByteArray,
    plan: DecodePlan,
    orientationTag: Int,
    bounds: BitmapFactory.Options,
  ): Bitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      return decodeBytesViaBitmapFactory(sourceBytes, plan, orientationTag, bounds)
    }
    return try {
      val source = ImageDecoder.createSource(ByteBuffer.wrap(sourceBytes))
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = false
        if (plan.useRgb565) {
          decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
        }
        val srcW = info.size.width.coerceAtLeast(1)
        val srcH = info.size.height.coerceAtLeast(1)
        if (plan.targetWidth < srcW || plan.targetHeight < srcH) {
          decoder.setTargetSize(plan.targetWidth, plan.targetHeight)
        }
      }
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Image exceeds available decoding memory", oom),
      )
    } catch (_: Throwable) {
      decodeBytesViaBitmapFactory(sourceBytes, plan, orientationTag, bounds)
    }
  }

  private fun decodeFileViaBitmapFactory(
    sourceFile: File,
    plan: DecodePlan,
    orientationTag: Int,
    bounds: BitmapFactory.Options,
  ): Bitmap {
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw CodecFailureException(CompressionError.CorruptImage("Unable to decode image bounds from file"))
    }
    val preferredConfig = MemoryBudgetCalculator.preferredBitmapConfig(plan)
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = plan.inSampleSize
      inPreferredConfig = preferredConfig
    }
    val rawBitmap = try {
      BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Image exceeds available decoding memory", oom),
      )
    } ?: throw CodecFailureException(CompressionError.CorruptImage("Corrupt or unreadable image file"))

    return metadataProcessor.applyOrientationAndScale(
      bitmap = rawBitmap,
      orientationTag = orientationTag,
      targetWidth = plan.targetWidth,
      targetHeight = plan.targetHeight,
      preferredConfig = preferredConfig,
    )
  }

  private fun decodeBytesViaBitmapFactory(
    sourceBytes: ByteArray,
    plan: DecodePlan,
    orientationTag: Int,
    bounds: BitmapFactory.Options,
  ): Bitmap {
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw CodecFailureException(CompressionError.CorruptImage("Unable to decode image bounds"))
    }
    val preferredConfig = MemoryBudgetCalculator.preferredBitmapConfig(plan)
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = plan.inSampleSize
      inPreferredConfig = preferredConfig
    }
    val rawBitmap = try {
      BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, decodeOpts)
    } catch (oom: OutOfMemoryError) {
      throw CodecFailureException(
        CompressionError.InsufficientMemory("Image exceeds available decoding memory", oom),
      )
    } ?: throw CodecFailureException(CompressionError.CorruptImage("Corrupt or unreadable image data"))

    return metadataProcessor.applyOrientationAndScale(
      bitmap = rawBitmap,
      orientationTag = orientationTag,
      targetWidth = plan.targetWidth,
      targetHeight = plan.targetHeight,
      preferredConfig = preferredConfig,
    )
  }

  private fun extractRgbaAndRecycle(
    decoded: Bitmap,
    targetWidth: Int,
    targetHeight: Int,
  ): DecodedRgbaImage {
    var working = decoded
    try {
      if (working.width != targetWidth || working.height != targetHeight) {
        val scaled = Bitmap.createScaledBitmap(working, targetWidth, targetHeight, true)
        if (scaled !== working) {
          working.recycle()
          working = scaled
        }
      }
      if (working.config != Bitmap.Config.ARGB_8888) {
        val converted = working.copy(Bitmap.Config.ARGB_8888, false)
        working.recycle()
        working = converted
      }
      val width = working.width
      val height = working.height
      val hasAlpha = working.hasAlpha()
      val requiredBytes = MemoryBudgetCalculator.estimateDecodeBytes(width, height, 4)
      if (requiredBytes <= 0L || requiredBytes > Int.MAX_VALUE.toLong()) {
        throw CodecFailureException(
          CompressionError.InsufficientMemory("Decoded RGBA buffer size exceeds addressable limit"),
        )
      }
      val buffer = ByteBuffer.allocate(requiredBytes.toInt())
      working.copyPixelsToBuffer(buffer)
      return DecodedRgbaImage(
        rgbaBytes = buffer.array(),
        width = width,
        height = height,
        hasAlpha = hasAlpha,
      )
    } finally {
      if (!working.isRecycled) {
        working.recycle()
      }
    }
  }

  override fun encodeRgbaToRawPng(rgba: DecodedRgbaImage): ByteArray {
    val bmp = Bitmap.createBitmap(rgba.width, rgba.height, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream()
    try {
      bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rgba.rgbaBytes))
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    } finally {
      bmp.recycle()
    }
    return out.toByteArray()
  }

  override fun encodeRgbaToRawPngFile(rgba: DecodedRgbaImage, outputFile: File): Long {
    val bmp = Bitmap.createBitmap(rgba.width, rgba.height, Bitmap.Config.ARGB_8888)
    try {
      bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rgba.rgbaBytes))
      FileOutputStream(outputFile).use { fos ->
        val ok = bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        if (!ok) {
          throw CodecFailureException(CompressionError.IoFailure("Failed to write intermediate PNG file"))
        }
      }
      return outputFile.length()
    } catch (t: Throwable) {
      runCatching { outputFile.delete() }
      throw t
    } finally {
      bmp.recycle()
    }
  }
}
