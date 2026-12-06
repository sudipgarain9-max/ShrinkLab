package com.example.ui.screens.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageRepository
import com.example.data.PreferencesRepository
import com.example.domain.engine.CompressionEngine
import com.example.domain.engine.CompressionProgressEvent
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionEstimate
import com.example.domain.model.CompressionMode
import com.example.domain.model.CompressionResult
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.OutputFormat
import com.example.domain.model.ProcessingUiState
import com.example.domain.model.SizeUnit
import com.example.domain.usecase.CompressImageUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class ScalePreset(val label: String, val multiplier: Float) {
  ORIGINAL("100%", 1.0f),
  LARGE("75%", 0.75f),
  MEDIUM("50%", 0.50f),
  SMALL("25%", 0.25f),
}

data class EditorUiState(
  val image: ImageSourceItem? = null,
  val config: CompressionConfig = CompressionConfig(),
  val widthInput: String = "",
  val heightInput: String = "",
  val estimate: CompressionEstimate? = null,
  val isMeasuringEstimate: Boolean = false,
  val processingState: ProcessingUiState = ProcessingUiState.Idle,
  val isCompressing: Boolean = false,
  val compressionProgress: Float = 0f,
  val compressionStageLabel: String = "",
  val result: CompressionResult? = null,
  val errorMessage: String? = null,
  val splitFraction: Float = 0.5f,
  val isToggleAfterMode: Boolean = false,
  val showAdvancedCodecSettings: Boolean = false,
  val saveSuccessMessage: String? = null,
)

