package com.example.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.ImageRepository
import com.example.data.PreferencesRepository
import com.example.domain.engine.CompressionEngine
import com.example.domain.engine.MetadataEngine
import com.example.domain.engine.SmartCompressionManager
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.engine.nativecodec.NativeCodecBridge
import com.example.domain.usecase.BatchCompressUseCase
import com.example.domain.usecase.CompressImageUseCase
import com.example.ui.screens.batch.BatchViewModel
import com.example.ui.screens.editor.EditorViewModel
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.metadata.MetadataViewModel
import com.example.ui.screens.settings.SettingsViewModel

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val metadataProcessor: ImageMetadataProcessor by lazy { ImageMetadataProcessor(appContext) }
  val metadataEngine: MetadataEngine get() = metadataProcessor

  val smartCompressionManager: SmartCompressionManager by lazy {
    SmartCompressionManager(
      context = appContext,
      metadataProcessor = metadataProcessor,
      nativeCodec = NativeCodecBridge,
    )
  }
  val compressionEngine: CompressionEngine get() = smartCompressionManager

  val compressImageUseCase: CompressImageUseCase by lazy {
    CompressImageUseCase(smartCompressionManager)
  }
  val batchCompressUseCase: BatchCompressUseCase by lazy {
    BatchCompressUseCase(smartCompressionManager)
  }

  val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(appContext) }
  val imageRepository: ImageRepository by lazy {
    ImageRepository(appContext, metadataProcessor)
  }
}

class ShrinkLabViewModelFactory(
  private val container: AppContainer,
  private val imageId: String = "",
) : ViewModelProvider.Factory {

  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    return when {
      modelClass.isAssignableFrom(HomeViewModel::class.java) ->
        HomeViewModel(
          imageRepository = container.imageRepository,
          preferencesRepository = container.preferencesRepository,
        ) as T
      modelClass.isAssignableFrom(EditorViewModel::class.java) ->
        EditorViewModel(
          imageId = imageId,
          imageRepository = container.imageRepository,
          preferencesRepository = container.preferencesRepository,
          compressionEngine = container.compressionEngine,
          compressImageUseCase = container.compressImageUseCase,
          metadataProcessor = container.metadataProcessor,
        ) as T
      modelClass.isAssignableFrom(BatchViewModel::class.java) ->
        BatchViewModel(
          imageRepository = container.imageRepository,
          preferencesRepository = container.preferencesRepository,
          compressionEngine = container.compressionEngine,
          batchCompressUseCase = container.batchCompressUseCase,
          metadataProcessor = container.metadataProcessor,
        ) as T
      modelClass.isAssignableFrom(MetadataViewModel::class.java) ->
        MetadataViewModel(
          imageId = imageId,
          imageRepository = container.imageRepository,
          metadataEngine = container.metadataEngine,
        ) as T
      modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
        SettingsViewModel(
          preferencesRepository = container.preferencesRepository,
          nativeVersionSummary = container.compressionEngine.getNativeEngineVersions(),
        ) as T
      else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
