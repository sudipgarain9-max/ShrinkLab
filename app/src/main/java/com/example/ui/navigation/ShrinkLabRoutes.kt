package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface ShrinkLabRoute {
  @Serializable
  data object Home : ShrinkLabRoute

  @Serializable
  data class CompressionEditor(val imageId: String) : ShrinkLabRoute

  @Serializable
  data object BatchCompression : ShrinkLabRoute

  @Serializable
  data class MetadataEditor(val imageId: String) : ShrinkLabRoute

  @Serializable
  data object SettingsAbout : ShrinkLabRoute
}
