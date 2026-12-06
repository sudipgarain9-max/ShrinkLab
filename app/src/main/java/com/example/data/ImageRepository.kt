package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.engine.format.ImageMetadataInspector
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.model.CompressionResult
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ImageMetadata
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.MetadataKeepFlags
import com.example.domain.model.MetadataPreset
import com.example.domain.model.RecentSessionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ImageRepository(
  private val context: Context,
  private val metadataProcessor: ImageMetadataProcessor,
) {

  private val metadataInspector = ImageMetadataInspector(metadataProcessor)

  private val _imagesById = MutableStateFlow<Map<String, ImageSourceItem>>(emptyMap())

  private val _galleryItems = MutableStateFlow<List<ImageSourceItem>>(emptyList())
  val galleryItems: StateFlow<List<ImageSourceItem>> = _galleryItems.asStateFlow()

  private val _batchQueue = MutableStateFlow<List<ImageSourceItem>>(emptyList())
  val batchQueue: StateFlow<List<ImageSourceItem>> = _batchQueue.asStateFlow()

  private val _metadataPreset = MutableStateFlow(MetadataPreset.STRIP_FOR_FORMS)
  val metadataPreset: StateFlow<MetadataPreset> = _metadataPreset.asStateFlow()

  private val _metadataFlags = MutableStateFlow(MetadataPreset.STRIP_FOR_FORMS.flags)
  val metadataFlags: StateFlow<MetadataKeepFlags> = _metadataFlags.asStateFlow()

  private val _recentSessions = MutableStateFlow<List<RecentSessionRecord>>(emptyList())
  val recentSessions: StateFlow<List<RecentSessionRecord>> = _recentSessions.asStateFlow()

  private val _totalBytesSaved = MutableStateFlow(0L)
  val totalBytesSaved: StateFlow<Long> = _totalBytesSaved.asStateFlow()

  fun getImageById(id: String): ImageSourceItem? {
    return _imagesById.value[id] ?: _galleryItems.value.firstOrNull()
  }

  fun toggleGallerySelection(imageId: String) {
    _galleryItems.update { list ->
      val updated = list.map { item ->
        if (item.id == imageId) item.copy(isSelectedInGallery = !item.isSelectedInGallery) else item
      }
      _batchQueue.value = updated.filter { it.isSelectedInGallery }
      updated
    }
  }

  fun selectAllOrClearGallery() {
    _galleryItems.update { list ->
      val allSelected = list.all { it.isSelectedInGallery }
      val updated = list.map { it.copy(isSelectedInGallery = !allSelected) }
      _batchQueue.value = updated.filter { it.isSelectedInGallery }
      updated
    }
  }

  fun selectMetadataPreset(preset: MetadataPreset) {
    _metadataPreset.value = preset
    _metadataFlags.value = preset.flags
  }

  fun toggleMetadataFlag(transform: (MetadataKeepFlags) -> MetadataKeepFlags) {
    _metadataFlags.update(transform)
  }

  fun resetMetadataToFormsPreset() {
    _metadataPreset.value = MetadataPreset.STRIP_FOR_FORMS
    _metadataFlags.value = MetadataPreset.STRIP_FOR_FORMS.flags
  }

  fun updateMetadata(imageId: String, metadata: ImageMetadata) {
    _imagesById.update { map ->
      val current = map[imageId] ?: return@update map
      map + (imageId to current.copy(metadata = metadata))
    }
    _batchQueue.update { queue ->
      queue.map { item -> if (item.id == imageId) item.copy(metadata = metadata) else item }
    }
    _galleryItems.update { items ->
      items.map { item -> if (item.id == imageId) item.copy(metadata = metadata) else item }
    }
  }

  suspend fun registerPickedUri(uri: Uri): ImageSourceItem = withContext(Dispatchers.IO) {
    val item = readUriMetadata(uri).copy(isSelectedInGallery = true)
    _imagesById.update { it + (item.id to item) }
    _galleryItems.update { current ->
      val withoutDup = current.filterNot { it.id == item.id }
      listOf(item) + withoutDup
    }
    _batchQueue.value = _galleryItems.value.filter { it.isSelectedInGallery }
    item
  }

  suspend fun addPickedUrisToSelection(uris: List<Uri>) = withContext(Dispatchers.IO) {
    if (uris.isEmpty()) return@withContext
    val items = uris.map { readUriMetadata(it).copy(isSelectedInGallery = true) }
    _imagesById.update { map -> map + items.associateBy { it.id } }
    _galleryItems.update { current ->
      val existingIds = items.map { it.id }.toSet()
      items + current.filterNot { it.id in existingIds }
    }
    _batchQueue.value = _galleryItems.value.filter { it.isSelectedInGallery }
  }

  suspend fun appendBatchFromUris(uris: List<Uri>) {
    addPickedUrisToSelection(uris)
  }

  fun removeFromBatch(imageId: String) {
    _galleryItems.update { list ->
      list.map { item ->
        if (item.id == imageId) item.copy(isSelectedInGallery = false) else item
      }
    }
    _batchQueue.update { queue -> queue.filterNot { it.id == imageId } }
  }

  fun clearBatch() {
    _galleryItems.update { list -> list.map { it.copy(isSelectedInGallery = false) } }
    _batchQueue.value = emptyList()
  }

  fun recordCompressionResult(source: ImageSourceItem, result: CompressionResult) {
    val record = RecentSessionRecord(
      id = "rec_${UUID.randomUUID().toString().take(8)}",
      imageId = source.id,
      displayName = result.displayName,
      originalBytes = result.originalBytes,
      compressedBytes = result.compressedBytes,
      savingsPercent = result.savingsPercent,
      format = result.outputFormat,
      engineUsed = result.engineUsed,
      timestampLabel = "Just now",
      contentUri = source.contentUri,
      demoDrawableRes = source.demoDrawableRes,
    )
    _recentSessions.update { current -> (listOf(record) + current).take(10) }
    if (result.savedBytes > 0L) {
      _totalBytesSaved.update { it + result.savedBytes }
    }
  }

  /**
   * Streams a picked URI ONCE to private session cache (so Photo Picker permissions never expire
   * mid-compression) and performs Phase 2 metadata-first inspection directly from that file
   * without ever loading full image bytes into RAM or decoding a full-resolution Bitmap.
   */
  private fun readUriMetadata(uri: Uri): ImageSourceItem {
    val resolver = context.contentResolver
    var displayName = "Photo_${System.currentTimeMillis() % 10_000}.jpg"
    var sizeBytes = 0L

    runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) {
              cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
              sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
            }
          }
        }
    }

    val id = "uri_${uri.toString().hashCode().toUInt()}"
    val cachedFile = copyUriToLocalCache(uri, id)
    val cachedPath = cachedFile?.absolutePath
    if (cachedFile != null && cachedFile.length() > 0L) {
      sizeBytes = cachedFile.length()
    }

    val fallbackTitle = displayName.substringBeforeLast('.')
    val inspection = if (cachedFile != null) {
      metadataInspector.inspectFile(cachedFile, fallbackTitle)
    } else {
      metadataInspector.inspectUri(context, uri, sizeBytes, fallbackTitle)
    }

    val detected = inspection.format
    val mimeType = if (detected.isSupported) {
      detected.mimeType
    } else {
      resolver.getType(uri) ?: "image/jpeg"
    }

    return ImageSourceItem(
      id = id,
      displayName = displayName,
      originalSizeBytes = inspection.fileSizeBytes.takeIf { it > 0L } ?: sizeBytes.coerceAtLeast(1_024L),
      originalWidth = inspection.orientedWidth.coerceAtLeast(1),
      originalHeight = inspection.orientedHeight.coerceAtLeast(1),
      mimeType = mimeType,
      detectedFormat = detected,
      hasAlpha = inspection.hasAlpha,
      isAnimated = inspection.isAnimated,
      contentUri = uri,
      cachedFilePath = cachedPath,
      isDemoAsset = false,
      metadata = inspection.exifMetadata,
    )
  }

  private fun copyUriToLocalCache(uri: Uri, id: String): File? {
    return runCatching {
      val dir = File(context.cacheDir, "imported_sources").apply { mkdirs() }
      val cutoff = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
      dir.listFiles()?.forEach { old ->
        if (old.lastModified() < cutoff) runCatching { old.delete() }
      }
      val target = File(dir, "${id}_${System.currentTimeMillis()}.img")
      val input = context.contentResolver.openInputStream(uri) ?: return null
      try {
        var totalCopied = 0L
        val buffer = ByteArray(32 * 1024)
        input.use { src ->
          FileOutputStream(target).use { dst ->
            while (true) {
              val read = src.read(buffer)
              if (read <= 0) break
              totalCopied += read
              if (totalCopied > MAX_IMPORT_FILE_BYTES) {
                throw IllegalArgumentException("Selected image exceeds maximum supported size (100 MB)")
              }
              dst.write(buffer, 0, read)
            }
          }
        }
        if (target.length() > 0L) target else {
          runCatching { target.delete() }
          null
        }
      } catch (t: Throwable) {
        runCatching { target.delete() }
        throw t
      }
    }.getOrNull()
  }

  private companion object {
    const val MAX_IMPORT_FILE_BYTES = 100L * 1024L * 1024L
  }
}
