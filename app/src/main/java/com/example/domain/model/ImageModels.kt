package com.example.domain.model

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes

enum class PaletteSeed(val displayName: String) {
  INDIGO("Periwinkle Indigo"),
  SAGE("Sage Green"),
  TERRACOTTA("Terracotta Rose"),
  OCEAN("Ocean Blue"),
}

enum class DetectedImageFormat(
  val label: String,
  val mimeType: String,
  val extension: String,
  val isSupported: Boolean = true,
) {
  JPEG("JPEG", "image/jpeg", "jpg"),
  PNG("PNG", "image/png", "png"),
  WEBP_STATIC("WebP", "image/webp", "webp"),
  WEBP_ANIMATED("Animated WebP", "image/webp", "webp"),
  HEIF("HEIC/HEIF", "image/heif", "heic"),
  UNSUPPORTED("Unsupported", "application/octet-stream", "bin", isSupported = false),
}

enum class CodecEngineType(
  val displayName: String,
  val shortTag: String,
) {
  MOZJPEG("MozJPEG", "MozJPEG"),
  OXIPNG("OxiPNG", "OxiPNG"),
  LIBWEBP("libwebp", "libwebp"),
  ORIGINAL_PASSTHROUGH("Original Retained", "Original"),
}

enum class CompressionMode(
  val label: String,
  val shortLabel: String,
  val description: String,
) {
  SMART(
    label = "Smart Mode",
    shortLabel = "Smart",
    description = "Auto-tunes MozJPEG, OxiPNG, or libwebp based on format & resolution.",
  ),
  TARGET_SIZE(
    label = "Target Size",
    shortLabel = "Target KB",
    description = "Iteratively fits each photo under your exact KB/MB file cap.",
  ),
  MAXIMUM_COMPRESSION(
    label = "Maximum Compression",
    shortLabel = "Max Shrink",
    description = "Smallest output size with aggressive codec optimization.",
  ),
  BALANCED(
    label = "Balanced Compression",
    shortLabel = "Balanced",
    description = "Strong size reduction while preserving crisp visual detail.",
  ),
  HIGH_QUALITY(
    label = "High Quality",
    shortLabel = "High Q",
    description = "Near-original detail with lighter, efficient compression.",
  ),
  LOSSLESS(
    label = "Lossless Mode",
    shortLabel = "Lossless",
    description = "Zero pixel degradation: MozJPEG Huffman, OxiPNG, or lossless WebP.",
  ),
}

enum class SizeUnit(val label: String) {
  KB("KB"),
  MB("MB"),
}

enum class OutputFormat(
  val label: String,
  val extension: String,
  val mimeType: String,
  val efficiencyFactor: Double,
  val supportsLossy: Boolean,
  val supportsAlpha: Boolean,
  val summary: String,
) {
  AUTO(
    label = "Auto",
    extension = "auto",
    mimeType = "image/*",
    efficiencyFactor = 0.88,
    supportsLossy = true,
    supportsAlpha = true,
    summary = "Smart match: JPEG/HEIC→MozJPEG, PNG→OxiPNG, WebP→libwebp",
  ),
  JPEG(
    label = "JPEG",
    extension = "jpg",
    mimeType = "image/jpeg",
    efficiencyFactor = 1.0,
    supportsLossy = true,
    supportsAlpha = false,
    summary = "MozJPEG progressive & trellis encoding for universal compatibility",
  ),
  PNG(
    label = "PNG",
    extension = "png",
    mimeType = "image/png",
    efficiencyFactor = 1.25,
    supportsLossy = false,
    supportsAlpha = true,
    summary = "OxiPNG strictly lossless filtering & DEFLATE with exact alpha",
  ),
  WEBP(
    label = "WebP",
    extension = "webp",
    mimeType = "image/webp",
    efficiencyFactor = 0.76,
    supportsLossy = true,
    supportsAlpha = true,
    summary = "libwebp lossy & lossless static encoding with full alpha support",
  ),
}

enum class ExifMode(
  val label: String,
  val shortLabel: String,
  val description: String,
) {
  PRESERVE_ALL(
    label = "Preserve All EXIF",
    shortLabel = "Keep All",
    description = "Retains camera specs, timestamps, author tags, and GPS coordinates.",
  ),
  STRIP_SENSITIVE(
    label = "Strip Location & Device",
    shortLabel = "Safe Strip",
    description = "Removes GPS coordinates and camera hardware while keeping title and date.",
  ),
  STRIP_ALL(
    label = "Remove All Metadata",
    shortLabel = "Strip All",
    description = "Strips all EXIF, GPS, and camera tags to save 15–45 KB per photo.",
  ),
}

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

