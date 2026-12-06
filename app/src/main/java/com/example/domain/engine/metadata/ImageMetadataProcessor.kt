package com.example.domain.engine.metadata

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.domain.engine.MetadataEngine
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageMetadata
import com.example.domain.model.OutputFormat
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Dedicated metadata, EXIF orientation, temporary output file, and MediaStore save processor.
 * Supports file-backed and stream-backed EXIF operations so full-resolution images never need
 * to be loaded into JVM ByteArrays merely to inspect or update metadata.
 */
class ImageMetadataProcessor(
  private val context: Context?,
) : MetadataEngine {

  companion object {
    private val tempCounter = AtomicLong(0L)

    fun isDimensionSwappingOrientation(orientationTag: Int): Boolean {
      return orientationTag == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientationTag == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientationTag == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientationTag == ExifInterface.ORIENTATION_TRANSVERSE
    }

    fun orientationTagToDegrees(orientationTag: Int): Int {
      return when (orientationTag) {
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
        else -> 0
      }
    }

    /**
     * Builds a single affine Matrix that applies EXIF rotation/mirroring AND exact target
     * scaling in one pass, avoiding double full-resolution Bitmap allocations.
     */
    fun buildOrientationAndScaleMatrix(
      orientationTag: Int,
      srcWidth: Int,
      srcHeight: Int,
      targetWidth: Int,
      targetHeight: Int,
    ): Matrix {
      val matrix = Matrix()
      val cx = srcWidth / 2f
      val cy = srcHeight / 2f
      matrix.postTranslate(-cx, -cy)

      when (orientationTag) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
          matrix.postRotate(90f)
          matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
          matrix.postRotate(270f)
          matrix.postScale(-1f, 1f)
        }
      }

      val swapped = isDimensionSwappingOrientation(orientationTag)
      val orientedW = (if (swapped) srcHeight else srcWidth).coerceAtLeast(1)
      val orientedH = (if (swapped) srcWidth else srcHeight).coerceAtLeast(1)
      val scaleX = targetWidth.toFloat() / orientedW.toFloat()
      val scaleY = targetHeight.toFloat() / orientedH.toFloat()
      if (scaleX != 1f || scaleY != 1f) {
        matrix.postScale(scaleX, scaleY)
      }
      matrix.postTranslate(targetWidth / 2f, targetHeight / 2f)
      return matrix
    }
  }

  private val sensitiveTags = listOf(
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_PROCESSING_METHOD,
    ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_LENS_MAKE,
    ExifInterface.TAG_LENS_MODEL,
    ExifInterface.TAG_BODY_SERIAL_NUMBER,
    ExifInterface.TAG_CAMERA_OWNER_NAME,
    ExifInterface.TAG_SOFTWARE,
    ExifInterface.TAG_MAKER_NOTE,
  )

  private val preservableTags = listOf(
    ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_IMAGE_DESCRIPTION,
    ExifInterface.TAG_ARTIST,
    ExifInterface.TAG_COPYRIGHT,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_ISO_SPEED_RATINGS,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FLASH,
    ExifInterface.TAG_WHITE_BALANCE,
    ExifInterface.TAG_COLOR_SPACE,
  )

  private val thumbnailTags = listOf(
    ExifInterface.TAG_THUMBNAIL_IMAGE_LENGTH,
    ExifInterface.TAG_THUMBNAIL_IMAGE_WIDTH,
    ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT,
    ExifInterface.TAG_JPEG_INTERCHANGE_FORMAT_LENGTH,
  )

  override fun applyPolicy(metadata: ImageMetadata, mode: ExifMode): ImageMetadata {
    return when (mode) {
      ExifMode.PRESERVE_ALL -> metadata
      ExifMode.STRIP_SENSITIVE -> metadata.copy(
        hasGps = false,
        gpsLabel = "",
        cameraModel = "",
        aperture = "",
        iso = "",
        focalLength = "",
        stripCameraSpecs = true,
        estimatedExifBytes = (metadata.estimatedExifBytes * 0.25).toLong().coerceAtLeast(2_048L),
      )
      ExifMode.STRIP_ALL -> metadata.copy(
        title = "",
        author = "",
        copyright = "",
        dateTaken = "",
        cameraModel = "",
        aperture = "",
        iso = "",
        focalLength = "",
        hasGps = false,
        gpsLabel = "",
        stripCameraSpecs = true,
        estimatedExifBytes = 0L,
      )
    }
  }

  override fun computeExifBytes(metadata: ImageMetadata, mode: ExifMode): Long {
    val base = metadata.estimatedExifBytes.coerceAtLeast(4_096L)
    return when (mode) {
      ExifMode.PRESERVE_ALL -> {
        val gpsWeight = if (metadata.hasGps) 6_400L else 0L
        val specPenalty = if (metadata.stripCameraSpecs) 9_200L else 0L
        (base + gpsWeight - specPenalty).coerceAtLeast(4_096L)
      }
      ExifMode.STRIP_SENSITIVE -> (base * 0.22).toLong().coerceAtLeast(1_600L)
      ExifMode.STRIP_ALL -> 0L
    }
  }

  fun readExifMetadata(file: File, fallbackTitle: String): ImageMetadata {
    return runCatching {
      extractMetadataFromExif(ExifInterface(file.absolutePath), fallbackTitle)
    }.getOrElse {
      ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L)
    }
  }

  fun readExifMetadata(stream: InputStream, fallbackTitle: String): ImageMetadata {
    return runCatching {
      extractMetadataFromExif(ExifInterface(stream), fallbackTitle)
    }.getOrElse {
      ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L)
    }
  }

  fun readExifMetadata(sourceBytes: ByteArray, fallbackTitle: String): ImageMetadata {
    return runCatching {
      extractMetadataFromExif(ExifInterface(ByteArrayInputStream(sourceBytes)), fallbackTitle)
    }.getOrElse {
      ImageMetadata(title = fallbackTitle, estimatedExifBytes = 0L)
    }
  }

  private fun extractMetadataFromExif(exif: ExifInterface, fallbackTitle: String): ImageMetadata {
    val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
    val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
    val camera = listOf(make, model).filter { it.isNotEmpty() }.distinct().joinToString(" ")
    val latLong = exif.latLong
    val hasGps = latLong != null
    val gpsLabel = if (latLong != null) {
      String.format(Locale.US, "%.4f, %.4f", latLong[0], latLong[1])
    } else {
      ""
    }
    val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }.orEmpty()
    val iso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { "ISO $it" }.orEmpty()
    val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH).orEmpty()

    return ImageMetadata(
      title = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)?.takeIf { it.isNotBlank() }
        ?: fallbackTitle,
      author = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty(),
      copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty(),
      dateTaken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
        ?: exif.getAttribute(ExifInterface.TAG_DATETIME).orEmpty(),
      cameraModel = camera,
      aperture = fNum,
      iso = iso,
      focalLength = focal,
      hasGps = hasGps,
      gpsLabel = gpsLabel,
      estimatedExifBytes = if (exif.hasThumbnail()) 32_000L else 18_000L,
    )
  }

  fun readOrientationTag(file: File): Int {
    return runCatching {
      ExifInterface(file.absolutePath).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  fun readOrientationTag(stream: InputStream): Int {
    return runCatching {
      ExifInterface(stream).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  fun readOrientationTag(sourceBytes: ByteArray): Int {
    return runCatching {
      ExifInterface(ByteArrayInputStream(sourceBytes)).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  fun readOrientationDegrees(sourceBytes: ByteArray): Int =
    orientationTagToDegrees(readOrientationTag(sourceBytes))

  fun isOrientationSwappingDimensions(file: File): Boolean =
    isDimensionSwappingOrientation(readOrientationTag(file))

  fun isOrientationSwappingDimensions(sourceBytes: ByteArray): Boolean =
    isDimensionSwappingOrientation(readOrientationTag(sourceBytes))

  fun applyOrientation(bitmap: Bitmap, sourceBytes: ByteArray): Bitmap {
    val orientation = readOrientationTag(sourceBytes)
    val swapped = isDimensionSwappingOrientation(orientation)
    val targetW = if (swapped) bitmap.height else bitmap.width
    val targetH = if (swapped) bitmap.width else bitmap.height
    return applyOrientationAndScale(bitmap, orientation, targetW, targetH)
  }

  /**
   * Applies EXIF orientation AND exact target scaling in ONE single Bitmap allocation
   * instead of allocating a rotated intermediate Bitmap followed by a scaled Bitmap.
   */
  fun applyOrientationAndScale(
    bitmap: Bitmap,
    orientationTag: Int,
    targetWidth: Int,
    targetHeight: Int,
    preferredConfig: Bitmap.Config = bitmap.config ?: Bitmap.Config.ARGB_8888,
  ): Bitmap {
    val reqW = targetWidth.coerceAtLeast(1)
    val reqH = targetHeight.coerceAtLeast(1)
    val isIdentityOrientation = orientationTag == ExifInterface.ORIENTATION_NORMAL ||
      orientationTag == ExifInterface.ORIENTATION_UNDEFINED

    if (isIdentityOrientation && bitmap.width == reqW && bitmap.height == reqH) {
      return bitmap
    }

    val matrix = buildOrientationAndScaleMatrix(
      orientationTag = orientationTag,
      srcWidth = bitmap.width,
      srcHeight = bitmap.height,
      targetWidth = reqW,
      targetHeight = reqH,
    )
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      preferredConfig == Bitmap.Config.HARDWARE
    val outConfig = if (bitmap.hasAlpha() || isHardware) {
      Bitmap.Config.ARGB_8888
    } else {
      preferredConfig
    }
    val output = Bitmap.createBitmap(reqW, reqH, outConfig)
    val canvas = Canvas(output)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    canvas.drawBitmap(bitmap, matrix, paint)
    if (output !== bitmap) {
      bitmap.recycle()
    }
    return output
  }

  /**
   * Format-aware EXIF metadata writer:
   *  - JPEG: full EXIF preservation/stripping, removes embedded thumbnails when stripping,
   *    retains GPS ONLY when user chose PRESERVE_ALL with GPS enabled, preserves color space,
   *    resets orientation to NORMAL if pixels were already rotated (preventing double-rotation),
   *    and verifies post-save orientation integrity.
   *  - WebP: applies safe EXIF subset only on Android 10+ (API 29+) when supported.
   *  - PNG: skips ExifInterface rewrites (PNG metadata is handled safely by OxiPNG).
   */
  fun applyExifToOutputFile(
    sourceFile: File? = null,
    sourceBytes: ByteArray? = null,
    outputFile: File,
    outputFormat: OutputFormat,
    exifMode: ExifMode,
    editedMetadata: ImageMetadata,
    wasPixelNormalized: Boolean,
  ) {
    // PNG metadata is managed losslessly by OxiPNG; never rewrite PNG with JPEG ExifInterface.
    if (outputFormat == OutputFormat.PNG) return
    // ExifInterface WebP writing is only reliable on API 29+.
    if (outputFormat == OutputFormat.WEBP && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    if (outputFormat != OutputFormat.JPEG && outputFormat != OutputFormat.WEBP) return

    runCatching {
      val dstExif = ExifInterface(outputFile.absolutePath)

      if (exifMode == ExifMode.STRIP_ALL) {
        // Explicitly clear any residual EXIF, GPS, camera, and embedded thumbnail tags
        // (especially important for lossless JPEG transcode outputs).
        for (tag in sensitiveTags) dstExif.setAttribute(tag, null)
        for (tag in preservableTags) {
          if (tag != ExifInterface.TAG_COLOR_SPACE) {
            dstExif.setAttribute(tag, null)
          }
        }
        for (tag in thumbnailTags) dstExif.setAttribute(tag, null)
        if (wasPixelNormalized) {
          dstExif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL.toString(),
          )
        }
        dstExif.saveAttributes()
        verifyOutputOrientation(outputFile, wasPixelNormalized)
        return@runCatching
      }

      val srcExif = when {
        sourceFile != null && sourceFile.exists() -> runCatching { ExifInterface(sourceFile.absolutePath) }.getOrNull()
        sourceBytes != null && sourceBytes.isNotEmpty() -> runCatching { ExifInterface(ByteArrayInputStream(sourceBytes)) }.getOrNull()
        else -> null
      }

      if (srcExif != null) {
        for (tag in preservableTags) {
          val value = srcExif.getAttribute(tag)
          if (!value.isNullOrEmpty()) {
            dstExif.setAttribute(tag, value)
          }
        }

        if (exifMode == ExifMode.PRESERVE_ALL) {
          for (tag in sensitiveTags) {
            val isCameraTag = tag == ExifInterface.TAG_MAKE ||
              tag == ExifInterface.TAG_MODEL ||
              tag == ExifInterface.TAG_LENS_MAKE ||
              tag == ExifInterface.TAG_LENS_MODEL ||
              tag == ExifInterface.TAG_BODY_SERIAL_NUMBER
            if (editedMetadata.stripCameraSpecs && isCameraTag) {
              continue
            }
            if (!editedMetadata.hasGps && tag.startsWith("GPS")) {
              continue
            }
            val value = srcExif.getAttribute(tag)
            if (!value.isNullOrEmpty()) {
              dstExif.setAttribute(tag, value)
            }
          }
        } else if (exifMode == ExifMode.STRIP_SENSITIVE) {
          for (tag in sensitiveTags) {
            dstExif.setAttribute(tag, null)
          }
        }
      }

      // Remove embedded camera thumbnail unless full EXIF preservation is explicitly requested
      if (exifMode != ExifMode.PRESERVE_ALL) {
        for (tag in thumbnailTags) {
          dstExif.setAttribute(tag, null)
        }
      }

      // Apply user-edited metadata fields (JPEG & supported WebP EXIF)
      if (editedMetadata.title.isNotBlank()) {
        dstExif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, editedMetadata.title)
      }
      if (editedMetadata.author.isNotBlank()) {
        dstExif.setAttribute(ExifInterface.TAG_ARTIST, editedMetadata.author)
      }
      if (editedMetadata.copyright.isNotBlank()) {
        dstExif.setAttribute(ExifInterface.TAG_COPYRIGHT, editedMetadata.copyright)
      }
      if (editedMetadata.dateTaken.isNotBlank()) {
        dstExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, editedMetadata.dateTaken)
      }

      // Never copy the original EXIF orientation blindly if the pixels have already been rotated.
      dstExif.setAttribute(
        ExifInterface.TAG_ORIENTATION,
        if (wasPixelNormalized) {
          ExifInterface.ORIENTATION_NORMAL.toString()
        } else {
          srcExif?.getAttribute(ExifInterface.TAG_ORIENTATION)
            ?: ExifInterface.ORIENTATION_NORMAL.toString()
        },
      )

      dstExif.saveAttributes()
      verifyOutputOrientation(outputFile, wasPixelNormalized)
    }
  }

  /**
   * Verifies post-encode orientation so a pixel-normalized file never ends up double-rotated.
   */
  fun verifyOutputOrientation(outputFile: File, expectedNormalized: Boolean): Boolean {
    if (!expectedNormalized || !outputFile.exists()) return true
    return runCatching {
      val check = ExifInterface(outputFile.absolutePath)
      val tag = check.getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
      )
      if (tag != ExifInterface.ORIENTATION_NORMAL && tag != ExifInterface.ORIENTATION_UNDEFINED) {
        check.setAttribute(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL.toString(),
        )
        check.saveAttributes()
        false
      } else {
        true
      }
    }.getOrDefault(true)
  }

  fun createTempWorkFile(prefix: String, extension: String, subDir: String = "shrinklab_work"): File? {
    val baseDir = context?.cacheDir ?: return null
    val dir = File(baseDir, subDir).apply { mkdirs() }
    val safePrefix = prefix
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .take(28)
      .ifBlank { "tmp" }
    val seq = tempCounter.incrementAndGet()
    return File(dir, "${safePrefix}_${System.currentTimeMillis()}_${seq}.$extension")
  }

  fun createFinalOutputFile(baseName: String, extension: String): File? {
    val baseDir = context?.cacheDir ?: return null
    val dir = File(baseDir, "shrinklab_outputs").apply { mkdirs() }
    val sanitized = baseName
      .substringBeforeLast('.')
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .take(40)
      .ifBlank { "compressed" }
    val seq = tempCounter.incrementAndGet()
    return File(dir, "${sanitized}_${System.currentTimeMillis()}_${seq}.$extension")
  }

  fun writeTempOutput(bytes: ByteArray, baseName: String, extension: String): File? {
    val file = createFinalOutputFile(baseName, extension) ?: return null
    return try {
      FileOutputStream(file).use { it.write(bytes) }
      file
    } catch (t: Throwable) {
      deleteQuietly(file)
      throw t
    }
  }

  fun deleteQuietly(file: File?) {
    if (file != null) {
      runCatching {
        if (file.exists()) file.delete()
      }
    }
  }

  fun cleanupWorkFiles(maxAgeMillis: Long = 10 * 60 * 1000L) {
    val baseDir = context?.cacheDir ?: return
    val workDir = File(baseDir, "shrinklab_work")
    if (!workDir.exists()) return
    val cutoff = System.currentTimeMillis() - maxAgeMillis
    workDir.listFiles()?.forEach { file ->
      if (file.lastModified() < cutoff) {
        deleteQuietly(file)
      }
    }
  }

  fun cleanupOldTempOutputs(maxAgeMillis: Long = 30 * 60 * 1000L) {
    val appCtx = context ?: return
    val dir = File(appCtx.cacheDir, "shrinklab_outputs")
    if (!dir.exists()) return
    val cutoff = System.currentTimeMillis() - maxAgeMillis
    dir.listFiles()?.forEach { file ->
      if (file.lastModified() < cutoff) {
        deleteQuietly(file)
      }
    }
    cleanupWorkFiles()
  }

  /**
   * Saves a verified compressed temporary file into shared Pictures/ShrinkLab using Scoped Storage
   * MediaStore API (zero storage permissions required on Android 10+ API 29+).
   * Ensures atomic visibility via IS_PENDING=1 -> 0, cleans up failed entries, and avoids
   * unintended overwrites on legacy Android < Q.
   */
  fun saveOutputToGallery(
    tempFilePath: String,
    displayName: String,
    mimeType: String,
  ): Result<Uri> {
    val appCtx = context ?: return Result.failure(IllegalStateException("Context unavailable"))
    val sourceFile = File(tempFilePath)
    if (!sourceFile.exists() || sourceFile.length() == 0L) {
      return Result.failure(IllegalStateException("Compressed file is no longer available in cache"))
    }

    return runCatching {
      val safeDisplayName = sanitizeGalleryDisplayName(displayName, mimeType)
      val resolver = appCtx.contentResolver

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, safeDisplayName)
          put(MediaStore.Images.Media.MIME_TYPE, mimeType)
          put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ShrinkLab")
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: throw IllegalStateException("MediaStore failed to create output entry")

        try {
          resolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out, bufferSize = 32 * 1024) }
          } ?: throw IllegalStateException("Unable to open MediaStore output stream")

          val doneValues = ContentValues().apply {
            put(MediaStore.Images.Media.IS_PENDING, 0)
          }
          resolver.update(uri, doneValues, null, null)
          uri
        } catch (t: Throwable) {
          runCatching { resolver.delete(uri, null, null) }
          throw t
        }
      } else {
        @Suppress("DEPRECATION")
        val picturesDir = File(
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
          "ShrinkLab",
        )
        if (!picturesDir.exists()) {
          picturesDir.mkdirs()
        }
        val destFile = resolveUniqueFile(picturesDir, safeDisplayName)
        try {
          sourceFile.inputStream().use { input ->
            FileOutputStream(destFile).use { output -> input.copyTo(output, bufferSize = 32 * 1024) }
          }
        } catch (t: Throwable) {
          deleteQuietly(destFile)
          throw t
        }
        MediaScannerConnection.scanFile(appCtx, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
        FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", sourceFile)
      }
    }
  }

  internal fun sanitizeGalleryDisplayName(displayName: String, mimeType: String): String {
    val defaultExt = when (mimeType.lowercase()) {
      "image/png" -> "png"
      "image/webp" -> "webp"
      else -> "jpg"
    }
    val leaf = displayName
      .substringAfterLast('/')
      .substringAfterLast('\\')
      .replace("..", "_")
      .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
      .trim()
      .trimStart('.')
      .take(120)
    if (leaf.isBlank()) {
      return "shrinklab_${System.currentTimeMillis()}.$defaultExt"
    }
    return if (leaf.contains('.')) leaf else "$leaf.$defaultExt"
  }

  internal fun resolveUniqueFile(dir: File, displayName: String): File {
    val canonicalDir = dir.canonicalFile
    val dirPrefix = canonicalDir.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
    val safeName = sanitizeGalleryDisplayName(displayName, "image/jpeg")

    fun checkedCandidate(name: String): File {
      val candidate = File(canonicalDir, name)
      if (!candidate.canonicalPath.startsWith(dirPrefix)) {
        throw SecurityException("Rejected output filename outside Pictures/ShrinkLab")
      }
      return candidate
    }

    var candidate = checkedCandidate(safeName)
    if (!candidate.exists()) return candidate
    val base = safeName.substringBeforeLast('.', safeName)
    val ext = safeName.substringAfterLast('.', "")
    var suffix = 1
    while (candidate.exists() && suffix < 10_000) {
      val nextName = if (ext.isNotEmpty()) "${base}_($suffix).$ext" else "${base}_($suffix)"
      candidate = checkedCandidate(nextName)
      suffix++
    }
    return candidate
  }

  fun resolveShareUri(savedGalleryUri: String?, tempFilePath: String?): Uri? {
    val appCtx = context ?: return null
    if (!savedGalleryUri.isNullOrBlank()) {
      val parsed = runCatching { Uri.parse(savedGalleryUri) }.getOrNull()
      if (parsed != null) return parsed
    }
    if (!tempFilePath.isNullOrBlank()) {
      val file = File(tempFilePath)
      if (file.exists() && file.length() > 0L) {
        return runCatching {
          FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", file)
        }.getOrNull()
      }
    }
    return null
  }
}
