package com.example.domain.usecase

import com.example.domain.engine.CompressionEngine
import com.example.domain.engine.CompressionProgressEvent
import com.example.domain.engine.MemoryBudgetCalculator
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionResult
import com.example.domain.model.ImageSourceItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

class CompressImageUseCase(
  private val compressionEngine: CompressionEngine,
) {
  operator fun invoke(
    image: ImageSourceItem,
    config: CompressionConfig,
  ): Flow<CompressionProgressEvent> = compressionEngine.compressWithProgress(image, config)
}

sealed interface BatchProgressEvent {
  data class ItemStarted(val index: Int, val total: Int, val imageId: String) : BatchProgressEvent
  data class ItemProgress(val index: Int, val total: Int, val imageId: String, val fraction: Float, val stageLabel: String) : BatchProgressEvent
  data class ItemCompleted(val index: Int, val total: Int, val imageId: String, val result: CompressionResult) : BatchProgressEvent
  data class ItemFailed(val index: Int, val total: Int, val imageId: String, val error: CompressionError) : BatchProgressEvent
  data class BatchFinished(val succeededCount: Int, val failedCount: Int, val totalElapsedMillis: Long) : BatchProgressEvent
}

/**
 * Phase 9 Fast, Memory-Aware Bounded Concurrent Batch Compressor.
 *
 * Key guarantees:
 *  - Limits simultaneous high-resolution image decodes/encodes using a memory-aware [Semaphore]
 *    so batch speed scales on modern multi-core devices without risking OOM on low-RAM devices.
 *  - Never loads all batch images into RAM simultaneously: each worker acquires a permit and
 *    processes one disk-backed item at a time.
 *  - Isolates per-item failures: a corrupt or animated WebP image never aborts healthy items.
 *  - Propagates structured cancellation immediately to all active workers so temp files clean up.
 */
class BatchCompressUseCase(
  private val compressionEngine: CompressionEngine,
  private val maxConcurrentWorkers: Int = MemoryBudgetCalculator.recommendedBatchConcurrency(),
) {
  operator fun invoke(
    items: List<Pair<ImageSourceItem, CompressionConfig>>,
  ): Flow<BatchProgressEvent> = channelFlow {
    val startMs = System.currentTimeMillis()
    val total = items.size
    if (total == 0) {
      send(BatchProgressEvent.BatchFinished(0, 0, 1L))
      return@channelFlow
    }

    val permits = maxConcurrentWorkers.coerceIn(1, 3)
    val decodeSemaphore = Semaphore(permits)
    val succeeded = AtomicInteger(0)
    val failed = AtomicInteger(0)

    coroutineScope {
      for ((index, pair) in items.withIndex()) {
        val (image, config) = pair
        launch(Dispatchers.Default) {
          decodeSemaphore.withPermit {
            send(BatchProgressEvent.ItemStarted(index, total, image.id))

            val itemFlow = try {
              compressionEngine.compressWithProgress(image, config)
            } catch (c: CancellationException) {
              throw c
            } catch (t: Throwable) {
              failed.incrementAndGet()
              val msg = t.message?.replace('\n', ' ')?.trim().orEmpty().ifBlank { t::class.java.simpleName }
              send(
                BatchProgressEvent.ItemFailed(
                  index = index,
                  total = total,
                  imageId = image.id,
                  error = CompressionError.NativeCodecFailure("Batch item error: $msg", t),
                ),
              )
              return@withPermit
            }

            var itemResolved = false
            itemFlow
              .catch { t ->
                if (t is CancellationException) throw t
                val msg = t.message?.replace('\n', ' ')?.trim().orEmpty().ifBlank { t::class.java.simpleName }
                emit(
                  CompressionProgressEvent.Failed(
                    CompressionError.NativeCodecFailure("Batch item error: $msg", t),
                  ),
                )
              }
              .collect { event ->
                when (event) {
                  is CompressionProgressEvent.Progress -> {
                    send(
                      BatchProgressEvent.ItemProgress(
                        index = index,
                        total = total,
                        imageId = image.id,
                        fraction = event.fraction,
                        stageLabel = event.stageLabel,
                      ),
                    )
                  }
                  is CompressionProgressEvent.Completed -> {
                    itemResolved = true
                    succeeded.incrementAndGet()
                    send(BatchProgressEvent.ItemCompleted(index, total, image.id, event.result))
                  }
                  is CompressionProgressEvent.Failed -> {
                    itemResolved = true
                    failed.incrementAndGet()
                    send(BatchProgressEvent.ItemFailed(index, total, image.id, event.error))
                  }
                }
              }

            if (!itemResolved) {
              failed.incrementAndGet()
              send(
                BatchProgressEvent.ItemFailed(
                  index = index,
                  total = total,
                  imageId = image.id,
                  error = CompressionError.NativeCodecFailure("Compression ended without output"),
                ),
              )
            }
          }
        }
      }
    }

    val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
    send(BatchProgressEvent.BatchFinished(succeeded.get(), failed.get(), elapsed))
  }
}