enum class MetadataPreset(
  val label: String,
  val description: String,
  val flags: MetadataKeepFlags,
) {
  STRIP_FOR_FORMS(
    label = "Strip All for Forms (Max Savings)",
    description = "Removes all EXIF, GPS & camera tags (saves 15–45 KB)",
    flags = MetadataKeepFlags(
      description = false,
      copyright = false,
      exif = false,
      gps = false,
      camera = false,
      datetime = false,
    ),
  ),
  KEEP_ALL(
    label = "Keep All (Default)",
    description = "Keep all metadata (EXIF, camera, date, etc.)",
    flags = MetadataKeepFlags(
      description = true,
      copyright = true,
      exif = true,
      gps = false,
      camera = true,
      datetime = true,
    ),
  ),
  REMOVE_GPS_CAMERA(
    label = "Remove GPS & Camera",
    description = "Keep description & date, strip location & hardware",
    flags = MetadataKeepFlags(
      description = true,
      copyright = true,
      exif = false,
      gps = false,
      camera = false,
      datetime = true,
    ),
  ),
}

data class MetadataKeepFlags(
  val description: Boolean = false,
  val copyright: Boolean = false,
  val exif: Boolean = false,
  val gps: Boolean = false,
  val camera: Boolean = false,
  val datetime: Boolean = false,
) {
  val strippedCount: Int
    get() = listOf(description, copyright, exif, gps, camera, datetime).count { !it }

  fun toExifMode(): ExifMode = when {
    strippedCount == 6 -> ExifMode.STRIP_ALL
    !gps && !camera -> ExifMode.STRIP_SENSITIVE
    else -> ExifMode.PRESERVE_ALL
  }
}

data class ImageMetadata(
  val title: String = "",
  val author: String = "",
  val copyright: String = "",
  val dateTaken: String = "",
  val cameraModel: String = "",
  val aperture: String = "",
  val iso: String = "",
  val focalLength: String = "",
  val hasGps: Boolean = false,
  val gpsLabel: String = "",
  val stripCameraSpecs: Boolean = false,
  val estimatedExifBytes: Long = 28_400L,
)

data class AdvancedCodecSettings(
  val jpegProgressive: Boolean = true,
  val pngOptimizationLevel: Int = 3,
  val webpEffort: Int = 4,
  val webpLossless: Boolean = false,
  val allowLargerOutput: Boolean = false,
  val useCustomQualityOverride: Boolean = false,
)

data class ImageSourceItem(
  val id: String,
  val displayName: String,
  val originalSizeBytes: Long,
  val originalWidth: Int,
  val originalHeight: Int,
  val mimeType: String,
  val detectedFormat: DetectedImageFormat = DetectedImageFormat.JPEG,
  val hasAlpha: Boolean = false,
  val isAnimated: Boolean = false,
  val contentUri: Uri? = null,
  val cachedFilePath: String? = null,
  @DrawableRes val demoDrawableRes: Int? = null,
  @RawRes val demoRawRes: Int? = null,
  val isDemoAsset: Boolean = false,
  val isSelectedInGallery: Boolean = true,
  val metadata: ImageMetadata = ImageMetadata(),
)

data class CompressionConfig(
  val compressionMode: CompressionMode = CompressionMode.SMART,
  val targetSizeKB: Int = 200,
  val targetUnit: SizeUnit = SizeUnit.KB,
  val quality: Int = 80,
  val outputFormat: OutputFormat = OutputFormat.AUTO,
  val targetWidth: Int = 1920,
  val targetHeight: Int = 1440,
  val lockAspectRatio: Boolean = true,
  val autoScaleEnabled: Boolean = true,
  val exifMode: ExifMode = ExifMode.STRIP_ALL,
  val advanced: AdvancedCodecSettings = AdvancedCodecSettings(),
)

data class CompressionEstimate(
  val estimatedBytes: Long,
  val savedBytes: Long,
  val savingsPercent: Float,
  val exifBytesRemaining: Long,
  val outputWidth: Int,
  val outputHeight: Int,
  val alreadyUnderLimit: Boolean = false,
  val resolvedFormat: OutputFormat = OutputFormat.JPEG,
  val resolvedEngine: CodecEngineType = CodecEngineType.MOZJPEG,
  val engineDetail: String = "",
  val isExactMeasurement: Boolean = false,
  val previewFilePath: String? = null,
)

