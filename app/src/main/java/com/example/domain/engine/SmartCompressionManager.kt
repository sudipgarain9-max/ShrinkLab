package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.Formatters
import com.example.domain.engine.codecs.CodecFailureException
import com.example.domain.engine.codecs.MozJpegCompressor
import com.example.domain.engine.codecs.OxiPngOptimizer
import com.example.domain.engine.codecs.WebPEncoder
import com.example.domain.engine.format.ImageFormatDetector
import com.example.domain.engine.format.ImageMetadataInspector
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.engine.nativecodec.NativeCodecBridge
import com.example.domain.model.CodecEngineType
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionEstimate
import com.example.domain.model.CompressionMode
import com.example.domain.model.CompressionResult
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageMetadata
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.OutputFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface SmartCompressionOutcome {
  data class Success(
    val outputBytes: ByteArray,
    val result: CompressionResult,
  ) : SmartCompressionOutcome

  data class Failure(val error: CompressionError) : SmartCompressionOutcome
}

/**
 * Central Lightweight, Memory-Efficient Smart Multi-Format Compression Manager.
 *
 * Pipeline:
 *  URI/File -> Metadata-First Inspection -> Format Validation (rejects animated WebP)
 *  -> Memory Budget Calculation -> Downsampled Decode -> Single-Pass Orientation & Exact Resize
 *  -> Selected Native Codec (MozJPEG / OxiPNG / libwebp) -> Disk-Backed Target-Size Search
 *  -> Format-Aware Metadata Processing -> Output Validation -> Direct-to-Disk Finalization
 */
