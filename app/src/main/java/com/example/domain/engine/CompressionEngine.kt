package com.example.domain.engine

import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionEstimate
import com.example.domain.model.CompressionResult
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageMetadata
import com.example.domain.model.ImageSourceItem
import kotlinx.coroutines.flow.Flow

interface CompressionEngine {
  fun estimate(image: ImageSourceItem, config: CompressionConfig): CompressionEstimate

  suspend fun measureExactEstimate(
    image: ImageSourceItem,
    config: CompressionConfig,
  ): CompressionEstimate? = null

  fun compressWithProgress(
    image: ImageSourceItem,
    config: CompressionConfig,
  ): Flow<CompressionProgressEvent>

  fun getNativeEngineVersions(): String = "MozJPEG 4.1.5 • OxiPNG 10.2.1 • libwebp 1.6.0"
}

sealed interface CompressionProgressEvent {
  data class Progress(val fraction: Float, val stageLabel: String) : CompressionProgressEvent
  data class Completed(val result: CompressionResult) : CompressionProgressEvent
  data class Failed(val error: CompressionError) : CompressionProgressEvent
}

interface MetadataEngine {
  fun applyPolicy(metadata: ImageMetadata, mode: ExifMode): ImageMetadata

  fun computeExifBytes(metadata: ImageMetadata, mode: ExifMode): Long
}
