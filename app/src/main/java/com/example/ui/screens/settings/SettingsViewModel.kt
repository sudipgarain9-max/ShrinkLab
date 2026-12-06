package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.ExifMode
import com.example.domain.model.OutputFormat
import com.example.domain.model.PaletteSeed
import com.example.domain.model.SizeUnit
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val preferencesRepository: PreferencesRepository,
  val nativeVersionSummary: String = "MozJPEG 4.1.5 • OxiPNG 10.2.1 • libwebp 1.6.0",
) : ViewModel() {

  val settingsState: StateFlow<AppSettings> =
    preferencesRepository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = AppSettings(),
    )

  fun cycleThemeMode() {
    val current = settingsState.value.themeMode
    val next = when (current) {
      ThemeMode.SYSTEM -> ThemeMode.LIGHT
      ThemeMode.LIGHT -> ThemeMode.DARK
      ThemeMode.DARK -> ThemeMode.SYSTEM
    }
    updateThemeMode(next)
  }

  fun updateThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.updateThemeMode(mode) }
  }

  fun updatePaletteSeed(seed: PaletteSeed) {
    viewModelScope.launch { preferencesRepository.updatePaletteSeed(seed) }
  }

  fun updateDynamicColor(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.updateDynamicColor(enabled) }
  }

  fun cycleDefaultTarget() {
    val presets = listOf(
      50 to SizeUnit.KB,
      100 to SizeUnit.KB,
      200 to SizeUnit.KB,
      500 to SizeUnit.KB,
      1000 to SizeUnit.MB,
    )
    val currentKB = settingsState.value.defaultTargetKB
    val idx = presets.indexOfFirst { it.first == currentKB }
    val (nextKB, nextUnit) = presets[(idx + 1) % presets.size]
    viewModelScope.launch { preferencesRepository.updateDefaultTarget(nextKB, nextUnit) }
  }

  fun cycleDefaultFormat() {
    val list = OutputFormat.entries
    val current = settingsState.value.defaultFormat
    val next = list[(list.indexOf(current) + 1) % list.size]
    updateDefaultFormat(next)
  }

  fun updateDefaultFormat(format: OutputFormat) {
    viewModelScope.launch { preferencesRepository.updateDefaultFormat(format) }
  }

  fun updateDefaultQuality(quality: Int) {
    viewModelScope.launch { preferencesRepository.updateDefaultQuality(quality) }
  }

  fun updateDefaultExifMode(mode: ExifMode) {
    viewModelScope.launch { preferencesRepository.updateDefaultExifMode(mode) }
  }

  fun toggleAutoScaleForTarget(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.updateAutoScaleForTarget(enabled) }
  }

  fun toggleStripMetadataInTargetMode(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.updateStripMetadataInTargetMode(enabled) }
  }

  fun toggleKeepOriginalImages(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.updateKeepOriginalImages(enabled) }
  }

  fun togglePreserveImageDate(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.updatePreserveImageDate(enabled) }
  }

  fun resetAllSettings() {
    viewModelScope.launch { preferencesRepository.resetToDefaults() }
  }
}
