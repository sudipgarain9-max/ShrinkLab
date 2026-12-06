package com.example.ui.screens.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageRepository
import com.example.data.PreferencesRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.ImageSourceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val galleryItems: List<ImageSourceItem> = emptyList(),
  val selectedCount: Int = 0,
  val totalOriginalBytes: Long = 0L,
  val settings: AppSettings = AppSettings(),
  val isImportingMedia: Boolean = false,
)

class HomeViewModel(
  private val imageRepository: ImageRepository,
  preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val isImporting = MutableStateFlow(false)

  val uiState: StateFlow<HomeUiState> =
    combine(
      imageRepository.galleryItems,
      preferencesRepository.settingsFlow,
      isImporting,
    ) { gallery, settings, importing ->
      val selected = gallery.filter { it.isSelectedInGallery }
      HomeUiState(
        galleryItems = gallery,
        selectedCount = selected.size,
        totalOriginalBytes = selected.sumOf { it.originalSizeBytes },
        settings = settings,
        isImportingMedia = importing,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeUiState(),
    )

  fun togglePhotoSelection(imageId: String) {
    imageRepository.toggleGallerySelection(imageId)
  }

  fun selectAllOrClear() {
    imageRepository.selectAllOrClearGallery()
  }

  fun onSinglePhotoPicked(uri: Uri, onNavigateToEditor: (String) -> Unit) {
    viewModelScope.launch {
      isImporting.value = true
      val item = imageRepository.registerPickedUri(uri)
      isImporting.value = false
      onNavigateToEditor(item.id)
    }
  }

  fun onMultiplePhotosPicked(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      isImporting.value = true
      imageRepository.addPickedUrisToSelection(uris)
      isImporting.value = false
    }
  }
}
