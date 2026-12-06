package com.example.domain.engine.format

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.domain.engine.MemoryBudgetCalculator
import com.example.domain.engine.QualityMapper
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.model.CodecEngineType
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ImageMetadata
import com.example.domain.model.OutputFormat
import java.io.File
import java.io.InputStream

/**
 * Complete metadata-first inspection snapshot produced WITHOUT allocating a full-resolution Bitmap.
 */
data class FullImageMetadataInspection(
  val format: DetectedImageFormat,
  val rawWidth: Int,
  val rawHeight: Int,
  val orientedWidth: Int,
  val orientedHeight: Int,
  val orientationTag: Int,
  val fileSizeBytes: Long,
  val hasAlpha: Boolean,
  val isAnimated: Boolean,
  val estimatedDecodeMemoryBytes: Long,
  val recommendedEngine: CodecEngineType,
  val exifMetadata: ImageMetadata,
  val isValid: Boolean,
  val errorReason: String? = null,
)

/**
 * Phase 2 Metadata-First Image Inspector.
 *
 * Reads binary headers (<= 64 KB), BitmapFactory inJustDecodeBounds, and ExifInterface directly
 * from streams or files without ever decoding full-resolution pixel buffers into RAM.
 */
class ImageMetadataInspector(
  private val metadataProcessor: ImageMetadataProcessor,
) {

  fun inspectFile(
    file: File,
    fallbackTitle: String = file.nameWithoutExtension,
  ): FullImageMetadataInspection {
    if (!file.exists() || !file.canRead()) {
      return invalidResult("Image file is inaccessible or missing")
    }
    val fileSize = file.length()
    if (fileSize <= 0L) {
      return invalidResult("Image file is empty (0 bytes)")
    }

    val header = runCatching {
      file.inputStream().use { stream -> ImageFormatDetector.inspect(stream) }
    }.getOrElse { err ->
      return invalidResult("Failed to read image header: ${err.message}")
    }

    if (!header.isValid || !header.format.isSupported) {
      return invalidResult(
        reason = header.errorReason ?: "Unsupported or corrupt image format",
        format = header.format,
        fileSizeBytes = fileSize,
      )
    }

    var rawW = header.width
    var rawH = header.height
    if (rawW <= 0 || rawH <= 0) {
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }
      if (opts.outWidth > 0 && opts.outHeight > 0) {
        rawW = opts.outWidth
        rawH = opts.outHeight
      }
    }

    if ((rawW <= 0 || rawH <= 0) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      probeHeifBoundsFromFile(file)?.let { (w, h) ->
        rawW = w
        rawH = h
      }
    }

    val orientationTag = if (header.format == DetectedImageFormat.JPEG ||
      header.format == DetectedImageFormat.HEIF ||
      header.format == DetectedImageFormat.WEBP_STATIC
    ) {
      metadataProcessor.readOrientationTag(file)
    } else {
      ExifInterface.ORIENTATION_NORMAL
    }

    val swapped = ImageMetadataProcessor.isDimensionSwappingOrientation(orientationTag)
    val orientedW = (if (swapped) rawH else rawW).coerceAtLeast(0)
    val orientedH = (if (swapped) rawW else rawH).coerceAtLeast(0)

    val exifMeta = if (header.format == DetectedImageFormat.JPEG ||
      header.format == DetectedImageFormat.HEIF ||
      header.format == DetectedImageFormat.WEBP_STATIC
    ) {
      metadataProcessor.readExifMetadata(file, fallbackTitle)
    } else {
      ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L)
    }

    return buildResult(
      header = header,
      rawW = rawW,
      rawH = rawH,
      orientedW = orientedW,
      orientedH = orientedH,
      orientationTag = orientationTag,
      fileSizeBytes = fileSize,
      exifMeta = exifMeta,
    )
  }

  fun inspectUri(
    context: Context,
    uri: Uri,
    knownSizeBytes: Long,
    fallbackTitle: String,
  ): FullImageMetadataInspection {
    val resolver = context.contentResolver
    val header = runCatching {
      resolver.openInputStream(uri)?.use { stream -> ImageFormatDetector.inspect(stream) }
    }.getOrNull() ?: return invalidResult("Unable to open selected image URI")

    if (!header.isValid || !header.format.isSupported) {
      return invalidResult(
        reason = header.errorReason ?: "Unsupported or corrupt image format",
        format = header.format,
        fileSizeBytes = knownSizeBytes,
      )
    }

    var rawW = header.width
    var rawH = header.height
    if (rawW <= 0 || rawH <= 0) {
      runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, opts)
        }
        if (opts.outWidth > 0 && opts.outHeight > 0) {
          rawW = opts.outWidth
          rawH = opts.outHeight
        }
      }
    }

    val orientationTag = runCatching {
      resolver.openInputStream(uri)?.use { stream ->
        metadataProcessor.readOrientationTag(stream)
      }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val swapped = ImageMetadataProcessor.isDimensionSwappingOrientation(orientationTag)
    val orientedW = (if (swapped) rawH else rawW).coerceAtLeast(0)
    val orientedH = (if (swapped) rawW else rawH).coerceAtLeast(0)

    val exifMeta = runCatching {
      resolver.openInputStream(uri)?.use { stream ->
        metadataProcessor.readExifMetadata(stream, fallbackTitle)
      }
    }.getOrNull() ?: ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L)

    return buildResult(
      header = header,
      rawW = rawW,
      rawH = rawH,
      orientedW = orientedW,
      orientedH = orientedH,
      orientationTag = orientationTag,
      fileSizeBytes = knownSizeBytes,
      exifMeta = exifMeta,
    )
  }

  fun inspectBytes(
    bytes: ByteArray,
    fallbackTitle: String = "Image",
  ): FullImageMetadataInspection {
    if (bytes.isEmpty()) {
      return invalidResult("Image data is empty")
    }
    val header = ImageFormatDetector.inspect(bytes)
    if (!header.isValid || !header.format.isSupported) {
      return invalidResult(
        reason = header.errorReason ?: "Unsupported or corrupt image format",
        format = header.format,
        fileSizeBytes = bytes.size.toLong(),
      )
    }

    var rawW = header.width
    var rawH = header.height
    if (rawW <= 0 || rawH <= 0) {
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }
      if (opts.outWidth > 0 && opts.outHeight > 0) {
        rawW = opts.outWidth
        rawH = opts.outHeight
      }
    }

    val orientationTag = metadataProcessor.readOrientationTag(bytes)
    val swapped = ImageMetadataProcessor.isDimensionSwappingOrientation(orientationTag)
    val orientedW = (if (swapped) rawH else rawW).coerceAtLeast(0)
    val orientedH = (if (swapped) rawW else rawH).coerceAtLeast(0)
    val exifMeta = metadataProcessor.readExifMetadata(bytes, fallbackTitle)

    return buildResult(
      header = header,
      rawW = rawW,
      rawH = rawH,
      orientedW = orientedW,
      orientedH = orientedH,
      orientationTag = orientationTag,
      fileSizeBytes = bytes.size.toLong(),
      exifMeta = exifMeta,
    )
  }

  fun inspectStreamHeaderOnly(
    stream: InputStream,
    knownSizeBytes: Long,
    fallbackTitle: String,
  ): FullImageMetadataInspection {
    val header = ImageFormatDetector.inspect(stream)
    if (!header.isValid || !header.format.isSupported) {
      return invalidResult(
        reason = header.errorReason ?: "Unsupported or corrupt image format",
        format = header.format,
        fileSizeBytes = knownSizeBytes,
      )
    }
    return buildResult(
      header = header,
      rawW = header.width,
      rawH = header.height,
      orientedW = header.width,
      orientedH = header.height,
      orientationTag = ExifInterface.ORIENTATION_NORMAL,
      fileSizeBytes = knownSizeBytes,
      exifMeta = ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L),
    )
  }

  private fun probeHeifBoundsFromFile(file: File): Pair<Int, Int>? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    var w = 0
    var h = 0
    runCatching {
      val source = ImageDecoder.createSource(file)
      val tiny = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        w = info.size.width
        h = info.size.height
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        // Decode at tiny 16x16 thumbnail solely if container header lacked dimensions (HEIC)
        decoder.setTargetSize(w.coerceIn(1, 16), h.coerceIn(1, 16))
      }
      tiny.recycle()
    }
    return if (w > 0 && h > 0) w to h else null
  }

  private fun buildResult(
    header: ImageInspectionResult,
    rawW: Int,
    rawH: Int,
    orientedW: Int,
    orientedH: Int,
    orientationTag: Int,
    fileSizeBytes: Long,
    exifMeta: ImageMetadata,
  ): FullImageMetadataInspection {
    val targetFormat = QualityMapper.resolveTargetFormat(header.format, OutputFormat.AUTO)
    val engine = QualityMapper.resolveEngine(targetFormat)
    val estimatedMemory = MemoryBudgetCalculator.estimateDecodeBytes(orientedW, orientedH, 4)
    return FullImageMetadataInspection(
      format = header.format,
      rawWidth = rawW,
      rawHeight = rawH,
      orientedWidth = orientedW,
      orientedHeight = orientedH,
      orientationTag = orientationTag,
      fileSizeBytes = fileSizeBytes,
      hasAlpha = header.hasAlpha,
      isAnimated = header.isAnimated,
      estimatedDecodeMemoryBytes = estimatedMemory,
      recommendedEngine = engine,
      exifMetadata = exifMeta,
      isValid = true,
      errorReason = null,
    )
  }

  private fun invalidResult(
    reason: String,
    format: DetectedImageFormat = DetectedImageFormat.UNSUPPORTED,
    fileSizeBytes: Long = 0L,
  ): FullImageMetadataInspection {
    return FullImageMetadataInspection(
      format = format,
      rawWidth = 0,
      rawHeight = 0,
      orientedWidth = 0,
      orientedHeight = 0,
      orientationTag = ExifInterface.ORIENTATION_NORMAL,
      fileSizeBytes = fileSizeBytes,
      hasAlpha = false,
      isAnimated = false,
      estimatedDecodeMemoryBytes = 0L,
      recommendedEngine = CodecEngineType.MOZJPEG,
      exifMetadata = ImageMetadata(),
      isValid = false,
      errorReason = reason,
    )
  }
}