class EditorViewModel(
  private val imageId: String,
  private val imageRepository: ImageRepository,
  private val preferencesRepository: PreferencesRepository,
  private val compressionEngine: CompressionEngine,
  private val compressImageUseCase: CompressImageUseCase,
  private val metadataProcessor: ImageMetadataProcessor,
) : ViewModel() {

  private val _uiState = MutableStateFlow(EditorUiState(processingState = ProcessingUiState.Loading()))
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private var compressionJob: Job? = null
  private var estimateJob: Job? = null

  init {
    loadInitialState()
  }

  private fun loadInitialState() {
    viewModelScope.launch {
      val settings = preferencesRepository.settingsFlow.first()
      val image = imageRepository.getImageById(imageId)
      if (image == null) {
        val msg = "Please pick a photo from your gallery to edit and compress."
        _uiState.value = EditorUiState(
          image = null,
          errorMessage = msg,
          processingState = ProcessingUiState.Error(CompressionError.IoFailure(msg)),
        )
        return@launch
      }
      val initialConfig = CompressionConfig(
        compressionMode = settings.defaultCompressionMode,
        targetSizeKB = settings.defaultTargetKB,
        targetUnit = settings.defaultTargetUnit,
        quality = settings.defaultQuality,
        outputFormat = settings.defaultFormat,
        targetWidth = image.originalWidth,
        targetHeight = image.originalHeight,
        lockAspectRatio = true,
        autoScaleEnabled = settings.autoScaleForTarget,
        exifMode = settings.defaultExifMode,
      )
      val estimate = compressionEngine.estimate(image, initialConfig)
      _uiState.value = EditorUiState(
        image = image,
        config = initialConfig,
        widthInput = initialConfig.targetWidth.toString(),
        heightInput = initialConfig.targetHeight.toString(),
        estimate = estimate,
        isMeasuringEstimate = true,
        processingState = ProcessingUiState.Idle,
      )
      scheduleExactEstimate(image, initialConfig)
    }
  }

  fun refreshMetadataFromRepository() {
    val currentImage = _uiState.value.image ?: return
    val latest = imageRepository.getImageById(currentImage.id) ?: return
    if (latest == currentImage) return
    val cfg = _uiState.value.config
    _uiState.update { state ->
      val updatedEstimate = compressionEngine.estimate(latest, state.config)
      state.copy(image = latest, estimate = updatedEstimate, isMeasuringEstimate = true)
    }
    scheduleExactEstimate(latest, cfg)
  }

  fun setCompressionMode(mode: CompressionMode) {
    updateConfig {
      it.copy(
        compressionMode = mode,
        advanced = it.advanced.copy(useCustomQualityOverride = false),
      )
    }
  }

  fun setTargetSize(targetKB: Int, unit: SizeUnit? = null) {
    val clamped = targetKB.coerceIn(10, 5000)
    updateConfig {
      it.copy(
        targetSizeKB = clamped,
        targetUnit = unit ?: it.targetUnit,
      )
    }
  }

  fun setTargetUnit(unit: SizeUnit) {
    updateConfig { it.copy(targetUnit = unit) }
  }

  fun updateQuality(quality: Int) {
    updateConfig {
      it.copy(
        quality = quality.coerceIn(10, 100),
        advanced = it.advanced.copy(useCustomQualityOverride = true),
      )
    }
  }

  fun updateFormat(format: OutputFormat) {
    updateConfig { it.copy(outputFormat = format) }
  }

  fun updateExifMode(mode: ExifMode) {
    updateConfig { it.copy(exifMode = mode) }
  }

  fun toggleAdvancedCodecSettings() {
    _uiState.update { it.copy(showAdvancedCodecSettings = !it.showAdvancedCodecSettings) }
  }

  fun updateAdvancedSettings(transform: (AdvancedCodecSettings) -> AdvancedCodecSettings) {
    updateConfig { it.copy(advanced = transform(it.advanced)) }
  }

  fun toggleAspectRatioLock() {
    val current = _uiState.value
    val nextLock = !current.config.lockAspectRatio
    val image = current.image ?: return
    if (nextLock) {
      val aspect = image.originalHeight.toDouble() / image.originalWidth.coerceAtLeast(1)
      val syncedHeight = (current.config.targetWidth * aspect).roundToInt().coerceIn(64, 16_000)
      updateConfig(
        widthText = current.config.targetWidth.toString(),
        heightText = syncedHeight.toString(),
      ) {
        it.copy(lockAspectRatio = true, targetHeight = syncedHeight)
      }
    } else {
      updateConfig { it.copy(lockAspectRatio = false) }
    }
  }

  fun updateWidthInput(raw: String) {
    val filtered = raw.filter { it.isDigit() }.take(5)
    val image = _uiState.value.image ?: return
    val parsed = filtered.toIntOrNull()
    if (parsed == null) {
      _uiState.update { it.copy(widthInput = filtered) }
      return
    }
    val clampedW = parsed.coerceIn(64, 16_000)
    if (_uiState.value.config.lockAspectRatio) {
      val aspect = image.originalHeight.toDouble() / image.originalWidth.coerceAtLeast(1)
      val newH = (clampedW * aspect).roundToInt().coerceIn(64, 16_000)
      updateConfig(widthText = filtered, heightText = newH.toString()) {
        it.copy(targetWidth = clampedW, targetHeight = newH)
      }
    } else {
      updateConfig(widthText = filtered) {
        it.copy(targetWidth = clampedW)
      }
    }
  }

  fun updateHeightInput(raw: String) {
    val filtered = raw.filter { it.isDigit() }.take(5)
    val image = _uiState.value.image ?: return
    val parsed = filtered.toIntOrNull()
    if (parsed == null) {
      _uiState.update { it.copy(heightInput = filtered) }
      return
    }
    val clampedH = parsed.coerceIn(64, 16_000)
    if (_uiState.value.config.lockAspectRatio) {
      val aspect = image.originalWidth.toDouble() / image.originalHeight.coerceAtLeast(1)
      val newW = (clampedH * aspect).roundToInt().coerceIn(64, 16_000)
      updateConfig(widthText = newW.toString(), heightText = filtered) {
        it.copy(targetWidth = newW, targetHeight = clampedH)
      }
    } else {
      updateConfig(heightText = filtered) {
        it.copy(targetHeight = clampedH)
      }
    }
  }

  fun applyScalePreset(preset: ScalePreset) {
    val image = _uiState.value.image ?: return
    val newW = (image.originalWidth * preset.multiplier).roundToInt().coerceAtLeast(64)
    val newH = (image.originalHeight * preset.multiplier).roundToInt().coerceAtLeast(64)
    updateConfig(widthText = newW.toString(), heightText = newH.toString()) {
      it.copy(targetWidth = newW, targetHeight = newH)
    }
  }

  fun updateSplitFraction(fraction: Float) {
    _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.05f, 0.95f)) }
  }

  fun setComparisonMode(toggleAfter: Boolean) {
    _uiState.update { it.copy(isToggleAfterMode = toggleAfter) }
  }

  fun compressNow() {
    val image = _uiState.value.image ?: return
    val config = _uiState.value.config
    estimateJob?.cancel()
    compressionJob?.cancel()
    compressionJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          processingState = ProcessingUiState.Processing(0.06f, "Initializing native codec..."),
          isMeasuringEstimate = false,
          isCompressing = true,
          compressionProgress = 0.06f,
          compressionStageLabel = "Initializing native codec...",
          result = null,
          errorMessage = null,
          saveSuccessMessage = null,
        )
      }
      try {
        compressImageUseCase(image, config).collect { event ->
          when (event) {
            is CompressionProgressEvent.Progress -> {
              _uiState.update {
                it.copy(
                  processingState = ProcessingUiState.Processing(event.fraction, event.stageLabel),
                  compressionProgress = event.fraction,
                  compressionStageLabel = event.stageLabel,
                )
              }
            }
            is CompressionProgressEvent.Completed -> {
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
              imageRepository.recordCompressionResult(image, finalResult)
              val message = when {
                saveOutcome == null -> null
                saveOutcome.isSuccess -> "Saved to Pictures/ShrinkLab/${finalResult.displayName}"
                else -> "Compressed (gallery save failed: ${saveOutcome.exceptionOrNull()?.message ?: "unknown error"})"
              }
              _uiState.update {
                it.copy(
                  processingState = ProcessingUiState.Success(finalResult),
                  isCompressing = false,
                  compressionProgress = 1f,
                  compressionStageLabel = "Done",
                  result = finalResult,
                  errorMessage = null,
                  saveSuccessMessage = message,
                )
              }
            }
            is CompressionProgressEvent.Failed -> {
              _uiState.update {
                it.copy(
                  processingState = ProcessingUiState.Error(event.error),
                  isCompressing = false,
                  compressionProgress = 0f,
                  compressionStageLabel = "",
                  errorMessage = event.error.userMessage,
                )
              }
            }
          }
        }
      } catch (_: CancellationException) {
        _uiState.update {
          it.copy(
            processingState = ProcessingUiState.Cancelled,
            isCompressing = false,
            compressionProgress = 0f,
            compressionStageLabel = "",
            saveSuccessMessage = "Compression cancelled",
          )
        }
      } catch (t: Throwable) {
        val msg = t.message?.replace('\n', ' ')?.trim().orEmpty().ifBlank { "Unexpected compression error" }
        val err = CompressionError.NativeCodecFailure(msg, t)
        _uiState.update {
          it.copy(
            processingState = ProcessingUiState.Error(err),
            isCompressing = false,
            compressionProgress = 0f,
            compressionStageLabel = "",
            errorMessage = err.userMessage,
          )
        }
      }
    }
  }

  fun cancelCompression() {
    compressionJob?.cancel()
    compressionJob = null
  }

  fun resolveShareTarget(): Pair<Uri, String>? {
    val result = _uiState.value.result ?: return null
    val uri = metadataProcessor.resolveShareUri(
      savedGalleryUri = result.savedGalleryUri,
      tempFilePath = result.outputFilePath,
    ) ?: return null
    return uri to result.outputFormat.mimeType
  }

  fun saveOutputToGallery() {
    val result = _uiState.value.result ?: return
    val path = result.outputFilePath
    if (path.isNullOrBlank()) {
      _uiState.update { it.copy(saveSuccessMessage = "No compressed file available to save") }
      return
    }
    viewModelScope.launch {
      val saveOutcome = withContext(Dispatchers.IO) {
        metadataProcessor.saveOutputToGallery(
          tempFilePath = path,
          displayName = result.displayName,
          mimeType = result.outputFormat.mimeType,
        )
      }
      val updatedResult = if (saveOutcome.isSuccess) {
        result.copy(
          savedToGallery = true,
          savedGalleryUri = saveOutcome.getOrNull()?.toString(),
        )
      } else {
        result
      }
      _uiState.update {
        it.copy(
          result = updatedResult,
          saveSuccessMessage = saveOutcome.fold(
            onSuccess = { "Saved to Pictures/ShrinkLab/${result.displayName}" },
            onFailure = { err -> "Save failed: ${err.message}" },
          ),
        )
      }
    }
  }

  fun clearMessage() {
    _uiState.update { it.copy(saveSuccessMessage = null, errorMessage = null) }
  }

  fun resetConfigToOriginal() {
    val image = _uiState.value.image ?: return
    val resetConfig = CompressionConfig(
      compressionMode = CompressionMode.SMART,
      targetSizeKB = 200,
      targetUnit = SizeUnit.KB,
      quality = 80,
      outputFormat = OutputFormat.AUTO,
      targetWidth = image.originalWidth,
      targetHeight = image.originalHeight,
      lockAspectRatio = true,
      autoScaleEnabled = true,
      exifMode = ExifMode.STRIP_ALL,
      advanced = AdvancedCodecSettings(),
    )
    val estimate = compressionEngine.estimate(image, resetConfig)
    _uiState.update {
      it.copy(
        config = resetConfig,
        widthInput = resetConfig.targetWidth.toString(),
        heightInput = resetConfig.targetHeight.toString(),
        estimate = estimate,
        isMeasuringEstimate = true,
        processingState = ProcessingUiState.Idle,
        result = null,
        errorMessage = null,
        saveSuccessMessage = null,
      )
    }
    scheduleExactEstimate(image, resetConfig)
  }

  private fun scheduleExactEstimate(image: ImageSourceItem, config: CompressionConfig) {
    estimateJob?.cancel()
    estimateJob = viewModelScope.launch {
      delay(250L)
      val exact = try {
        compressionEngine.measureExactEstimate(image, config)
      } catch (c: CancellationException) {
        throw c
      } catch (_: Throwable) {
        null
      }
      _uiState.update { state ->
        if (state.image?.id != image.id || state.config != config || state.isCompressing) {
          return@update state
        }
        state.copy(
          estimate = exact ?: state.estimate,
          isMeasuringEstimate = false,
        )
      }
    }
  }

  private inline fun updateConfig(
    widthText: String? = null,
    heightText: String? = null,
    transform: (CompressionConfig) -> CompressionConfig,
  ) {
    var scheduledTarget: Pair<ImageSourceItem, CompressionConfig>? = null
    _uiState.update { state ->
      val image = state.image ?: return@update state
      val nextConfig = transform(state.config)
      val nextEstimate = compressionEngine.estimate(image, nextConfig)
      scheduledTarget = image to nextConfig
      state.copy(
        config = nextConfig,
        widthInput = widthText ?: state.widthInput,
        heightInput = heightText ?: state.heightInput,
        estimate = nextEstimate,
        isMeasuringEstimate = true,
        processingState = ProcessingUiState.Idle,
        result = null,
        errorMessage = null,
        saveSuccessMessage = null,
      )
    }
    scheduledTarget?.let { (img, cfg) -> scheduleExactEstimate(img, cfg) }
  }

  override fun onCleared() {
    super.onCleared()
    estimateJob?.cancel()
    compressionJob?.cancel()
  }
}