data class CompressionStatistics(
  val detectedInputFormat: DetectedImageFormat,
  val outputFormat: OutputFormat,
  val engineUsed: CodecEngineType,
  val originalBytes: Long,
  val compressedBytes: Long,
  val savedBytes: Long,
  val savingsPercent: Float,
  val outputWidth: Int,
  val outputHeight: Int,
  val qualityUsed: Int,
  val durationMillis: Long,
  val wasLossless: Boolean = false,
  val preservedAnimation: Boolean = false,
  val keptOriginalBecauseLarger: Boolean = false,
)

sealed class CompressionError(val userMessage: String, val cause: Throwable? = null) {
  class UnsupportedFormat(detail: String) : CompressionError(detail)
  class CorruptImage(detail: String, cause: Throwable? = null) : CompressionError(detail, cause)
  class FileTooLarge(detail: String) : CompressionError(detail)
  class InsufficientMemory(detail: String, cause: Throwable? = null) : CompressionError(detail, cause)
  class NativeCodecFailure(detail: String, cause: Throwable? = null) : CompressionError(detail, cause)
  class IoFailure(detail: String, cause: Throwable? = null) : CompressionError(detail, cause)
  class Cancelled(detail: String = "Compression cancelled by user") : CompressionError(detail)
}

data class CompressionResult(
  val imageId: String,
  val displayName: String,
  val originalBytes: Long,
  val compressedBytes: Long,
  val savedBytes: Long,
  val savingsPercent: Float,
  val detectedInputFormat: DetectedImageFormat = DetectedImageFormat.JPEG,
  val outputFormat: OutputFormat,
  val engineUsed: CodecEngineType = CodecEngineType.MOZJPEG,
  val outputWidth: Int,
  val outputHeight: Int,
  val qualityUsed: Int,
  val exifMode: ExifMode,
  val elapsedMillis: Long,
  val alreadyUnderLimit: Boolean = false,
  val wasLossless: Boolean = false,
  val preservedAnimation: Boolean = false,
  val keptOriginalBecauseLarger: Boolean = false,
  val outputFilePath: String? = null,
  val savedGalleryUri: String? = null,
  val savedToGallery: Boolean = false,
  val engineDetail: String = "",
)

sealed interface ProcessingUiState {
  data object Idle : ProcessingUiState
  data class Loading(val message: String = "Inspecting image...") : ProcessingUiState
  data class Processing(
    val progress: Float,
    val stageLabel: String,
    val currentItemIndex: Int = 1,
    val totalItems: Int = 1,
  ) : ProcessingUiState
  data class Success(val result: CompressionResult) : ProcessingUiState
  data class Error(val error: CompressionError) : ProcessingUiState
  data object Cancelled : ProcessingUiState
}

enum class BatchItemStatus {
  QUEUED,
  PROCESSING,
  COMPLETED,
  FAILED,
  CANCELLED,
}

data class BatchQueueItem(
  val image: ImageSourceItem,
  val status: BatchItemStatus = BatchItemStatus.QUEUED,
  val estimatedBytes: Long = 0L,
  val alreadyUnderLimit: Boolean = false,
  val resolvedEngine: CodecEngineType = CodecEngineType.MOZJPEG,
  val engineDetail: String = "",
  val isExactEstimate: Boolean = false,
  val isMeasuringEstimate: Boolean = false,
  val result: CompressionResult? = null,
  val errorMessage: String? = null,
)

data class RecentSessionRecord(
  val id: String,
  val imageId: String,
  val displayName: String,
  val originalBytes: Long,
  val compressedBytes: Long,
  val savingsPercent: Float,
  val format: OutputFormat,
  val engineUsed: CodecEngineType = CodecEngineType.MOZJPEG,
  val timestampLabel: String,
  val contentUri: Uri? = null,
  @DrawableRes val demoDrawableRes: Int? = null,
)

data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val paletteSeed: PaletteSeed = PaletteSeed.INDIGO,
  val useDynamicColor: Boolean = false,
  val defaultCompressionMode: CompressionMode = CompressionMode.SMART,
  val defaultTargetKB: Int = 200,
  val defaultTargetUnit: SizeUnit = SizeUnit.KB,
  val defaultQuality: Int = 80,
  val defaultFormat: OutputFormat = OutputFormat.AUTO,
  val defaultExifMode: ExifMode = ExifMode.STRIP_ALL,
  val autoScaleForTarget: Boolean = true,
  val stripMetadataInTargetMode: Boolean = true,
  val keepOriginalImages: Boolean = false,
  val preserveImageDate: Boolean = true,
)
