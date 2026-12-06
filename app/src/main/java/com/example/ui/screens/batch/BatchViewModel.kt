package com.example.ui.screens.batch

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageRepository
import com.example.data.PreferencesRepository
import com.example.domain.engine.CompressionEngine
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.BatchItemStatus
import com.example.domain.model.BatchQueueItem
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionMode
import com.example.domain.model.MetadataKeepFlags
import com.example.domain.model.MetadataPreset
import com.example.domain.model.OutputFormat
import com.example.domain.model.SizeUnit
import com.example.domain.usecase.BatchCompressUseCase
import com.example.domain.usecase.BatchProgressEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class BatchUiState(
  val items: List<BatchQueueItem> = emptyList(),
  val compressionMode: CompressionMode = CompressionMode.SMART,
  val targetKB: Int = 200,
  val targetUnit: SizeUnit = SizeUnit.KB,
  val quality: Int = 80,
  val outputFormat: OutputFormat = OutputFormat.AUTO,
  val autoScaleEnabled: Boolean = true,
  val advanced: AdvancedCodecSettings = AdvancedCodecSettings(),
  val metadataPreset: MetadataPreset = MetadataPreset.STRIP_FOR_FORMS,
  val metadataFlags: MetadataKeepFlags = MetadataPreset.STRIP_FOR_FORMS.flags,
  val showMetadataSheet: Boolean = false,
  val showCompletionSheet: Boolean = false,
  val isRunning: Boolean = false,
  val currentStageLabel: String = "",
  val completedCount: Int = 0,
  val savedCount: Int = 0,
  val failedCount: Int = 0,
  val totalOriginalBytes: Long = 0L,
  val totalEstimatedBytes: Long = 0L,
  val totalActualBytes: Long = 0L,
  val totalElapsedMillis: Long = 0L,
  val isBatchFinished: Boolean = false,
  val wasCancelled: Boolean = false,
  val statusMessage: String? = null,
) {
  val estimatedSavingsPercent: Int
    get() = if (totalOriginalBytes > 0L) {
      (((totalOriginalBytes - totalEstimatedBytes).toDouble() / totalOriginalBytes.toDouble()) * 100.0)
        .roundToInt()
        .coerceIn(0, 99)
    } else {
      0
    }

  val actualSavingsPercent: Int
    get() = if (totalOriginalBytes > 0L) {
      (((totalOriginalBytes - totalActualBytes).toDouble() / totalOriginalBytes.toDouble()) * 100.0)
        .roundToInt()
        .coerceIn(0, 99)
    } else {
      0
    }
}