class SmartCompressionManager(
  private val context: Context?,
  private val metadataProcessor: ImageMetadataProcessor,
  private val nativeCodec: NativeCodecAdapter = NativeCodecBridge,
  private val pixelBridge: PixelImageBridge = AndroidPixelImageBridge(metadataProcessor),
  private val maxTargetSearchAttempts: Int = DEFAULT_TARGET_SEARCH_ATTEMPTS,
) : CompressionEngine {

  companion object {
    const val MAX_INPUT_FILE_BYTES: Long = 100L * 1024L * 1024L // 100 MB safety cap
    const val MAX_PIXEL_DIMENSION: Int = MemoryBudgetCalculator.MAX_SAFE_DIMENSION
    const val DEFAULT_TARGET_SEARCH_ATTEMPTS: Int = 7
    const val ANIMATED_WEBP_REJECTION_MESSAGE: String =
      "Animated WebP images are not supported. ShrinkLab rejects animated WebP instead of flattening frames to a static image."
    private const val MAX_PREPARED_CACHE_ENTRIES: Int = 10
  }

  private data class PreparedEntry(
    val result: CompressionResult,
    val outputFilePath: String?,
    val outputBytesLength: Long,
  )

  private val preparedCacheLock = Any()
  private val preparedCache = LinkedHashMap<String, PreparedEntry>(16, 0.75f, true)

  private val mozJpeg = MozJpegCompressor(nativeCodec)
  private val oxiPng = OxiPngOptimizer(nativeCodec)
  private val webpEncoder = WebPEncoder(nativeCodec)
  private val metadataInspector = ImageMetadataInspector(metadataProcessor)

  override fun getNativeEngineVersions(): String = nativeCodec.getNativeVersionSummary()

  private fun buildCacheKey(image: ImageSourceItem, config: CompressionConfig): String {
    val metadataSig = if (config.exifMode == ExifMode.STRIP_ALL) {
      "strip"
    } else {
      image.metadata.hashCode().toString()
    }
    return buildString {
      append(image.id).append('|')
      append(image.originalSizeBytes).append('|')
      append(image.cachedFilePath.orEmpty()).append('|')
      append(image.contentUri?.toString().orEmpty()).append('|')
      append(image.demoRawRes ?: -1).append('|')
      append(image.demoDrawableRes ?: -1).append('|')
      append(config.hashCode()).append('|')
      append(config.compressionMode.name).append('|')
      append(config.targetSizeKB).append('|')
      append(config.quality).append('|')
      append(config.outputFormat.name).append('|')
      append(config.targetWidth).append('x').append(config.targetHeight).append('|')
      append(config.autoScaleEnabled).append('|')
      append(config.exifMode.name).append('|')
      append(config.advanced.hashCode()).append('|')
      append(metadataSig)
    }
  }

  private fun lookupPreparedEntry(cacheKey: String): PreparedEntry? {
    val entry = synchronized(preparedCacheLock) { preparedCache[cacheKey] } ?: return null
    val path = entry.outputFilePath
    if (path != null) {
      val file = File(path)
      if (!file.exists() || file.length() != entry.outputBytesLength) {
        synchronized(preparedCacheLock) { preparedCache.remove(cacheKey) }
        return null
      }
    }
    return entry
  }

  private fun storePreparedEntry(cacheKey: String, result: CompressionResult) {
    synchronized(preparedCacheLock) {
      preparedCache[cacheKey] = PreparedEntry(
        result = result,
        outputFilePath = result.outputFilePath,
        outputBytesLength = result.compressedBytes,
      )
      while (preparedCache.size > MAX_PREPARED_CACHE_ENTRIES) {
        val eldestKey = preparedCache.keys.firstOrNull() ?: break
        preparedCache.remove(eldestKey)
      }
    }
  }

  private fun resultToExactEstimate(
    image: ImageSourceItem,
    config: CompressionConfig,
    result: CompressionResult,
  ): CompressionEstimate {
    val exifRemaining = metadataProcessor.computeExifBytes(image.metadata, config.exifMode)
    return CompressionEstimate(
      estimatedBytes = result.compressedBytes,
      savedBytes = result.savedBytes,
      savingsPercent = result.savingsPercent,
      exifBytesRemaining = exifRemaining,
      outputWidth = result.outputWidth,
      outputHeight = result.outputHeight,
      alreadyUnderLimit = result.alreadyUnderLimit,
      resolvedFormat = result.outputFormat,
      resolvedEngine = result.engineUsed,
      engineDetail = result.engineDetail,
      isExactMeasurement = true,
      previewFilePath = result.outputFilePath,
    )
  }

  override fun estimate(image: ImageSourceItem, config: CompressionConfig): CompressionEstimate {
    val origW = image.originalWidth.coerceAtLeast(1)
    val origH = image.originalHeight.coerceAtLeast(1)
    val plan = QualityMapper.buildPlan(
      detectedFormat = image.detectedFormat,
      config = config,
      width = origW,
      height = origH,
      originalBytes = image.originalSizeBytes,
      hasAlpha = image.hasAlpha,
      isAnimated = image.isAnimated,
    )

    val exifRemaining = metadataProcessor.computeExifBytes(image.metadata, config.exifMode)

    if (image.isAnimated || image.detectedFormat == DetectedImageFormat.WEBP_ANIMATED) {
      return CompressionEstimate(
        estimatedBytes = image.originalSizeBytes,
        savedBytes = 0L,
        savingsPercent = 0f,
        exifBytesRemaining = 0L,
        outputWidth = origW,
        outputHeight = origH,
        alreadyUnderLimit = false,
        resolvedFormat = plan.targetFormat,
        resolvedEngine = CodecEngineType.LIBWEBP,
        engineDetail = "Animated WebP unsupported",
        isExactMeasurement = false,
      )
    }

    if (config.compressionMode == CompressionMode.TARGET_SIZE) {
      val targetBytes = config.targetSizeKB.toLong() * Formatters.BYTES_PER_KB
      if (image.originalSizeBytes <= targetBytes) {
        return CompressionEstimate(
          estimatedBytes = image.originalSizeBytes,
          savedBytes = 0L,
          savingsPercent = 0f,
          exifBytesRemaining = exifRemaining,
          outputWidth = origW,
          outputHeight = origH,
          alreadyUnderLimit = true,
          resolvedFormat = plan.targetFormat,
          resolvedEngine = CodecEngineType.ORIGINAL_PASSTHROUGH,
          engineDetail = "Already ≤ target • Original kept",
          isExactMeasurement = false,
        )
      }

      val estimatedFinal = min(image.originalSizeBytes, targetBytes).coerceAtLeast(4_000L)
      val ratio = estimatedFinal.toDouble() / image.originalSizeBytes.coerceAtLeast(1L).toDouble()
      val scaleFactor = if (config.autoScaleEnabled && ratio < 0.25) {
        kotlin.math.sqrt(ratio / 0.25).coerceIn(0.35, 1.0)
      } else {
        1.0
      }
      val outW = (origW * scaleFactor).roundToInt().coerceAtLeast(64)
      val outH = (origH * scaleFactor).roundToInt().coerceAtLeast(64)
      val saved = (image.originalSizeBytes - estimatedFinal).coerceAtLeast(0L)
      val pct = (saved.toDouble() / image.originalSizeBytes.coerceAtLeast(1L).toDouble() * 100.0).toFloat()

      return CompressionEstimate(
        estimatedBytes = estimatedFinal,
        savedBytes = saved,
        savingsPercent = pct.coerceIn(0f, 99f),
        exifBytesRemaining = exifRemaining,
        outputWidth = outW,
        outputHeight = outH,
        alreadyUnderLimit = false,
        resolvedFormat = plan.targetFormat,
        resolvedEngine = plan.engine,
        engineDetail = "${plan.engine.displayName} Target Loop (${outW}×$outH)",
        isExactMeasurement = false,
      )
    }

    val minBoundW = min(64, origW)
    val minBoundH = min(64, origH)
    val targetW = config.targetWidth.coerceIn(minBoundW, origW)
    val targetH = config.targetHeight.coerceIn(minBoundH, origH)
    val pixelScale = (targetW.toDouble() * targetH.toDouble()) / (origW.toDouble() * origH.toDouble())

    val compressionRatio = when (plan.engine) {
      CodecEngineType.MOZJPEG -> {
        val p = plan.mozJpeg!!
        if (p.losslessTranscode) 0.91 else (0.14 + (p.quality / 100.0) * 0.68)
      }
      CodecEngineType.OXIPNG -> {
        val lvl = plan.oxiPng!!.optimizationLevel
        (0.86 - lvl * 0.025).coerceIn(0.68, 0.94)
      }
      CodecEngineType.LIBWEBP -> {
        val p = plan.webp!!
        if (p.lossless) 0.82 else (0.12 + (p.quality / 100.0) * 0.56)
      }
      CodecEngineType.ORIGINAL_PASSTHROUGH -> 1.0
    }

    val rawEstimate = (image.originalSizeBytes * pixelScale * compressionRatio).toLong() + exifRemaining
    val bounded = if (!config.advanced.allowLargerOutput) {
      min(rawEstimate, image.originalSizeBytes)
    } else {
      rawEstimate
    }.coerceAtLeast(2_048L)

    val saved = image.originalSizeBytes - bounded
    val pct = if (image.originalSizeBytes > 0L) {
      (saved.toDouble() / image.originalSizeBytes.toDouble() * 100.0).toFloat()
    } else {
      0f
    }

    return CompressionEstimate(
      estimatedBytes = bounded,
      savedBytes = saved,
      savingsPercent = pct.coerceIn(-100f, 99f),
      exifBytesRemaining = exifRemaining,
      outputWidth = targetW,
      outputHeight = targetH,
      alreadyUnderLimit = false,
      resolvedFormat = plan.targetFormat,
      resolvedEngine = plan.engine,
      engineDetail = plan.summaryLabel,
    )
  }

  private class DownstreamEmitException(cause: Throwable) : RuntimeException(cause)

  override suspend fun measureExactEstimate(
    image: ImageSourceItem,
    config: CompressionConfig,
  ): CompressionEstimate? = withContext(Dispatchers.IO) {
    currentCoroutineContext().ensureActive()
    if (image.isAnimated || image.detectedFormat == DetectedImageFormat.WEBP_ANIMATED) {
      return@withContext null
    }
    val cacheKey = buildCacheKey(image, config)
    lookupPreparedEntry(cacheKey)?.let { cached ->
      return@withContext resultToExactEstimate(image, config, cached.result)
    }

    val resolved = try {
      resolveSourceFile(image)
    } catch (c: CancellationException) {
      throw c
    } catch (_: Throwable) {
      return@withContext null
    }

    try {
      val outcome = compressFileInternal(
        imageId = image.id,
        displayName = image.displayName,
        sourceFile = resolved.file,
        config = config,
        editedMetadata = image.metadata,
      )
      when (outcome) {
        is SmartCompressionOutcome.Success -> {
          storePreparedEntry(cacheKey, outcome.result)
          resultToExactEstimate(image, config, outcome.result)
        }
        is SmartCompressionOutcome.Failure -> null
      }
    } finally {
      if (resolved.isTemporary) {
        metadataProcessor.deleteQuietly(resolved.file)
      }
    }
  }

  override fun compressWithProgress(
    image: ImageSourceItem,
    config: CompressionConfig,
  ): Flow<CompressionProgressEvent> = flow {
    val cacheKey = buildCacheKey(image, config)
    val cached = lookupPreparedEntry(cacheKey)
    if (cached != null) {
      emit(CompressionProgressEvent.Progress(0.85f, "Using verified native output..."))
      emit(CompressionProgressEvent.Completed(cached.result))
      return@flow
    }

    emit(CompressionProgressEvent.Progress(0.06f, "Preparing image source..."))
    val resolved = try {
      resolveSourceFile(image)
    } catch (c: CancellationException) {
      throw c
    } catch (t: Throwable) {
      emit(
        CompressionProgressEvent.Failed(
          CompressionError.IoFailure("Failed to access source image: ${t.message}", t),
        ),
      )
      return@flow
    }

    val outcome = try {
      compressFileInternal(
        imageId = image.id,
        displayName = image.displayName,
        sourceFile = resolved.file,
        config = config,
        editedMetadata = image.metadata,
        onProgress = { frac, stage ->
          try {
            emit(CompressionProgressEvent.Progress(frac, stage))
          } catch (t: Throwable) {
            throw DownstreamEmitException(t)
          }
        },
      )
    } finally {
      if (resolved.isTemporary) {
        metadataProcessor.deleteQuietly(resolved.file)
      }
    }

    when (outcome) {
      is SmartCompressionOutcome.Success -> {
        storePreparedEntry(cacheKey, outcome.result)
        emit(CompressionProgressEvent.Completed(outcome.result))
      }
      is SmartCompressionOutcome.Failure -> emit(CompressionProgressEvent.Failed(outcome.error))
    }
  }.catch { t ->
    if (t is CancellationException) throw t
    emit(
      CompressionProgressEvent.Failed(
        CompressionError.NativeCodecFailure(
          "Compression stream error: ${t.message?.trim().orEmpty().ifBlank { t::class.java.simpleName }}",
          t,
        ),
      ),
    )
  }.flowOn(Dispatchers.IO)

  /**
   * Direct file-to-file compression entry point (zero whole-file ByteArray loads in RAM).
   */
  suspend fun compressFile(
    imageId: String,
    displayName: String,
    sourceFile: File,
    config: CompressionConfig,
    editedMetadata: ImageMetadata = ImageMetadata(),
    onProgress: suspend (Float, String) -> Unit = { _, _ -> },
  ): SmartCompressionOutcome = withContext(Dispatchers.IO) {
    compressFileInternal(
      imageId = imageId,
      displayName = displayName,
      sourceFile = sourceFile,
      config = config,
      editedMetadata = editedMetadata,
      onProgress = onProgress,
    )
  }

  /**
   * In-memory byte-array compression entry point (preserved for JVM unit tests and small buffers).
   */
  suspend fun compressBytes(
    imageId: String,
    displayName: String,
    sourceBytes: ByteArray,
    config: CompressionConfig,
    editedMetadata: ImageMetadata = ImageMetadata(),
    persistToTempFile: Boolean = false,
    onProgress: suspend (Float, String) -> Unit = { _, _ -> },
  ): SmartCompressionOutcome = withContext(Dispatchers.IO) {
    compressBytesInternal(
      imageId = imageId,
      displayName = displayName,
      sourceBytes = sourceBytes,
      config = config,
      editedMetadata = editedMetadata,
      persistToTempFile = persistToTempFile,
      onProgress = onProgress,
    )
  }

  // ---------------------------------------------------------------------------
  // Disk-Backed Direct-to-File Pipeline (Phases 2–7)
  // ---------------------------------------------------------------------------

  private suspend fun compressFileInternal(
    imageId: String,
    displayName: String,
    sourceFile: File,
    config: CompressionConfig,
    editedMetadata: ImageMetadata = ImageMetadata(),
    onProgress: suspend (Float, String) -> Unit = { _, _ -> },
  ): SmartCompressionOutcome {
    val startNs = System.nanoTime()
    val transientFiles = mutableListOf<File>()
    var finalOutputFile: File? = null

    return try {
      currentCoroutineContext().ensureActive()

      if (!sourceFile.exists() || sourceFile.length() == 0L) {
        return SmartCompressionOutcome.Failure(CompressionError.CorruptImage("Image data is empty"))
      }
      val originalSize = sourceFile.length()
      if (originalSize > MAX_INPUT_FILE_BYTES) {
        return SmartCompressionOutcome.Failure(
          CompressionError.FileTooLarge(
            "File exceeds 100 MB safety limit (${originalSize / (1024 * 1024)} MB)",
          ),
        )
      }

      onProgress(0.14f, "Inspecting metadata & format...")
      val inspection = metadataInspector.inspectFile(sourceFile, displayName.substringBeforeLast('.'))
      if (!inspection.isValid || !inspection.format.isSupported) {
        return SmartCompressionOutcome.Failure(
          if (inspection.format == DetectedImageFormat.UNSUPPORTED) {
            CompressionError.UnsupportedFormat(inspection.errorReason ?: "Unsupported image format")
          } else {
            CompressionError.CorruptImage(inspection.errorReason ?: "Corrupt image header")
          },
        )
      }

      // Confirmed policy: reject ALL animated WebP inputs cleanly (never flatten silently)
      if (inspection.isAnimated || inspection.format == DetectedImageFormat.WEBP_ANIMATED) {
        return SmartCompressionOutcome.Failure(
          CompressionError.UnsupportedFormat(ANIMATED_WEBP_REJECTION_MESSAGE),
        )
      }

      val detectedFormat = inspection.format
      val hasAlpha = inspection.hasAlpha

      val probedOriented = if (inspection.orientedWidth <= 0 || inspection.orientedHeight <= 0) {
        pixelBridge.probeOrientedBounds(sourceFile)
      } else {
        null
      }
      val srcWidth = when {
        inspection.orientedWidth > 0 -> inspection.orientedWidth
        probedOriented != null && probedOriented.first > 0 -> probedOriented.first
        else -> config.targetWidth.coerceAtLeast(1)
      }
      val srcHeight = when {
        inspection.orientedHeight > 0 -> inspection.orientedHeight
        probedOriented != null && probedOriented.second > 0 -> probedOriented.second
        else -> config.targetHeight.coerceAtLeast(1)
      }

      if (srcWidth > MAX_PIXEL_DIMENSION || srcHeight > MAX_PIXEL_DIMENSION) {
        return SmartCompressionOutcome.Failure(
          CompressionError.FileTooLarge("Image dimensions (${srcWidth}x$srcHeight) exceed 16384px limit"),
        )
      }

      val plan = QualityMapper.buildPlan(
        detectedFormat = detectedFormat,
        config = config,
        width = srcWidth,
        height = srcHeight,
        originalBytes = originalSize,
        hasAlpha = hasAlpha,
        isAnimated = false,
      )

      val isCrossFormatConversion = !matchesDetectedFormat(detectedFormat, plan.targetFormat)
      val minBoundW = min(64, srcWidth)
      val minBoundH = min(64, srcHeight)
      val requestedW = config.targetWidth.coerceIn(minBoundW, srcWidth)
      val requestedH = config.targetHeight.coerceIn(minBoundH, srcHeight)
      val needsResize = requestedW < srcWidth || requestedH < srcHeight

      val resolvedFormat = if (plan.targetFormat == OutputFormat.AUTO) {
        QualityMapper.resolveTargetFormat(detectedFormat, OutputFormat.AUTO)
      } else {
        plan.targetFormat
      }
      val ext = resolvedFormat.extension
      val outName = "${displayName.substringBeforeLast('.')}_shrink.$ext"

      metadataProcessor.cleanupOldTempOutputs()

      // Already under Target Size budget without resize/conversion -> pass through directly to disk
      if (config.compressionMode == CompressionMode.TARGET_SIZE) {
        val targetBytes = config.targetSizeKB.toLong() * Formatters.BYTES_PER_KB
        if (originalSize <= targetBytes && !isCrossFormatConversion && !needsResize) {
          onProgress(1.0f, "Already under target budget")
          val outFile = createOutputFileOrTemp(outName, ext)
          copyFileStream(sourceFile, outFile)
          finalOutputFile = outFile
          return buildFileSuccessOutcome(
            imageId = imageId,
            outName = outName,
            sourceFile = sourceFile,
            outputFile = outFile,
            originalSize = originalSize,
            detectedFormat = detectedFormat,
            outputFormat = resolvedFormat,
            engineUsed = CodecEngineType.ORIGINAL_PASSTHROUGH,
            outWidth = srcWidth,
            outHeight = srcHeight,
            qualityUsed = 100,
            exifMode = config.exifMode,
            editedMetadata = editedMetadata,
            wasLossless = true,
            keptOriginalBecauseLarger = false,
            alreadyUnderLimit = true,
            wasPixelNormalized = false,
            engineDetail = "Already ≤ target • Original retained",
            startNs = startNs,
          )
        }
      }

      currentCoroutineContext().ensureActive()

      var qualityUsed = config.quality
      var outWidth = if (needsResize) requestedW else srcWidth
      var outHeight = if (needsResize) requestedH else srcHeight
      var wasLossless = config.compressionMode == CompressionMode.LOSSLESS || resolvedFormat == OutputFormat.PNG
      var wasPixelNormalized = false
      var detailLabel = plan.summaryLabel

      val candidateFile: File = when {
        // 1. Disk-backed Target-Size iterative search loop (MozJPEG / libwebp / OxiPNG)
        config.compressionMode == CompressionMode.TARGET_SIZE -> {
          val targetBudget = config.targetSizeKB.toLong() * Formatters.BYTES_PER_KB
          val exifReserve = if (
            config.exifMode != ExifMode.STRIP_ALL &&
            resolvedFormat != OutputFormat.PNG
          ) {
            metadataProcessor.computeExifBytes(editedMetadata, config.exifMode)
              .coerceAtMost(targetBudget / 4L)
          } else {
            0L
          }
          val effectiveBudget = (targetBudget - exifReserve).coerceAtLeast(4_000L)
          val loopRes = runDiskTargetSizeLoop(
            sourceFile = sourceFile,
            detectedFormat = detectedFormat,
            plan = plan,
            resolvedFormat = resolvedFormat,
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            initialTargetW = outWidth,
            initialTargetH = outHeight,
            hasAlpha = hasAlpha,
            targetBytes = effectiveBudget,
            requestedTotalTargetBytes = targetBudget,
            autoScale = config.autoScaleEnabled,
            transientFiles = transientFiles,
            onProgress = onProgress,
          )
          qualityUsed = loopRes.qualityUsed
          outWidth = loopRes.width
          outHeight = loopRes.height
          wasLossless = loopRes.wasLossless
          wasPixelNormalized = loopRes.wasPixelNormalized
          detailLabel = loopRes.detail
          loopRes.file
        }

        // 2. JPEG -> MozJPEG lossless Huffman + progressive file-to-file transcode (zero pixel decode)
        detectedFormat == DetectedImageFormat.JPEG &&
          resolvedFormat == OutputFormat.JPEG &&
          plan.mozJpeg?.losslessTranscode == true &&
          !needsResize -> {
          onProgress(0.50f, "Lossless Huffman transcode (MozJPEG)...")
          val mp = plan.mozJpeg
          qualityUsed = 100
          wasLossless = true
          val tmp = createWorkFile("moz_lossless", ext).also { transientFiles.add(it) }
          mozJpeg.optimizeLosslessFile(
            inputFile = sourceFile,
            outputFile = tmp,
            progressive = mp.progressive,
            stripMarkers = mp.stripMarkersInLossless,
          )
          tmp
        }

        // 3. PNG -> OxiPNG direct lossless optimization (exact pixels & alpha preserved)
        detectedFormat == DetectedImageFormat.PNG &&
          resolvedFormat == OutputFormat.PNG &&
          !needsResize -> {
          onProgress(0.50f, "Optimizing PNG filters & DEFLATE (OxiPNG)...")
          val op = plan.oxiPng!!
          qualityUsed = 100
          wasLossless = true
          val tmp = createWorkFile("oxipng_opt", ext).also { transientFiles.add(it) }
          oxiPng.optimizeLosslessFile(sourceFile, tmp, op)
          tmp
        }

        // 4. Downsampled decode -> single-pass orientation/resize -> direct-to-file native encode
        else -> {
          onProgress(0.32f, "Decoding within memory budget...")
          val decoded = pixelBridge.decodeFileToRgba(
            sourceFile = sourceFile,
            targetWidth = outWidth,
            targetHeight = outHeight,
            hasAlphaHint = hasAlpha,
            outputFormat = resolvedFormat,
            mode = config.compressionMode,
          )
          outWidth = decoded.width
          outHeight = decoded.height
          wasPixelNormalized = true
          currentCoroutineContext().ensureActive()

          val tmp = createWorkFile("encoded", ext).also { transientFiles.add(it) }
          when (resolvedFormat) {
            OutputFormat.JPEG, OutputFormat.AUTO -> {
              onProgress(0.65f, "Encoding with MozJPEG...")
              val mp = plan.mozJpeg!!
              qualityUsed = mp.quality
              wasLossless = false
              mozJpeg.encodeFromRgbaToFile(decoded.rgbaBytes, decoded.width, decoded.height, mp, tmp)
            }
            OutputFormat.PNG -> {
              onProgress(0.55f, "Writing lossless PNG...")
              val rawPngFile = createWorkFile("raw_png", "png").also { transientFiles.add(it) }
              pixelBridge.encodeRgbaToRawPngFile(decoded, rawPngFile)
              currentCoroutineContext().ensureActive()
              onProgress(0.75f, "Optimizing with OxiPNG...")
              val op = plan.oxiPng!!
              qualityUsed = 100
              wasLossless = true
              try {
                oxiPng.optimizeLosslessFile(rawPngFile, tmp, op)
              } finally {
                metadataProcessor.deleteQuietly(rawPngFile)
              }
            }
            OutputFormat.WEBP -> {
              onProgress(0.65f, "Encoding with libwebp...")
              val wp = plan.webp!!
              qualityUsed = wp.quality.roundToInt()
              wasLossless = wp.lossless
              webpEncoder.encodeStaticFromRgbaToFile(decoded.rgbaBytes, decoded.width, decoded.height, wp, tmp)
            }
          }
          tmp
        }
      }

      currentCoroutineContext().ensureActive()

      // Validate encoded output file before finalizing
      val candidateSize = candidateFile.length()
      if (!candidateFile.exists() || candidateSize <= 0L) {
        return SmartCompressionOutcome.Failure(
          CompressionError.NativeCodecFailure("Native codec produced an empty output file"),
        )
      }
      val outputValidation = candidateFile.inputStream().use { ImageFormatDetector.inspect(it) }
      if (!outputValidation.isValid) {
        return SmartCompressionOutcome.Failure(
          CompressionError.NativeCodecFailure("Encoded output failed header validation"),
        )
      }

      // Guard: retain original if compressed output is larger (unless format/size changed or allowed)
      val shouldKeepOriginal = !config.advanced.allowLargerOutput &&
        !isCrossFormatConversion &&
        !needsResize &&
        candidateSize >= originalSize

      val outFile = createOutputFileOrTemp(outName, ext)
      finalOutputFile = outFile
      if (shouldKeepOriginal) {
        copyFileStream(sourceFile, outFile)
      } else {
        if (!candidateFile.renameTo(outFile)) {
          copyFileStream(candidateFile, outFile)
        }
      }

      val finalEngine = if (shouldKeepOriginal) CodecEngineType.ORIGINAL_PASSTHROUGH else plan.engine
      val finalDetail = if (shouldKeepOriginal) {
        "${plan.engine.displayName} output was larger • Original retained"
      } else {
        detailLabel
      }

      onProgress(0.92f, "Applying format-aware metadata & validating...")

      buildFileSuccessOutcome(
        imageId = imageId,
        outName = outName,
        sourceFile = sourceFile,
        outputFile = outFile,
        originalSize = originalSize,
        detectedFormat = detectedFormat,
        outputFormat = resolvedFormat,
        engineUsed = finalEngine,
        outWidth = if (shouldKeepOriginal) srcWidth else outWidth,
        outHeight = if (shouldKeepOriginal) srcHeight else outHeight,
        qualityUsed = qualityUsed,
        exifMode = config.exifMode,
        editedMetadata = editedMetadata,
        wasLossless = if (shouldKeepOriginal) true else wasLossless,
        keptOriginalBecauseLarger = shouldKeepOriginal,
        alreadyUnderLimit = false,
        wasPixelNormalized = !shouldKeepOriginal && wasPixelNormalized,
        engineDetail = finalDetail,
        startNs = startNs,
      )
    } catch (c: CancellationException) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      throw c
    } catch (d: DownstreamEmitException) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      throw d.cause ?: d
    } catch (cfe: CodecFailureException) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      SmartCompressionOutcome.Failure(cfe.compressionError)
    } catch (oom: OutOfMemoryError) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      SmartCompressionOutcome.Failure(
        CompressionError.InsufficientMemory("Out of memory while compressing image", oom),
      )
    } catch (io: IOException) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      SmartCompressionOutcome.Failure(
        CompressionError.IoFailure("I/O error during compression: ${io.message}", io),
      )
    } catch (t: Throwable) {
      metadataProcessor.deleteQuietly(finalOutputFile)
      SmartCompressionOutcome.Failure(
        CompressionError.NativeCodecFailure("Unexpected compression error: ${t.message}", t),
      )
    } finally {
      for (tmp in transientFiles) {
        if (tmp.absolutePath != finalOutputFile?.absolutePath) {
          metadataProcessor.deleteQuietly(tmp)
        }
      }
    }
  }

  private data class DiskTargetLoopResult(
    val file: File,
    val qualityUsed: Int,
    val width: Int,
    val height: Int,
    val wasLossless: Boolean,
    val wasPixelNormalized: Boolean,
    val targetAchieved: Boolean,
    val detail: String,
  )

  private suspend fun runDiskTargetSizeLoop(
    sourceFile: File,
    detectedFormat: DetectedImageFormat,
    plan: ResolvedCodecPlan,
    resolvedFormat: OutputFormat,
    srcWidth: Int,
    srcHeight: Int,
    initialTargetW: Int,
    initialTargetH: Int,
    hasAlpha: Boolean,
    targetBytes: Long,
    requestedTotalTargetBytes: Long,
    autoScale: Boolean,
    transientFiles: MutableList<File>,
    onProgress: suspend (Float, String) -> Unit,
  ): DiskTargetLoopResult {
    val ext = resolvedFormat.extension
    val maxSteps = maxTargetSearchAttempts.coerceIn(4, 10)

    // 1. Lossless PNG under Target Size (honest OxiPNG behavior: never silently convert to lossy)
    if (resolvedFormat == OutputFormat.PNG) {
      val oxiParams = plan.oxiPng!!
      var scale = 1.0
      var bestFile: File? = null
      var bestSize = Long.MAX_VALUE
      var bestW = initialTargetW
      var bestH = initialTargetH
      var achieved = false
      val maxPasses = if (autoScale) 4 else 1

      for (pass in 0 until maxPasses) {
        currentCoroutineContext().ensureActive()
        val w = (initialTargetW * scale).roundToInt().coerceAtLeast(min(64, srcWidth))
        val h = (initialTargetH * scale).roundToInt().coerceAtLeast(min(64, srcHeight))
        onProgress(0.32f + pass * 0.14f, "OxiPNG lossless pass (${w}×$h)...")

        val candidate = createWorkFile("ts_png_$pass", "png").also { transientFiles.add(it) }
        if (pass == 0 && detectedFormat == DetectedImageFormat.PNG && w == srcWidth && h == srcHeight) {
          oxiPng.optimizeLosslessFile(sourceFile, candidate, oxiParams)
        } else {
          val decoded = pixelBridge.decodeFileToRgba(
            sourceFile = sourceFile,
            targetWidth = w,
            targetHeight = h,
            hasAlphaHint = hasAlpha,
            outputFormat = OutputFormat.PNG,
            mode = CompressionMode.TARGET_SIZE,
          )
          val rawPng = createWorkFile("ts_raw_png_$pass", "png").also { transientFiles.add(it) }
          try {
            pixelBridge.encodeRgbaToRawPngFile(decoded, rawPng)
            oxiPng.optimizeLosslessFile(rawPng, candidate, oxiParams)
          } finally {
            metadataProcessor.deleteQuietly(rawPng)
          }
        }

        val size = candidate.length()
        if (size < bestSize) {
          metadataProcessor.deleteQuietly(bestFile)
          bestFile = candidate
          bestSize = size
          bestW = w
          bestH = h
        } else {
          metadataProcessor.deleteQuietly(candidate)
        }

        if (size <= targetBytes) {
          achieved = true
          break
        }
        scale *= 0.72
      }

      val finalCandidate = bestFile ?: createWorkFile("ts_png_fallback", "png").also {
        transientFiles.add(it)
        copyFileStream(sourceFile, it)
      }
      val detail = if (achieved) {
        "OxiPNG Lossless L${oxiParams.optimizationLevel} (${bestW}×$bestH)"
      } else {
        "OxiPNG Lossless L${oxiParams.optimizationLevel} • Closest ${Formatters.formatBytes(bestSize)} (PNG is lossless)"
      }
      return DiskTargetLoopResult(
        file = finalCandidate,
        qualityUsed = 100,
        width = bestW,
        height = bestH,
        wasLossless = true,
        wasPixelNormalized = bestW != srcWidth || bestH != srcHeight,
        targetAchieved = achieved,
        detail = detail,
      )
    }

    // 2. Lossy JPEG / WebP bounded binary search reusing ONE decoded buffer per resolution pass
    //    and storing ONLY the current best candidate on disk (immediately deleting discarded files).
    var scale = 1.0
    val scaleAttempts = if (autoScale) 4 else 1
    var bestOverallFile: File? = null
    var bestOverallSize = Long.MAX_VALUE
    var bestQ = 75
    var bestW = initialTargetW
    var bestH = initialTargetH
    var targetAchieved = false

    for (scalePass in 0 until scaleAttempts) {
      currentCoroutineContext().ensureActive()
      val w = (initialTargetW * scale).roundToInt().coerceAtLeast(min(64, srcWidth))
      val h = (initialTargetH * scale).roundToInt().coerceAtLeast(min(64, srcHeight))
      onProgress(0.24f + scalePass * 0.16f, "Decoding ${w}×$h for target size...")

      val decoded = pixelBridge.decodeFileToRgba(
        sourceFile = sourceFile,
        targetWidth = w,
        targetHeight = h,
        hasAlphaHint = hasAlpha,
        outputFormat = resolvedFormat,
        mode = CompressionMode.TARGET_SIZE,
      )

      var low = 12
      var high = 95
      var bestFitFile: File? = null
      var bestFitQ = low
      var bestFitSize = Long.MAX_VALUE
      var smallestFile: File? = null
      var smallestQ = low
      var smallestSize = Long.MAX_VALUE

      for (iter in 0 until maxSteps) {
        if (low > high) break
        currentCoroutineContext().ensureActive()
        val mid = (low + high) / 2
        onProgress(0.32f + scalePass * 0.15f + iter * 0.02f, "${plan.engine.displayName} Q$mid (${w}×$h)...")

        val candidate = createWorkFile("ts_${scalePass}_$iter", ext).also { transientFiles.add(it) }
        val encodedSize = encodeRgbaWithPlanToFile(decoded, plan, resolvedFormat, mid, candidate)

        var keepCandidate = false
        if (encodedSize < smallestSize) {
          if (smallestFile != null && smallestFile != bestFitFile) {
            metadataProcessor.deleteQuietly(smallestFile)
          }
          smallestFile = candidate
          smallestQ = mid
          smallestSize = encodedSize
          keepCandidate = true
        }

        if (encodedSize <= targetBytes) {
          if (bestFitFile != null && bestFitFile != smallestFile) {
            metadataProcessor.deleteQuietly(bestFitFile)
          }
          bestFitFile = candidate
          bestFitQ = mid
          bestFitSize = encodedSize
          keepCandidate = true
          low = mid + 1
        } else {
          high = mid - 1
        }

        if (!keepCandidate) {
          metadataProcessor.deleteQuietly(candidate)
        }
      }

      if (bestFitFile != null) {
        if (smallestFile != null && smallestFile != bestFitFile) {
          metadataProcessor.deleteQuietly(smallestFile)
        }
        metadataProcessor.deleteQuietly(bestOverallFile)
        bestOverallFile = bestFitFile
        bestOverallSize = bestFitSize
        bestQ = bestFitQ
        bestW = decoded.width
        bestH = decoded.height
        targetAchieved = true
        break
      }

      if (smallestFile != null) {
        if (smallestSize < bestOverallSize) {
          metadataProcessor.deleteQuietly(bestOverallFile)
          bestOverallFile = smallestFile
          bestOverallSize = smallestSize
          bestQ = smallestQ
          bestW = decoded.width
          bestH = decoded.height
        } else {
          metadataProcessor.deleteQuietly(smallestFile)
        }
      }
      scale *= 0.78
    }

    val chosenFile = bestOverallFile ?: createWorkFile("ts_fallback", ext).also {
      transientFiles.add(it)
      copyFileStream(sourceFile, it)
      bestOverallSize = it.length()
    }
    val detail = if (targetAchieved) {
      "${plan.engine.displayName} Q$bestQ • ${bestW}×$bestH"
    } else {
      "${plan.engine.displayName} Q$bestQ • Closest ${Formatters.formatBytes(bestOverallSize)} (target ${Formatters.formatBytes(requestedTotalTargetBytes)} unreachable)"
    }
    return DiskTargetLoopResult(
      file = chosenFile,
      qualityUsed = bestQ,
      width = bestW,
      height = bestH,
      wasLossless = false,
      wasPixelNormalized = true,
      targetAchieved = targetAchieved,
      detail = detail,
    )
  }

  private fun encodeRgbaWithPlanToFile(
    decoded: DecodedRgbaImage,
    plan: ResolvedCodecPlan,
    resolvedFormat: OutputFormat,
    quality: Int,
    outputFile: File,
  ): Long {
    return when (resolvedFormat) {
      OutputFormat.WEBP -> {
        val base = plan.webp ?: WebPParams(quality.toFloat(), false, 4, false)
        webpEncoder.encodeStaticFromRgbaToFile(
          rgbaBytes = decoded.rgbaBytes,
          width = decoded.width,
          height = decoded.height,
          params = base.copy(quality = quality.toFloat(), lossless = false),
          outputFile = outputFile,
        )
      }
      else -> {
        val base = plan.mozJpeg ?: MozJpegParams(quality, true, false, true, false)
        mozJpeg.encodeFromRgbaToFile(
          rgbaBytes = decoded.rgbaBytes,
          width = decoded.width,
          height = decoded.height,
          params = base.copy(quality = quality, losslessTranscode = false),
          outputFile = outputFile,
        )
      }
    }
  }

  private fun buildFileSuccessOutcome(
    imageId: String,
    outName: String,
    sourceFile: File,
    outputFile: File,
    originalSize: Long,
    detectedFormat: DetectedImageFormat,
    outputFormat: OutputFormat,
    engineUsed: CodecEngineType,
    outWidth: Int,
    outHeight: Int,
    qualityUsed: Int,
    exifMode: ExifMode,
    editedMetadata: ImageMetadata,
    wasLossless: Boolean,
    keptOriginalBecauseLarger: Boolean,
    alreadyUnderLimit: Boolean,
    wasPixelNormalized: Boolean,
    engineDetail: String,
    startNs: Long,
  ): SmartCompressionOutcome.Success {
    if (!keptOriginalBecauseLarger && !alreadyUnderLimit) {
      metadataProcessor.applyExifToOutputFile(
        sourceFile = sourceFile,
        outputFile = outputFile,
        outputFormat = outputFormat,
        exifMode = exifMode,
        editedMetadata = editedMetadata,
        wasPixelNormalized = wasPixelNormalized,
      )
    }

    // Measure finalized size directly from disk without reading the whole output file into RAM!
    val compressedBytes = outputFile.length()
    val savedBytes = originalSize - compressedBytes
    val savingsPct = if (originalSize > 0L) {
      (savedBytes.toDouble() / originalSize.toDouble() * 100.0).toFloat()
    } else {
      0f
    }
    val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)

    return SmartCompressionOutcome.Success(
      outputBytes = ByteArray(0), // Disk-backed: consumers read via result.outputFilePath
      result = CompressionResult(
        imageId = imageId,
        displayName = outName,
        originalBytes = originalSize,
        compressedBytes = compressedBytes,
        savedBytes = savedBytes,
        savingsPercent = savingsPct,
        detectedInputFormat = detectedFormat,
        outputFormat = outputFormat,
        engineUsed = engineUsed,
        outputWidth = outWidth,
        outputHeight = outHeight,
        qualityUsed = qualityUsed,
        exifMode = exifMode,
        elapsedMillis = elapsedMs,
        alreadyUnderLimit = alreadyUnderLimit,
        wasLossless = wasLossless,
        preservedAnimation = false,
        keptOriginalBecauseLarger = keptOriginalBecauseLarger,
        outputFilePath = outputFile.absolutePath,
        engineDetail = engineDetail,
      ),
    )
  }

  // ---------------------------------------------------------------------------
  // In-Memory ByteArray Path (for JVM unit tests & direct ByteArray callers)
  // ---------------------------------------------------------------------------

  private suspend fun compressBytesInternal(
    imageId: String,
    displayName: String,
    sourceBytes: ByteArray,
    config: CompressionConfig,
    editedMetadata: ImageMetadata = ImageMetadata(),
    persistToTempFile: Boolean = false,
    onProgress: suspend (Float, String) -> Unit = { _, _ -> },
  ): SmartCompressionOutcome {
    val startNs = System.nanoTime()
    return try {
      currentCoroutineContext().ensureActive()

      if (sourceBytes.isEmpty()) {
        return SmartCompressionOutcome.Failure(CompressionError.CorruptImage("Image data is empty"))
      }
      if (sourceBytes.size.toLong() > MAX_INPUT_FILE_BYTES) {
        return SmartCompressionOutcome.Failure(
          CompressionError.FileTooLarge(
            "File exceeds 100 MB safety limit (${sourceBytes.size / (1024 * 1024)} MB)",
          ),
        )
      }

      onProgress(0.18f, "Inspecting binary headers...")
      val inspection = ImageFormatDetector.inspect(sourceBytes)
      if (!inspection.isValid || !inspection.format.isSupported) {
        return SmartCompressionOutcome.Failure(
          if (inspection.format == DetectedImageFormat.UNSUPPORTED) {
            CompressionError.UnsupportedFormat(inspection.errorReason ?: "Unsupported image format")
          } else {
            CompressionError.CorruptImage(inspection.errorReason ?: "Corrupt image header")
          },
        )
      }

      // Confirmed policy: reject ALL animated WebP inputs cleanly
      if (inspection.isAnimated || inspection.format == DetectedImageFormat.WEBP_ANIMATED) {
        return SmartCompressionOutcome.Failure(
          CompressionError.UnsupportedFormat(ANIMATED_WEBP_REJECTION_MESSAGE),
        )
      }

      val detectedFormat = inspection.format
      val hasAlpha = inspection.hasAlpha
      val probedOriented = if (inspection.width <= 0 || inspection.height <= 0 ||
        detectedFormat == DetectedImageFormat.HEIF ||
        detectedFormat == DetectedImageFormat.JPEG
      ) {
        pixelBridge.probeOrientedBounds(sourceBytes)
      } else {
        null
      }

      val srcWidth = when {
        probedOriented != null && probedOriented.first > 0 -> probedOriented.first
        inspection.width > 0 -> inspection.width
        else -> config.targetWidth.coerceAtLeast(1)
      }
      val srcHeight = when {
        probedOriented != null && probedOriented.second > 0 -> probedOriented.second
        inspection.height > 0 -> inspection.height
        else -> config.targetHeight.coerceAtLeast(1)
      }

      if (srcWidth > MAX_PIXEL_DIMENSION || srcHeight > MAX_PIXEL_DIMENSION) {
        return SmartCompressionOutcome.Failure(
          CompressionError.FileTooLarge("Image dimensions (${srcWidth}x$srcHeight) exceed 16384px limit"),
        )
      }

      val plan = QualityMapper.buildPlan(
        detectedFormat = detectedFormat,
        config = config,
        width = srcWidth,
        height = srcHeight,
        originalBytes = sourceBytes.size.toLong(),
        hasAlpha = hasAlpha,
        isAnimated = false,
      )

      val originalSize = sourceBytes.size.toLong()
      val isCrossFormatConversion = !matchesDetectedFormat(detectedFormat, plan.targetFormat)
      val minBoundW = min(64, srcWidth)
      val minBoundH = min(64, srcHeight)
      val requestedW = config.targetWidth.coerceIn(minBoundW, srcWidth)
      val requestedH = config.targetHeight.coerceIn(minBoundH, srcHeight)
      val needsResize = requestedW < srcWidth || requestedH < srcHeight

      if (config.compressionMode == CompressionMode.TARGET_SIZE) {
        val targetBytes = config.targetSizeKB.toLong() * Formatters.BYTES_PER_KB
        if (originalSize <= targetBytes && !isCrossFormatConversion && !needsResize) {
          onProgress(1.0f, "Already under target budget")
          return buildBytesSuccessOutcome(
            imageId = imageId,
            displayName = displayName,
            sourceBytes = sourceBytes,
            outputBytes = sourceBytes,
            detectedFormat = detectedFormat,
            outputFormat = plan.targetFormat,
            engineUsed = CodecEngineType.ORIGINAL_PASSTHROUGH,
            outWidth = srcWidth,
            outHeight = srcHeight,
            qualityUsed = 100,
            exifMode = config.exifMode,
            editedMetadata = editedMetadata,
            wasLossless = true,
            keptOriginalBecauseLarger = false,
            alreadyUnderLimit = true,
            wasPixelNormalized = false,
            engineDetail = "Already ≤ target • Original retained",
            startNs = startNs,
            persistToTempFile = persistToTempFile,
          )
        }
      }

      currentCoroutineContext().ensureActive()

      var qualityUsed = config.quality
      var outWidth = if (needsResize) requestedW else srcWidth
      var outHeight = if (needsResize) requestedH else srcHeight
      var wasLossless = config.compressionMode == CompressionMode.LOSSLESS || plan.targetFormat == OutputFormat.PNG
      var wasPixelNormalized = false
      var detailLabel = plan.summaryLabel

      val candidateBytes: ByteArray = when {
        config.compressionMode == CompressionMode.TARGET_SIZE -> {
          val targetBudget = config.targetSizeKB.toLong() * Formatters.BYTES_PER_KB
          val searchRes = runInMemoryTargetSizeLoop(
            sourceBytes = sourceBytes,
            detectedFormat = detectedFormat,
            plan = plan,
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            initialTargetW = outWidth,
            initialTargetH = outHeight,
            hasAlpha = hasAlpha,
            targetBytes = targetBudget,
            autoScale = config.autoScaleEnabled,
            onProgress = onProgress,
          )
          qualityUsed = searchRes.qualityUsed
          outWidth = searchRes.width
          outHeight = searchRes.height
          wasLossless = searchRes.wasLossless
          wasPixelNormalized = searchRes.wasPixelNormalized
          detailLabel = searchRes.detail
          searchRes.bytes
        }

        detectedFormat == DetectedImageFormat.JPEG &&
          plan.targetFormat == OutputFormat.JPEG &&
          plan.mozJpeg?.losslessTranscode == true &&
          !needsResize -> {
          onProgress(0.50f, "Lossless Huffman transcode (MozJPEG)...")
          val mp = plan.mozJpeg
          qualityUsed = 100
          wasLossless = true
          mozJpeg.optimizeLossless(
            jpegBytes = sourceBytes,
            progressive = mp.progressive,
            stripMarkers = mp.stripMarkersInLossless,
          )
        }

        detectedFormat == DetectedImageFormat.PNG &&
          plan.targetFormat == OutputFormat.PNG &&
          !needsResize -> {
          onProgress(0.50f, "Optimizing PNG filters & DEFLATE (OxiPNG)...")
          val op = plan.oxiPng!!
          qualityUsed = 100
          wasLossless = true
          oxiPng.optimizeLossless(sourceBytes, op)
        }

        else -> {
          onProgress(0.35f, "Decoding image pixels...")
          val decoded = pixelBridge.decodeToRgba(
            sourceBytes = sourceBytes,
            targetWidth = outWidth,
            targetHeight = outHeight,
            hasAlphaHint = hasAlpha,
            outputFormat = plan.targetFormat,
            mode = config.compressionMode,
          )
          outWidth = decoded.width
          outHeight = decoded.height
          wasPixelNormalized = true
          currentCoroutineContext().ensureActive()

          when (plan.targetFormat) {
            OutputFormat.JPEG, OutputFormat.AUTO -> {
              onProgress(0.65f, "Encoding with MozJPEG...")
              val mp = plan.mozJpeg!!
              qualityUsed = mp.quality
              wasLossless = false
              mozJpeg.encodeFromRgba(decoded.rgbaBytes, decoded.width, decoded.height, mp)
            }
            OutputFormat.PNG -> {
              onProgress(0.55f, "Encoding lossless PNG...")
              val rawPng = pixelBridge.encodeRgbaToRawPng(decoded)
              currentCoroutineContext().ensureActive()
              onProgress(0.75f, "Optimizing with OxiPNG...")
              val op = plan.oxiPng!!
              qualityUsed = 100
              wasLossless = true
              oxiPng.optimizeLossless(rawPng, op)
            }
            OutputFormat.WEBP -> {
              onProgress(0.65f, "Encoding with libwebp...")
              val wp = plan.webp!!
              qualityUsed = wp.quality.roundToInt()
              wasLossless = wp.lossless
              webpEncoder.encodeStaticFromRgba(decoded.rgbaBytes, decoded.width, decoded.height, wp)
            }
          }
        }
      }

      currentCoroutineContext().ensureActive()

      val shouldKeepOriginal = !config.advanced.allowLargerOutput &&
        !isCrossFormatConversion &&
        !needsResize &&
        candidateBytes.size.toLong() >= originalSize

      val finalBytes = if (shouldKeepOriginal) sourceBytes else candidateBytes
      val finalEngine = if (shouldKeepOriginal) CodecEngineType.ORIGINAL_PASSTHROUGH else plan.engine
      val finalDetail = if (shouldKeepOriginal) {
        "${plan.engine.displayName} output was larger • Original retained"
      } else {
        detailLabel
      }

      onProgress(0.92f, "Applying EXIF metadata & finalizing...")

      buildBytesSuccessOutcome(
        imageId = imageId,
        displayName = displayName,
        sourceBytes = sourceBytes,
        outputBytes = finalBytes,
        detectedFormat = detectedFormat,
        outputFormat = plan.targetFormat,
        engineUsed = finalEngine,
        outWidth = if (shouldKeepOriginal) srcWidth else outWidth,
        outHeight = if (shouldKeepOriginal) srcHeight else outHeight,
        qualityUsed = qualityUsed,
        exifMode = config.exifMode,
        editedMetadata = editedMetadata,
        wasLossless = if (shouldKeepOriginal) true else wasLossless,
        keptOriginalBecauseLarger = shouldKeepOriginal,
        alreadyUnderLimit = false,
        wasPixelNormalized = !shouldKeepOriginal && wasPixelNormalized,
        engineDetail = finalDetail,
        startNs = startNs,
        persistToTempFile = persistToTempFile,
      )
    } catch (c: CancellationException) {
      throw c
    } catch (d: DownstreamEmitException) {
      throw d.cause ?: d
    } catch (cfe: CodecFailureException) {
      SmartCompressionOutcome.Failure(cfe.compressionError)
    } catch (oom: OutOfMemoryError) {
      SmartCompressionOutcome.Failure(
        CompressionError.InsufficientMemory("Out of memory while compressing image", oom),
      )
    } catch (io: IOException) {
      SmartCompressionOutcome.Failure(
        CompressionError.IoFailure("I/O error during compression: ${io.message}", io),
      )
    } catch (t: Throwable) {
      SmartCompressionOutcome.Failure(
        CompressionError.NativeCodecFailure("Unexpected compression error: ${t.message}", t),
      )
    }
  }

  private data class TargetLoopResult(
    val bytes: ByteArray,
    val qualityUsed: Int,
    val width: Int,
    val height: Int,
    val wasLossless: Boolean,
    val wasPixelNormalized: Boolean,
    val detail: String,
  )

  private suspend fun runInMemoryTargetSizeLoop(
    sourceBytes: ByteArray,
    detectedFormat: DetectedImageFormat,
    plan: ResolvedCodecPlan,
    srcWidth: Int,
    srcHeight: Int,
    initialTargetW: Int,
    initialTargetH: Int,
    hasAlpha: Boolean,
    targetBytes: Long,
    autoScale: Boolean,
    onProgress: suspend (Float, String) -> Unit,
  ): TargetLoopResult {
    val maxSteps = maxTargetSearchAttempts.coerceIn(4, 10)
    if (plan.targetFormat == OutputFormat.PNG) {
      val oxiParams = plan.oxiPng!!
      var scale = 1.0
      var bestBytes = sourceBytes
      var bestW = initialTargetW
      var bestH = initialTargetH
      var achieved = false
      val maxPasses = if (autoScale) 4 else 1
      for (pass in 0 until maxPasses) {
        currentCoroutineContext().ensureActive()
        val w = (initialTargetW * scale).roundToInt().coerceAtLeast(min(64, srcWidth))
        val h = (initialTargetH * scale).roundToInt().coerceAtLeast(min(64, srcHeight))
        onProgress(0.35f + pass * 0.14f, "OxiPNG lossless pass (${w}×$h)...")
        val candidate = if (pass == 0 && detectedFormat == DetectedImageFormat.PNG && w == srcWidth && h == srcHeight) {
          oxiPng.optimizeLossless(sourceBytes, oxiParams)
        } else {
          val decoded = pixelBridge.decodeToRgba(sourceBytes, w, h, hasAlpha, OutputFormat.PNG, CompressionMode.TARGET_SIZE)
          val rawPng = pixelBridge.encodeRgbaToRawPng(decoded)
          oxiPng.optimizeLossless(rawPng, oxiParams)
        }
        bestBytes = candidate
        bestW = w
        bestH = h
        if (candidate.size.toLong() <= targetBytes) {
          achieved = true
          break
        }
        scale *= 0.72
      }
      val detail = if (achieved) {
        "OxiPNG Lossless L${oxiParams.optimizationLevel} (${bestW}×$bestH)"
      } else {
        "OxiPNG Lossless L${oxiParams.optimizationLevel} • Closest ${Formatters.formatBytes(bestBytes.size.toLong())} (PNG is lossless)"
      }
      return TargetLoopResult(
        bytes = bestBytes,
        qualityUsed = 100,
        width = bestW,
        height = bestH,
        wasLossless = true,
        wasPixelNormalized = bestW != srcWidth || bestH != srcHeight,
        detail = detail,
      )
    }

    var scale = 1.0
    val scaleAttempts = if (autoScale) 4 else 1
    var bestOverall: ByteArray? = null
    var bestQ = 75
    var bestW = initialTargetW
    var bestH = initialTargetH
    var achieved = false

    for (scalePass in 0 until scaleAttempts) {
      currentCoroutineContext().ensureActive()
      val w = (initialTargetW * scale).roundToInt().coerceAtLeast(min(64, srcWidth))
      val h = (initialTargetH * scale).roundToInt().coerceAtLeast(min(64, srcHeight))
      onProgress(0.28f + scalePass * 0.16f, "Decoding ${w}×$h for target size...")
      val decoded = pixelBridge.decodeToRgba(sourceBytes, w, h, hasAlpha, plan.targetFormat, CompressionMode.TARGET_SIZE)

      var low = 12
      var high = 95
      var bestFitForScale: Pair<Int, ByteArray>? = null
      var smallestForScale: Pair<Int, ByteArray>? = null

      for (iter in 0 until maxSteps) {
        if (low > high) break
        currentCoroutineContext().ensureActive()
        val mid = (low + high) / 2
        onProgress(0.34f + scalePass * 0.15f + iter * 0.02f, "${plan.engine.displayName} Q$mid (${w}×$h)...")
        val encoded = encodeRgbaWithPlan(decoded, plan, mid)
        if (smallestForScale == null || encoded.size < smallestForScale.second.size) {
          smallestForScale = mid to encoded
        }
        if (encoded.size.toLong() <= targetBytes) {
          bestFitForScale = mid to encoded
          low = mid + 1
        } else {
          high = mid - 1
        }
      }

      if (bestFitForScale != null) {
        bestOverall = bestFitForScale.second
        bestQ = bestFitForScale.first
        bestW = decoded.width
        bestH = decoded.height
        achieved = true
        break
      }

      if (smallestForScale != null) {
        bestOverall = smallestForScale.second
        bestQ = smallestForScale.first
        bestW = decoded.width
        bestH = decoded.height
      }
      scale *= 0.78
    }

    val finalBytes = bestOverall ?: sourceBytes
    val detail = if (achieved) {
      "${plan.engine.displayName} Q$bestQ • ${bestW}×$bestH"
    } else {
      "${plan.engine.displayName} Q$bestQ • Closest ${Formatters.formatBytes(finalBytes.size.toLong())} (target ${Formatters.formatBytes(targetBytes)} unreachable)"
    }
    return TargetLoopResult(
      bytes = finalBytes,
      qualityUsed = bestQ,
      width = bestW,
      height = bestH,
      wasLossless = false,
      wasPixelNormalized = true,
      detail = detail,
    )
  }

  private fun encodeRgbaWithPlan(
    decoded: DecodedRgbaImage,
    plan: ResolvedCodecPlan,
    quality: Int,
  ): ByteArray {
    return when (plan.targetFormat) {
      OutputFormat.WEBP -> {
        val base = plan.webp ?: WebPParams(quality.toFloat(), false, 4, false)
        webpEncoder.encodeStaticFromRgba(
          rgbaBytes = decoded.rgbaBytes,
          width = decoded.width,
          height = decoded.height,
          params = base.copy(quality = quality.toFloat(), lossless = false),
        )
      }
      else -> {
        val base = plan.mozJpeg ?: MozJpegParams(quality, true, false, true, false)
        mozJpeg.encodeFromRgba(
          rgbaBytes = decoded.rgbaBytes,
          width = decoded.width,
          height = decoded.height,
          params = base.copy(quality = quality, losslessTranscode = false),
        )
      }
    }
  }

  private fun buildBytesSuccessOutcome(
    imageId: String,
    displayName: String,
    sourceBytes: ByteArray,
    outputBytes: ByteArray,
    detectedFormat: DetectedImageFormat,
    outputFormat: OutputFormat,
    engineUsed: CodecEngineType,
    outWidth: Int,
    outHeight: Int,
    qualityUsed: Int,
    exifMode: ExifMode,
    editedMetadata: ImageMetadata,
    wasLossless: Boolean,
    keptOriginalBecauseLarger: Boolean,
    alreadyUnderLimit: Boolean,
    wasPixelNormalized: Boolean,
    engineDetail: String,
    startNs: Long,
    persistToTempFile: Boolean,
  ): SmartCompressionOutcome.Success {
    var finalBytes = outputBytes
    val resolvedOutputFormat = if (outputFormat == OutputFormat.AUTO) {
      QualityMapper.resolveTargetFormat(detectedFormat, OutputFormat.AUTO)
    } else {
      outputFormat
    }
    val ext = resolvedOutputFormat.extension
    val outName = "${displayName.substringBeforeLast('.')}_shrink.$ext"
    var tempPath: String? = null
    var compressedBytes = finalBytes.size.toLong()

    if (persistToTempFile) {
      metadataProcessor.cleanupOldTempOutputs()
      val file = metadataProcessor.writeTempOutput(outputBytes, outName, ext)
      if (file != null) {
        if (!keptOriginalBecauseLarger && !alreadyUnderLimit) {
          metadataProcessor.applyExifToOutputFile(
            sourceBytes = sourceBytes,
            outputFile = file,
            outputFormat = resolvedOutputFormat,
            exifMode = exifMode,
            editedMetadata = editedMetadata,
            wasPixelNormalized = wasPixelNormalized,
          )
          compressedBytes = file.length()
        }
        tempPath = file.absolutePath
      }
    }

    val originalBytes = sourceBytes.size.toLong()
    val savedBytes = originalBytes - compressedBytes
    val savingsPct = if (originalBytes > 0L) {
      (savedBytes.toDouble() / originalBytes.toDouble() * 100.0).toFloat()
    } else {
      0f
    }
    val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)

    return SmartCompressionOutcome.Success(
      outputBytes = finalBytes,
      result = CompressionResult(
        imageId = imageId,
        displayName = outName,
        originalBytes = originalBytes,
        compressedBytes = compressedBytes,
        savedBytes = savedBytes,
        savingsPercent = savingsPct,
        detectedInputFormat = detectedFormat,
        outputFormat = resolvedOutputFormat,
        engineUsed = engineUsed,
        outputWidth = outWidth,
        outputHeight = outHeight,
        qualityUsed = qualityUsed,
        exifMode = exifMode,
        elapsedMillis = elapsedMs,
        alreadyUnderLimit = alreadyUnderLimit,
        wasLossless = wasLossless,
        preservedAnimation = false,
        keptOriginalBecauseLarger = keptOriginalBecauseLarger,
        outputFilePath = tempPath,
        engineDetail = engineDetail,
      ),
    )
  }

  private fun matchesDetectedFormat(
    detected: DetectedImageFormat,
    target: OutputFormat,
  ): Boolean {
    if (detected == DetectedImageFormat.HEIF) return false
    return when (target) {
      OutputFormat.AUTO -> true
      OutputFormat.JPEG -> detected == DetectedImageFormat.JPEG
      OutputFormat.PNG -> detected == DetectedImageFormat.PNG
      OutputFormat.WEBP -> detected == DetectedImageFormat.WEBP_STATIC
    }
  }

  private data class ResolvedSourceFile(
    val file: File,
    val isTemporary: Boolean,
  )

  private fun resolveSourceFile(image: ImageSourceItem): ResolvedSourceFile {
    if (!image.cachedFilePath.isNullOrBlank()) {
      val cached = File(image.cachedFilePath)
      if (cached.exists() && cached.length() > 0L) {
        return ResolvedSourceFile(cached, isTemporary = false)
      }
    }

    val appCtx = context ?: throw IOException("Android Context required to resolve image stream")
    val workFile = createWorkFile("src_${image.id}", "img")

    try {
      when {
        image.contentUri != null -> {
          val stream = appCtx.contentResolver.openInputStream(image.contentUri)
            ?: throw IOException("Unable to open selected image URI")
          stream.use { input ->
            FileOutputStream(workFile).use { output ->
              val buf = ByteArray(32 * 1024)
              var total = 0L
              while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_INPUT_FILE_BYTES) {
                  throw IOException("File exceeds 100 MB safety limit")
                }
                output.write(buf, 0, read)
              }
            }
          }
        }
        else -> throw IOException("No image source URI or cached file available")
      }
      if (workFile.length() <= 0L) {
        throw IOException("Resolved image source file is empty")
      }
      return ResolvedSourceFile(workFile, isTemporary = true)
    } catch (t: Throwable) {
      metadataProcessor.deleteQuietly(workFile)
      throw t
    }
  }

  private fun createWorkFile(prefix: String, ext: String): File {
    return metadataProcessor.createTempWorkFile(prefix, ext)
      ?: File.createTempFile("shrinklab_${prefix}_", ".$ext")
  }

  private fun createOutputFileOrTemp(outName: String, ext: String): File {
    return metadataProcessor.createFinalOutputFile(outName, ext)
      ?: File.createTempFile("shrinklab_out_", ".$ext")
  }

  private fun copyFileStream(src: File, dst: File) {
    src.inputStream().use { input ->
      FileOutputStream(dst).use { output ->
        input.copyTo(output, bufferSize = 32 * 1024)
      }
    }
  }
}
