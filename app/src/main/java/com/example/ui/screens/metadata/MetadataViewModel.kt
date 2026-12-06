package com.example.ui.screens.metadata

import androidx.lifecycle.ViewModel
import com.example.data.ImageRepository
import com.example.domain.engine.MetadataEngine
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageMetadata
import com.example.domain.model.ImageSourceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MetadataUiState(
  val image: ImageSourceItem? = null,
  val mode: ExifMode = ExifMode.STRIP_SENSITIVE,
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
  val estimatedExifBytes: Long = 0L,
  val hasUnsavedChanges: Boolean = false,
  val savedBannerMessage: String? = null,
)

class MetadataViewModel(
  imageId: String,
  private val imageRepository: ImageRepository,
  private val metadataEngine: MetadataEngine,
) : ViewModel() {

  private val _uiState = MutableStateFlow(MetadataUiState())
  val uiState: StateFlow<MetadataUiState> = _uiState.asStateFlow()

  init {
    val image = imageRepository.getImageById(imageId)
    if (image != null) {
      val meta = image.metadata
      val initialMode = when {
        meta.estimatedExifBytes == 0L -> ExifMode.STRIP_ALL
        !meta.hasGps && meta.stripCameraSpecs -> ExifMode.STRIP_SENSITIVE
        else -> ExifMode.PRESERVE_ALL
      }
      _uiState.value = MetadataUiState(
        image = image,
        mode = initialMode,
        title = meta.title,
        author = meta.author,
        copyright = meta.copyright,
        dateTaken = meta.dateTaken,
        cameraModel = meta.cameraModel,
        aperture = meta.aperture,
        iso = meta.iso,
        focalLength = meta.focalLength,
        hasGps = meta.hasGps,
        gpsLabel = meta.gpsLabel,
        stripCameraSpecs = meta.stripCameraSpecs,
        estimatedExifBytes = metadataEngine.computeExifBytes(meta, initialMode),
      )
    }
  }

  fun selectMode(mode: ExifMode) {
    _uiState.update { state ->
      val next = when (mode) {
        ExifMode.PRESERVE_ALL -> state.copy(mode = mode, stripCameraSpecs = false)
        ExifMode.STRIP_SENSITIVE -> state.copy(mode = mode, hasGps = false, stripCameraSpecs = true)
        ExifMode.STRIP_ALL -> state.copy(
          mode = mode,
          title = "",
          author = "",
          copyright = "",
          dateTaken = "",
          hasGps = false,
          stripCameraSpecs = true,
        )
      }
      recalculateBytes(next.copy(hasUnsavedChanges = true, savedBannerMessage = null))
    }
  }

  fun updateTitle(value: String) = updateEditable { it.copy(title = value) }
  fun updateAuthor(value: String) = updateEditable { it.copy(author = value) }
  fun updateCopyright(value: String) = updateEditable { it.copy(copyright = value) }
  fun updateDateTaken(value: String) = updateEditable { it.copy(dateTaken = value) }

  fun toggleGps(preserveGps: Boolean) {
    updateEditable { state ->
      val nextMode = if (preserveGps && state.mode == ExifMode.STRIP_ALL) ExifMode.PRESERVE_ALL else state.mode
      state.copy(hasGps = preserveGps, mode = nextMode)
    }
  }

  fun toggleStripCameraSpecs(strip: Boolean) {
    updateEditable { state ->
      val nextMode = if (!strip && state.mode == ExifMode.STRIP_ALL) ExifMode.PRESERVE_ALL else state.mode
      state.copy(stripCameraSpecs = strip, mode = nextMode)
    }
  }

  fun saveMetadata(onSaved: (() -> Unit)? = null) {
    val state = _uiState.value
    val image = state.image ?: return
    val updatedMetadata = buildMetadataFromState(state)
    imageRepository.updateMetadata(image.id, updatedMetadata)
    _uiState.update {
      it.copy(
        hasUnsavedChanges = false,
        savedBannerMessage = "EXIF metadata policy saved to ${image.displayName}",
      )
    }
    onSaved?.invoke()
  }

  fun clearBanner() {
    _uiState.update { it.copy(savedBannerMessage = null) }
  }

  private inline fun updateEditable(transform: (MetadataUiState) -> MetadataUiState) {
    _uiState.update { current ->
      val modified = transform(current).let { next ->
        if (next.mode == ExifMode.STRIP_ALL &&
          (next.title.isNotBlank() || next.author.isNotBlank() || next.copyright.isNotBlank())
        ) {
          next.copy(mode = ExifMode.STRIP_SENSITIVE)
        } else {
          next
        }
      }
      recalculateBytes(modified.copy(hasUnsavedChanges = true, savedBannerMessage = null))
    }
  }

  private fun recalculateBytes(state: MetadataUiState): MetadataUiState {
    val meta = buildMetadataFromState(state)
    val bytes = metadataEngine.computeExifBytes(meta, state.mode)
    return state.copy(estimatedExifBytes = bytes)
  }

  private fun buildMetadataFromState(state: MetadataUiState): ImageMetadata {
    val base = ImageMetadata(
      title = state.title.trim(),
      author = state.author.trim(),
      copyright = state.copyright.trim(),
      dateTaken = state.dateTaken.trim(),
      cameraModel = state.cameraModel,
      aperture = state.aperture,
      iso = state.iso,
      focalLength = state.focalLength,
      hasGps = state.hasGps,
      gpsLabel = state.gpsLabel,
      stripCameraSpecs = state.stripCameraSpecs,
    )
    val applied = metadataEngine.applyPolicy(base, state.mode)
    val bytes = metadataEngine.computeExifBytes(applied, state.mode)
    return applied.copy(estimatedExifBytes = bytes)
  }
}