class BatchViewModel(
  private val imageRepository: ImageRepository,
  private val preferencesRepository: PreferencesRepository,
  private val compressionEngine: CompressionEngine,
  private val batchCompressUseCase: BatchCompressUseCase,
  private val metadataProcessor: ImageMetadataProcessor,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BatchUiState())
  val uiState: StateFlow<BatchUiState> = _uiState.asStateFlow()

  private var batchJob: Job? = null
  private var estimateJob: Job? = null
  private var lastConfigSignature: String = ""

  init {
    viewModelScope.launch {
      val defaults = preferencesRepository.settingsFlow.first()
      _uiState.update {
        it.copy(
          compressionMode = defaults.defaultCompressionMode,
          targetKB = defaults.defaultTargetKB,
          targetUnit = defaults.defaultTargetUnit,
          quality = defaults.defaultQuality,
          outputFormat = defaults.defaultFormat,
          autoScaleEnabled = defaults.autoScaleForTarget,
        )
      }

      combine(
        imageRepository.batchQueue,
        imageRepository.metadataPreset,
        imageRepository.metadataFlags,
      ) { queueImages, preset, flags ->
        Triple(queueImages, preset, flags)
      }.collect { (queueImages, preset, flags) ->
        _uiState.update {
          it.copy(metadataPreset = preset, metadataFlags = flags)
        }
        rebuildQueue(queueImages)
      }
    }
  }

  companion object {
    const val MAX_AUTO_EXACT_BATCH_ITEMS: Int = 5
  }

  private fun configSignature(state: BatchUiState): String {
    return listOf(
      state.compressionMode.name,
      state.targetKB.toString(),
      state.quality.toString(),
      state.outputFormat.name,
      state.autoScaleEnabled.toString(),
      state.advanced.hashCode().toString(),
      state.metadataFlags.toExifMode().name,
    ).joinToString("|")
  }

  private fun rebuildQueue(images: List<com.example.domain.model.ImageSourceItem>) {
    val state = _uiState.value
    val sig = configSignature(state)
    val sameConfig = sig == lastConfigSignature
    lastConfigSignature = sig

    val autoMeasureExact = !state.isRunning && images.size <= MAX_AUTO_EXACT_BATCH_ITEMS
    val existingResults = state.items.associateBy { it.image.id }
    val queueItems = images.map { img ->
      val previous = existingResults[img.id]
      if (sameConfig && previous != null && (previous.isExactEstimate || previous.status == BatchItemStatus.COMPLETED)) {
        previous.copy(image = img)
      } else {
        val config = buildConfigFor(img, state)
        val est = compressionEngine.estimate(img, config)
        BatchQueueItem(
          image = img,
          status = if (sameConfig) previous?.status ?: BatchItemStatus.QUEUED else BatchItemStatus.QUEUED,
          estimatedBytes = est.estimatedBytes,
          alreadyUnderLimit = est.alreadyUnderLimit,
          resolvedEngine = est.resolvedEngine,
          engineDetail = est.engineDetail,
          isExactEstimate = false,
          isMeasuringEstimate = autoMeasureExact,
          result = if (sameConfig) previous?.result else null,
          errorMessage = if (sameConfig) previous?.errorMessage else null,
        )
      }
    }
    updateTotals(queueItems)
    if (autoMeasureExact && queueItems.any { it.status == BatchItemStatus.QUEUED && !it.isExactEstimate }) {
      scheduleExactBatchEstimates()
    } else if (!autoMeasureExact) {
      estimateJob?.cancel()
    }
  }

  private fun updateTotals(queueItems: List<BatchQueueItem>) {
    val totalOrig = queueItems.sumOf { it.image.originalSizeBytes }
    val totalEst = queueItems.sumOf { it.estimatedBytes }
    val completedItems = queueItems.filter { it.status == BatchItemStatus.COMPLETED && it.result != null }
    val failedItems = queueItems.filter { it.status == BatchItemStatus.FAILED }
    val totalActual = completedItems.sumOf { it.result!!.compressedBytes } +
      failedItems.sumOf { it.image.originalSizeBytes }
    val allProcessed = queueItems.isNotEmpty() &&
      (completedItems.size + failedItems.size) == queueItems.size

    val savedItemsCount = completedItems.count { it.result?.savedToGallery == true }

    _uiState.update {
      it.copy(
        items = queueItems,
        totalOriginalBytes = totalOrig,
        totalEstimatedBytes = totalEst,
        completedCount = completedItems.size,
        savedCount = savedItemsCount,
        failedCount = failedItems.size,
        totalActualBytes = totalActual,
        isBatchFinished = allProcessed && !it.isRunning,
      )
    }
  }

  fun setCompressionMode(mode: CompressionMode) {
    _uiState.update {
      it.copy(
        compressionMode = mode,
        advanced = it.advanced.copy(useCustomQualityOverride = false),
        isBatchFinished = false,
        wasCancelled = false,
      )
    }
    recalculateEstimates()
  }

  fun setTargetSize(targetKB: Int, unit: SizeUnit? = null) {
    val clamped = targetKB.coerceIn(10, 5000)
    _uiState.update {
      it.copy(
        targetKB = clamped,
        targetUnit = unit ?: it.targetUnit,
        isBatchFinished = false,
      )
    }
    recalculateEstimates()
  }

  fun setTargetUnit(unit: SizeUnit) {
    _uiState.update { it.copy(targetUnit = unit) }
  }

  fun updateQuality(quality: Int) {
    _uiState.update {
      it.copy(
        quality = quality.coerceIn(10, 100),
        advanced = it.advanced.copy(useCustomQualityOverride = true),
        isBatchFinished = false,
      )
    }
    recalculateEstimates()
  }

  fun updateFormat(format: OutputFormat) {
    _uiState.update { it.copy(outputFormat = format, isBatchFinished = false) }
    recalculateEstimates()
  }

  fun toggleAutoScale(enabled: Boolean) {
    _uiState.update { it.copy(autoScaleEnabled = enabled, isBatchFinished = false) }
    recalculateEstimates()
  }

  fun openMetadataSheet() {
    _uiState.update { it.copy(showMetadataSheet = true) }
  }

  fun closeMetadataSheet() {
    _uiState.update { it.copy(showMetadataSheet = false) }
  }

  fun dismissCompletionSheet() {
    _uiState.update { it.copy(showCompletionSheet = false) }
  }

  fun selectMetadataPreset(preset: MetadataPreset) {
    imageRepository.selectMetadataPreset(preset)
    recalculateEstimates()
  }

  fun toggleMetadataFlag(transform: (MetadataKeepFlags) -> MetadataKeepFlags) {
    imageRepository.toggleMetadataFlag(transform)
    recalculateEstimates()
  }

  fun resetMetadataPreset() {
    imageRepository.resetMetadataToFormsPreset()
    recalculateEstimates()
    _uiState.update { it.copy(statusMessage = "Reset to Strip All for Forms preset") }
  }

  private fun recalculateEstimates() {
    val state = _uiState.value
    lastConfigSignature = configSignature(state)
    val autoMeasureExact = !state.isRunning && state.items.size <= MAX_AUTO_EXACT_BATCH_ITEMS
    val updated = state.items.map { item ->
      val cfg = buildConfigFor(item.image, state)
      val est = compressionEngine.estimate(item.image, cfg)
      item.copy(
        status = BatchItemStatus.QUEUED,
        estimatedBytes = est.estimatedBytes,
        alreadyUnderLimit = est.alreadyUnderLimit,
        resolvedEngine = est.resolvedEngine,
        engineDetail = est.engineDetail,
        isExactEstimate = false,
        isMeasuringEstimate = autoMeasureExact,
        result = null,
        errorMessage = null,
      )
    }
    updateTotals(updated)
    if (autoMeasureExact && updated.isNotEmpty()) {
      scheduleExactBatchEstimates()
    } else {
      estimateJob?.cancel()
    }
  }

  private fun scheduleExactBatchEstimates() {
    estimateJob?.cancel()
    val startState = _uiState.value
    if (startState.isRunning || startState.items.isEmpty()) return

    val targetSig = configSignature(startState)
    val toMeasure = startState.items.filter { it.status == BatchItemStatus.QUEUED && !it.isExactEstimate }
    if (toMeasure.isEmpty()) return

    estimateJob = viewModelScope.launch {
      delay(280L)
      for (item in toMeasure) {
        val currentState = _uiState.value
        if (currentState.isRunning || configSignature(currentState) != targetSig) {
          return@launch
        }
        val cfg = buildConfigFor(item.image, currentState)
        val exact = try {
          compressionEngine.measureExactEstimate(item.image, cfg)
        } catch (c: CancellationException) {
          throw c
        } catch (_: Throwable) {
          null
        }

        val postState = _uiState.value
        if (postState.isRunning || configSignature(postState) != targetSig) {
          return@launch
        }
        val updatedItems = postState.items.map { existing ->
          if (existing.image.id == item.image.id && existing.status == BatchItemStatus.QUEUED) {
            if (exact != null) {
              existing.copy(
                estimatedBytes = exact.estimatedBytes,
                alreadyUnderLimit = exact.alreadyUnderLimit,
                resolvedEngine = exact.resolvedEngine,
                engineDetail = exact.engineDetail,
                isExactEstimate = true,
                isMeasuringEstimate = false,
              )
            } else {
              existing.copy(isMeasuringEstimate = false)
            }
          } else {
            existing
          }
        }
        updateTotals(updatedItems)
      }
    }
  }

  fun appendPickedUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      imageRepository.appendBatchFromUris(uris)
    }
  }

  fun removeItem(imageId: String) {
    imageRepository.removeFromBatch(imageId)
  }

  fun clearQueue() {
    estimateJob?.cancel()
    batchJob?.cancel()
    _uiState.update {
      it.copy(
        isRunning = false,
        isBatchFinished = false,
        wasCancelled = false,
        totalElapsedMillis = 0L,
      )
    }
    imageRepository.clearBatch()
  }

  fun cancelBatchCompression() {
    batchJob?.cancel()
    batchJob = null
  }

  fun runBatchCompression() {
    val currentItems = _uiState.value.items
    if (currentItems.isEmpty() || _uiState.value.isRunning) return

    estimateJob?.cancel()
    batchJob?.cancel()
    batchJob = viewModelScope.launch {
      val resetItems = currentItems.map {
        it.copy(
          status = BatchItemStatus.QUEUED,
          isMeasuringEstimate = false,
          result = null,
          errorMessage = null,
        )
      }
      _uiState.update {
        it.copy(
          items = resetItems,
          isRunning = true,
          isBatchFinished = false,
          wasCancelled = false,
          currentStageLabel = "Starting native batch...",
          completedCount = 0,
          savedCount = 0,
          failedCount = 0,
          totalActualBytes = 0L,
          totalElapsedMillis = 0L,
          showCompletionSheet = false,
          statusMessage = null,
        )
      }

      val snapshot = _uiState.value
      val batchWork = resetItems.map { item ->
        item.image to buildConfigFor(item.image, snapshot)
      }

      try {
        batchCompressUseCase(batchWork).collect { event ->
          when (event) {
            is BatchProgressEvent.ItemStarted -> {
              setItemStatus(event.imageId, BatchItemStatus.PROCESSING, null, null)
            }
            is BatchProgressEvent.ItemProgress -> {
              _uiState.update {
                it.copy(currentStageLabel = "[${event.index + 1}/${event.total}] ${event.stageLabel}")
              }
            }
            is BatchProgressEvent.ItemCompleted -> {
              val rawResult = event.result
              val tempPath = rawResult.outputFilePath
              val saveOutcome = if (!tempPath.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                  metadataProcessor.saveOutputToGallery(
                    tempFilePath = tempPath,
                    displayName = rawResult.displayName,
                    mimeType = rawResult.outputFormat.mimeType,
                  )
                }
              } else {
                null
              }
              val finalResult = rawResult.copy(
                savedToGallery = saveOutcome?.isSuccess == true,
                savedGalleryUri = saveOutcome?.getOrNull()?.toString(),
              )
              val source = _uiState.value.items.firstOrNull { it.image.id == event.imageId }?.image
              if (source != null) {
                imageRepository.recordCompressionResult(source, finalResult)
              }
              setItemStatus(event.imageId, BatchItemStatus.COMPLETED, finalResult, null)
            }
            is BatchProgressEvent.ItemFailed -> {
              setItemStatus(event.imageId, BatchItemStatus.FAILED, null, event.error.userMessage)
            }
            is BatchProgressEvent.BatchFinished -> {
              _uiState.update {
                it.copy(
                  isRunning = false,
                  isBatchFinished = true,
                  currentStageLabel = "",
                  showCompletionSheet = event.succeededCount > 0,
                  totalElapsedMillis = event.totalElapsedMillis,
                  statusMessage = if (event.failedCount > 0) {
                    "${event.succeededCount} succeeded, ${event.failedCount} failed"
                  } else {
                    null
                  },
                )
              }
            }
          }
        }
      } catch (_: CancellationException) {
        val cancelledItems = _uiState.value.items.map { item ->
          if (item.status == BatchItemStatus.QUEUED || item.status == BatchItemStatus.PROCESSING) {
            item.copy(status = BatchItemStatus.CANCELLED)
          } else {
            item
          }
        }
        updateTotals(cancelledItems)
        _uiState.update {
          it.copy(
            isRunning = false,
            wasCancelled = true,
            currentStageLabel = "",
            statusMessage = "Batch compression cancelled",
          )
        }
      } catch (t: Throwable) {
        val msg = t.message?.replace('\n', ' ')?.trim().orEmpty().ifBlank { "Unexpected batch error" }
        _uiState.update {
          it.copy(
            isRunning = false,
            currentStageLabel = "",
            statusMessage = "Batch error: $msg",
          )
        }
      }
    }
  }

  fun resolveShareUris(): List<Uri> {
    return _uiState.value.items
      .mapNotNull { it.result }
      .mapNotNull { res ->
        metadataProcessor.resolveShareUri(
          savedGalleryUri = res.savedGalleryUri,
          tempFilePath = res.outputFilePath,
        )
      }
  }

  fun saveCompletedBatchToGallery() {
    val unsaved = _uiState.value.items.filter {
      it.result != null && !it.result.savedToGallery && !it.result.outputFilePath.isNullOrBlank()
    }
    if (unsaved.isEmpty()) {
      _uiState.update {
        it.copy(
          showCompletionSheet = false,
          statusMessage = "All ${it.savedCount} photos already saved to Pictures/ShrinkLab",
        )
      }
      return
    }
    viewModelScope.launch {
      var newlySaved = 0
      val updatedItems = _uiState.value.items.map { item ->
        val res = item.result
        if (res != null && !res.savedToGallery && !res.outputFilePath.isNullOrBlank()) {
          val outcome = withContext(Dispatchers.IO) {
            metadataProcessor.saveOutputToGallery(
              tempFilePath = res.outputFilePath,
              displayName = res.displayName,
              mimeType = res.outputFormat.mimeType,
            )
          }
          if (outcome.isSuccess) {
            newlySaved++
            item.copy(
              result = res.copy(
                savedToGallery = true,
                savedGalleryUri = outcome.getOrNull()?.toString(),
              ),
            )
          } else {
            item
          }
        } else {
          item
        }
      }
      updateTotals(updatedItems)
      _uiState.update {
        it.copy(
          showCompletionSheet = false,
          statusMessage = "Saved $newlySaved ${if (newlySaved == 1) "photo" else "photos"} to Pictures/ShrinkLab",
        )
      }
    }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun setItemStatus(
    imageId: String,
    status: BatchItemStatus,
    result: com.example.domain.model.CompressionResult?,
    errorMessage: String?,
  ) {
    val updated = _uiState.value.items.map { item ->
      if (item.image.id == imageId) {
        item.copy(
          status = status,
          result = result,
          engineDetail = result?.engineDetail ?: item.engineDetail,
          resolvedEngine = result?.engineUsed ?: item.resolvedEngine,
          errorMessage = errorMessage,
        )
      } else {
        item
      }
    }
    updateTotals(updated)
  }

  private fun buildConfigFor(
    image: com.example.domain.model.ImageSourceItem,
    state: BatchUiState,
  ): CompressionConfig {
    return CompressionConfig(
      compressionMode = state.compressionMode,
      targetSizeKB = state.targetKB,
      targetUnit = state.targetUnit,
      quality = state.quality,
      outputFormat = state.outputFormat,
      targetWidth = image.originalWidth,
      targetHeight = image.originalHeight,
      lockAspectRatio = true,
      autoScaleEnabled = state.autoScaleEnabled,
      exifMode = state.metadataFlags.toExifMode(),
      advanced = state.advanced,
    )
  }

  override fun onCleared() {
    super.onCleared()
    estimateJob?.cancel()
    batchJob?.cancel()
  }
}
