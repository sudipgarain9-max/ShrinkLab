package com.example

import com.example.data.Formatters
import com.example.domain.engine.CompressionEngine
import com.example.domain.engine.CompressionProgressEvent
import com.example.domain.engine.DecodedRgbaImage
import com.example.domain.engine.MemoryBudgetCalculator
import com.example.domain.engine.PixelImageBridge
import com.example.domain.engine.QualityMapper
import com.example.domain.engine.SmartCompressionManager
import com.example.domain.engine.SmartCompressionOutcome
import com.example.domain.engine.format.ImageFormatDetector
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.CodecEngineType
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionEstimate
import com.example.domain.model.CompressionMode
import com.example.domain.model.CompressionResult
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.OutputFormat
import com.example.domain.model.SizeUnit
import com.example.domain.usecase.BatchCompressUseCase
import com.example.domain.usecase.BatchProgressEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class SmartCompressionManagerTest {

  private class RecordingFakeNativeCodec(
    var mozJpegOutputSize: Int = 600,
    var mozJpegLosslessSize: Int = 850,
    var oxiPngOutputSize: Int = 700,
    var webpOutputSize: Int = 500,
    var failOnPng: Boolean = false,
  ) : NativeCodecAdapter {

    val calls = mutableListOf<String>()
    override val isCodecsLibraryLoaded: Boolean = true
    override val isOxiPngLibraryLoaded: Boolean = true

    override fun encodeMozJpegRgba(
      rgbaBytes: ByteArray,
      width: Int,
      height: Int,
      quality: Int,
      progressive: Boolean,
      useMaxCompressionProfile: Boolean,
    ): ByteArray {
      calls += "mozjpeg_rgba:q=$quality:prog=$progressive"
      val scaledSize = (mozJpegOutputSize * (quality / 80.0)).toInt().coerceAtLeast(64)
      return buildValidFakeJpeg(width, height, scaledSize)
    }

    override fun losslessTranscodeMozJpeg(
      jpegBytes: ByteArray,
      progressive: Boolean,
      stripMarkers: Boolean,
    ): ByteArray {
      calls += "mozjpeg_lossless:prog=$progressive:strip=$stripMarkers"
      return buildValidFakeJpeg(800, 600, mozJpegLosslessSize)
    }

    override fun optimizePng(
      pngBytes: ByteArray,
      optimizationLevel: Int,
      stripMetadata: Boolean,
      useZopfli: Boolean,
    ): ByteArray {
      calls += "oxipng:lvl=$optimizationLevel:strip=$stripMetadata:zopfli=$useZopfli"
      if (failOnPng) throw IllegalStateException("Simulated OxiPNG failure")
      return buildValidFakePng(640, 480, oxiPngOutputSize)
    }

    override fun encodeWebPRgba(
      rgbaBytes: ByteArray,
      width: Int,
      height: Int,
      quality: Float,
      lossless: Boolean,
      effort: Int,
    ): ByteArray {
      calls += "webp_rgba:q=${quality.toInt()}:lossless=$lossless:effort=$effort"
      val scaledSize = if (lossless) webpOutputSize else (webpOutputSize * (quality / 80.0)).toInt().coerceAtLeast(64)
      return buildValidFakeWebP(width, height, scaledSize)
    }

    override fun getNativeVersionSummary(): String = "TestNativeBridge"

    private fun buildValidFakeJpeg(width: Int, height: Int, totalSize: Int): ByteArray {
      val header = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(),
        0xFF.toByte(), 0xC0.toByte(),
        0x00, 0x11, 0x08,
        ((height shr 8) and 0xFF).toByte(), (height and 0xFF).toByte(),
        ((width shr 8) and 0xFF).toByte(), (width and 0xFF).toByte(),
        0x03, 0x01, 0x11, 0x00, 0x02, 0x11, 0x01, 0x03, 0x11, 0x01,
      )
      val out = ByteArray(maxOf(totalSize, header.size + 2)) { 0x42 }
      System.arraycopy(header, 0, out, 0, header.size)
      out[out.size - 2] = 0xFF.toByte()
      out[out.size - 1] = 0xD9.toByte()
      return out
    }

    private fun buildValidFakePng(width: Int, height: Int, totalSize: Int): ByteArray {
      val header = ByteArrayOutputStream().apply {
        write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        write(byteArrayOf(0x00, 0x00, 0x00, 0x0D))
        write("IHDR".toByteArray(Charsets.US_ASCII))
        write(
          byteArrayOf(
            ((width shr 24) and 0xFF).toByte(),
            ((width shr 16) and 0xFF).toByte(),
            ((width shr 8) and 0xFF).toByte(),
            (width and 0xFF).toByte(),
            ((height shr 24) and 0xFF).toByte(),
            ((height shr 16) and 0xFF).toByte(),
            ((height shr 8) and 0xFF).toByte(),
            (height and 0xFF).toByte(),
            0x08, 0x06, 0x00, 0x00, 0x00,
          ),
        )
      }.toByteArray()
      val out = ByteArray(maxOf(totalSize, header.size)) { 0x44 }
      System.arraycopy(header, 0, out, 0, header.size)
      return out
    }

    private fun buildValidFakeWebP(width: Int, height: Int, totalSize: Int): ByteArray {
      val wMinus1 = (width - 1).coerceAtLeast(0)
      val hMinus1 = (height - 1).coerceAtLeast(0)
      val header = ByteArrayOutputStream().apply {
        write("RIFF".toByteArray(Charsets.US_ASCII))
        write(byteArrayOf(0x20, 0x00, 0x00, 0x00))
        write("WEBP".toByteArray(Charsets.US_ASCII))
        write("VP8X".toByteArray(Charsets.US_ASCII))
        write(byteArrayOf(0x0A, 0x00, 0x00, 0x00))
        write(byteArrayOf(0x10, 0x00, 0x00, 0x00))
        write(
          byteArrayOf(
            (wMinus1 and 0xFF).toByte(),
            ((wMinus1 shr 8) and 0xFF).toByte(),
            ((wMinus1 shr 16) and 0xFF).toByte(),
            (hMinus1 and 0xFF).toByte(),
            ((hMinus1 shr 8) and 0xFF).toByte(),
            ((hMinus1 shr 16) and 0xFF).toByte(),
          ),
        )
      }.toByteArray()
      val out = ByteArray(maxOf(totalSize, header.size)) { 0x45 }
      System.arraycopy(header, 0, out, 0, header.size)
      return out
    }
  }

  private inner class FakePixelBridge : PixelImageBridge {
    var decodeCalls = 0
    override fun decodeToRgba(
      sourceBytes: ByteArray,
      targetWidth: Int,
      targetHeight: Int,
      hasAlphaHint: Boolean,
      outputFormat: OutputFormat,
      mode: CompressionMode,
    ): DecodedRgbaImage {
      decodeCalls++
      val w = targetWidth.coerceAtLeast(1)
      val h = targetHeight.coerceAtLeast(1)
      return DecodedRgbaImage(ByteArray(w * h * 4), w, h, hasAlpha = hasAlphaHint)
    }

    override fun encodeRgbaToRawPng(rgba: DecodedRgbaImage): ByteArray {
      return samplePngBytes(rgba.width, rgba.height, hasAlpha = true, padBytes = 900)
    }
  }

  private fun sampleJpegBytes(width: Int = 800, height: Int = 600, padBytes: Int = 1500): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
    out.write(
      byteArrayOf(
        0xFF.toByte(), 0xC0.toByte(),
        0x00, 0x11,
        0x08,
        ((height shr 8) and 0xFF).toByte(), (height and 0xFF).toByte(),
        ((width shr 8) and 0xFF).toByte(), (width and 0xFF).toByte(),
        0x03, 0x01, 0x11, 0x00, 0x02, 0x11, 0x01, 0x03, 0x11, 0x01,
      ),
    )
    out.write(ByteArray(padBytes) { 0x11 })
    out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
    return out.toByteArray()
  }

  private fun samplePngBytes(
    width: Int = 640,
    height: Int = 480,
    hasAlpha: Boolean = true,
    padBytes: Int = 1200,
  ): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    out.write(byteArrayOf(0x00, 0x00, 0x00, 0x0D))
    out.write("IHDR".toByteArray(Charsets.US_ASCII))
    out.write(
      byteArrayOf(
        ((width shr 24) and 0xFF).toByte(),
        ((width shr 16) and 0xFF).toByte(),
        ((width shr 8) and 0xFF).toByte(),
        (width and 0xFF).toByte(),
        ((height shr 24) and 0xFF).toByte(),
        ((height shr 16) and 0xFF).toByte(),
        ((height shr 8) and 0xFF).toByte(),
        (height and 0xFF).toByte(),
        0x08,
        if (hasAlpha) 0x06 else 0x02,
        0x00, 0x00, 0x00,
      ),
    )
    out.write(ByteArray(padBytes) { 0x22 })
    return out.toByteArray()
  }

  private fun sampleWebPBytes(
    width: Int = 512,
    height: Int = 512,
    animated: Boolean = false,
    hasAlpha: Boolean = true,
    padBytes: Int = 1200,
  ): ByteArray {
    val out = ByteArrayOutputStream()
    out.write("RIFF".toByteArray(Charsets.US_ASCII))
    out.write(byteArrayOf(0x00, 0x10, 0x00, 0x00))
    out.write("WEBP".toByteArray(Charsets.US_ASCII))
    out.write("VP8X".toByteArray(Charsets.US_ASCII))
    out.write(byteArrayOf(0x0A, 0x00, 0x00, 0x00))
    val flags = (if (animated) 0x02 else 0x00) or (if (hasAlpha) 0x10 else 0x00)
    out.write(byteArrayOf(flags.toByte(), 0x00, 0x00, 0x00))
    val wMinus1 = width - 1
    val hMinus1 = height - 1
    out.write(
      byteArrayOf(
        (wMinus1 and 0xFF).toByte(),
        ((wMinus1 shr 8) and 0xFF).toByte(),
        ((wMinus1 shr 16) and 0xFF).toByte(),
        (hMinus1 and 0xFF).toByte(),
        ((hMinus1 shr 8) and 0xFF).toByte(),
        ((hMinus1 shr 16) and 0xFF).toByte(),
      ),
    )
    if (animated) {
      out.write("ANIM".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x06, 0x00, 0x00, 0x00, 0, 0, 0, 0, 0, 0))
    }
    out.write(ByteArray(padBytes) { 0x33 })
    return out.toByteArray()
  }

  @Test
  fun formatDetectorIdentifiesJpegPngStaticAndAnimatedWebP() {
    val jpg = ImageFormatDetector.inspect(sampleJpegBytes(1920, 1080))
    assertEquals(DetectedImageFormat.JPEG, jpg.format)
    assertEquals(1920, jpg.width)
    assertEquals(1080, jpg.height)
    assertTrue(jpg.isValid)

    val png = ImageFormatDetector.inspect(samplePngBytes(640, 480, hasAlpha = true))
    assertEquals(DetectedImageFormat.PNG, png.format)
    assertEquals(640, png.width)
    assertEquals(480, png.height)
    assertTrue(png.hasAlpha)
    assertTrue(png.isValid)

    val staticWebP = ImageFormatDetector.inspect(sampleWebPBytes(512, 384, animated = false, hasAlpha = true))
    assertEquals(DetectedImageFormat.WEBP_STATIC, staticWebP.format)
    assertFalse(staticWebP.isAnimated)
    assertTrue(staticWebP.hasAlpha)
    assertEquals(512, staticWebP.width)
    assertEquals(384, staticWebP.height)

    val animWebP = ImageFormatDetector.inspect(sampleWebPBytes(400, 400, animated = true, hasAlpha = true))
    assertEquals(DetectedImageFormat.WEBP_ANIMATED, animWebP.format)
    assertTrue(animWebP.isAnimated)

    val garbage = ImageFormatDetector.inspect("NOT_AN_IMAGE_12345".toByteArray())
    assertEquals(DetectedImageFormat.UNSUPPORTED, garbage.format)
    assertFalse(garbage.isValid)
  }

  @Test
  fun qualityMapperMapsFiveSmartModesDistinctlyPerCodec() {
    val jpegMax = QualityMapper.buildPlan(
      detectedFormat = DetectedImageFormat.JPEG,
      config = CompressionConfig(compressionMode = CompressionMode.MAXIMUM_COMPRESSION, outputFormat = OutputFormat.AUTO),
      width = 2000,
      height = 1500,
      originalBytes = 2_000_000L,
      hasAlpha = false,
      isAnimated = false,
    )
    assertEquals(CodecEngineType.MOZJPEG, jpegMax.engine)
    assertEquals(62, jpegMax.mozJpeg!!.quality)
    assertFalse(jpegMax.mozJpeg.losslessTranscode)

    val jpegLossless = QualityMapper.buildPlan(
      detectedFormat = DetectedImageFormat.JPEG,
      config = CompressionConfig(compressionMode = CompressionMode.LOSSLESS, outputFormat = OutputFormat.AUTO),
      width = 2000,
      height = 1500,
      originalBytes = 2_000_000L,
      hasAlpha = false,
      isAnimated = false,
    )
    assertTrue(jpegLossless.mozJpeg!!.losslessTranscode)

    val pngBalanced = QualityMapper.buildPlan(
      detectedFormat = DetectedImageFormat.PNG,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO),
      width = 1000,
      height = 1000,
      originalBytes = 1_500_000L,
      hasAlpha = true,
      isAnimated = false,
    )
    assertEquals(CodecEngineType.OXIPNG, pngBalanced.engine)
    assertEquals(3, pngBalanced.oxiPng!!.optimizationLevel)

    val webpLossless = QualityMapper.buildPlan(
      detectedFormat = DetectedImageFormat.WEBP_STATIC,
      config = CompressionConfig(compressionMode = CompressionMode.LOSSLESS, outputFormat = OutputFormat.AUTO),
      width = 1000,
      height = 1000,
      originalBytes = 800_000L,
      hasAlpha = true,
      isAnimated = false,
    )
    assertEquals(CodecEngineType.LIBWEBP, webpLossless.engine)
    assertTrue(webpLossless.webp!!.lossless)
  }

  @Test
  fun smartCompressionManagerRoutesEachFormatAndRejectsAnimatedWebP() = runTest {
    val fakeNative = RecordingFakeNativeCodec()
    val fakePixels = FakePixelBridge()
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
    )

    // 1. JPEG -> MozJPEG lossy
    val jpgOut = manager.compressBytes(
      imageId = "1",
      displayName = "photo.jpg",
      sourceBytes = sampleJpegBytes(800, 600, padBytes = 2000),
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO, targetWidth = 800, targetHeight = 600),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.MOZJPEG, jpgOut.result.engineUsed)
    assertTrue(fakeNative.calls.last().startsWith("mozjpeg_rgba:"))

    // 2. JPEG Lossless -> MozJPEG lossless Huffman transcode (zero pixel decode!)
    val decodeCountBefore = fakePixels.decodeCalls
    val jpgLosslessOut = manager.compressBytes(
      imageId = "2",
      displayName = "photo.jpg",
      sourceBytes = sampleJpegBytes(800, 600, padBytes = 2000),
      config = CompressionConfig(compressionMode = CompressionMode.LOSSLESS, outputFormat = OutputFormat.AUTO, targetWidth = 800, targetHeight = 600),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.MOZJPEG, jpgLosslessOut.result.engineUsed)
    assertTrue(jpgLosslessOut.result.wasLossless)
    assertEquals(decodeCountBefore, fakePixels.decodeCalls)
    assertTrue(fakeNative.calls.last().startsWith("mozjpeg_lossless:"))

    // 3. PNG -> OxiPNG direct lossless optimization (zero pixel decode!)
    val pngOut = manager.compressBytes(
      imageId = "3",
      displayName = "icon.png",
      sourceBytes = samplePngBytes(640, 480, hasAlpha = true, padBytes = 1500),
      config = CompressionConfig(compressionMode = CompressionMode.SMART, outputFormat = OutputFormat.AUTO, targetWidth = 640, targetHeight = 480),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.OXIPNG, pngOut.result.engineUsed)
    assertTrue(pngOut.result.wasLossless)
    assertTrue(fakeNative.calls.last().startsWith("oxipng:"))

    // 4. Static WebP -> libwebp RGBA encode
    val webpOut = manager.compressBytes(
      imageId = "4",
      displayName = "banner.webp",
      sourceBytes = sampleWebPBytes(512, 512, animated = false, padBytes = 1500),
      config = CompressionConfig(compressionMode = CompressionMode.HIGH_QUALITY, outputFormat = OutputFormat.AUTO, targetWidth = 512, targetHeight = 512),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.LIBWEBP, webpOut.result.engineUsed)
    assertFalse(webpOut.result.preservedAnimation)
    assertTrue(fakeNative.calls.last().startsWith("webp_rgba:"))

    // 5. Animated WebP -> cleanly rejected with UnsupportedFormat (never flattened to static!)
    val animOut = manager.compressBytes(
      imageId = "5",
      displayName = "sticker.webp",
      sourceBytes = sampleWebPBytes(400, 400, animated = true, padBytes = 1500),
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO, targetWidth = 400, targetHeight = 400),
    )
    assertTrue(animOut is SmartCompressionOutcome.Failure)
    val err = (animOut as SmartCompressionOutcome.Failure).error
    assertTrue(err is CompressionError.UnsupportedFormat)
    assertTrue(err.userMessage.contains("Animated WebP", ignoreCase = true))
  }

  @Test
  fun oversizeOutputGuardRetainsOriginalUnlessExplicitlyOverridden() = runTest {
    val bloatedNative = RecordingFakeNativeCodec(oxiPngOutputSize = 5000)
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = bloatedNative,
      pixelBridge = FakePixelBridge(),
    )
    val originalPng = samplePngBytes(640, 480, padBytes = 1000)

    val guarded = manager.compressBytes(
      imageId = "png_guard",
      displayName = "already_tiny.png",
      sourceBytes = originalPng,
      config = CompressionConfig(
        compressionMode = CompressionMode.SMART,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 640,
        targetHeight = 480,
        advanced = AdvancedCodecSettings(allowLargerOutput = false),
      ),
    ) as SmartCompressionOutcome.Success

    assertTrue(guarded.result.keptOriginalBecauseLarger)
    assertEquals(CodecEngineType.ORIGINAL_PASSTHROUGH, guarded.result.engineUsed)
    assertEquals(originalPng.size.toLong(), guarded.result.compressedBytes)

    val overridden = manager.compressBytes(
      imageId = "png_override",
      displayName = "already_tiny.png",
      sourceBytes = originalPng,
      config = CompressionConfig(
        compressionMode = CompressionMode.SMART,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 640,
        targetHeight = 480,
        advanced = AdvancedCodecSettings(allowLargerOutput = true),
      ),
    ) as SmartCompressionOutcome.Success

    assertFalse(overridden.result.keptOriginalBecauseLarger)
    assertEquals(5000L, overridden.result.compressedBytes)
  }

  @Test
  fun corruptAndUnsupportedInputsReturnStructuredErrors() = runTest {
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = RecordingFakeNativeCodec(),
      pixelBridge = FakePixelBridge(),
    )

    val emptyRes = manager.compressBytes("e1", "empty.jpg", ByteArray(0), CompressionConfig())
    assertTrue(emptyRes is SmartCompressionOutcome.Failure)
    assertTrue((emptyRes as SmartCompressionOutcome.Failure).error is CompressionError.CorruptImage)

    val unsupportedRes = manager.compressBytes("u1", "doc.pdf", "%PDF-1.7 sample".toByteArray(), CompressionConfig())
    assertTrue(unsupportedRes is SmartCompressionOutcome.Failure)
    assertTrue((unsupportedRes as SmartCompressionOutcome.Failure).error is CompressionError.UnsupportedFormat)
  }

  @Test
  fun batchUseCaseRunsBoundedConcurrencyIsolatesFailuresAndSupportsCancellation() = runTest {
    val activeWorkers = AtomicInteger(0)
    val peakWorkers = AtomicInteger(0)

    val fakeEngine = object : CompressionEngine {
      override fun estimate(image: ImageSourceItem, config: CompressionConfig): CompressionEstimate {
        return CompressionEstimate(100, 100, 50f, 0, 100, 100)
      }

      override fun compressWithProgress(image: ImageSourceItem, config: CompressionConfig): Flow<CompressionProgressEvent> = flow {
        val current = activeWorkers.incrementAndGet()
        peakWorkers.accumulateAndGet(current, ::maxOf)
        try {
          emit(CompressionProgressEvent.Progress(0.3f, "Working"))
          delay(25)
          if (image.id == "bad") {
            emit(CompressionProgressEvent.Failed(CompressionError.CorruptImage("Corrupt header")))
          } else {
            emit(
              CompressionProgressEvent.Completed(
                CompressionResult(
                  imageId = image.id,
                  displayName = image.displayName,
                  originalBytes = 1000,
                  compressedBytes = 400,
                  savedBytes = 600,
                  savingsPercent = 60f,
                  outputFormat = OutputFormat.JPEG,
                  engineUsed = CodecEngineType.MOZJPEG,
                  outputWidth = 800,
                  outputHeight = 600,
                  qualityUsed = 78,
                  exifMode = ExifMode.STRIP_ALL,
                  elapsedMillis = 12,
                ),
              ),
            )
          }
        } finally {
          activeWorkers.decrementAndGet()
        }
      }
    }

    val useCase = BatchCompressUseCase(fakeEngine, maxConcurrentWorkers = 2)
    val items = listOf("ok1", "bad", "ok2", "ok3", "ok4", "ok5").map { id ->
      ImageSourceItem(id, "$id.jpg", 1000, 800, 600, "image/jpeg") to CompressionConfig()
    }

    val events = useCase(items).toList()
    val finished = events.filterIsInstance<BatchProgressEvent.BatchFinished>().single()
    assertEquals(5, finished.succeededCount)
    assertEquals(1, finished.failedCount)
    assertTrue("Peak workers (${peakWorkers.get()}) must not exceed semaphore limit 2", peakWorkers.get() <= 2)

    // Verify cancellation stops mid-batch cleanly
    var cancelledCaught = false
    val job = launch {
      try {
        useCase(items).collect { ev ->
          if (ev is BatchProgressEvent.ItemCompleted) {
            throw CancellationException("User cancelled")
          }
        }
      } catch (_: CancellationException) {
        cancelledCaught = true
      }
    }
    job.join()
    assertTrue(cancelledCaught)
  }

  @Test
  fun memoryBudgetCalculatorHandlesOverflowDownsamplingAndRgb565Policy() {
    // Overflow safety: Int.MAX_VALUE^2 fits in 64-bit Long (no 32-bit overflow), while * 4 BPP caps at Long.MAX_VALUE
    assertEquals(4_611_686_014_132_420_609L, MemoryBudgetCalculator.safePixelCount(Int.MAX_VALUE, Int.MAX_VALUE))
    assertEquals(-1L, MemoryBudgetCalculator.safePixelCount(0, 100))
    assertEquals(Long.MAX_VALUE, MemoryBudgetCalculator.estimateDecodeBytes(Int.MAX_VALUE, Int.MAX_VALUE, 4))
    assertEquals(48_000_000L, MemoryBudgetCalculator.estimateDecodeBytes(4000, 3000, 4))

    // Power-of-two inSampleSize: 4000x3000 -> 1920x1080 should pick inSampleSize=2
    assertEquals(2, MemoryBudgetCalculator.calculateInSampleSize(4000, 3000, 1920, 1080))
    // 4000x3000 -> 800x600 should pick inSampleSize=4
    assertEquals(4, MemoryBudgetCalculator.calculateInSampleSize(4000, 3000, 800, 600))

    // Selective RGB_565 policy: NEVER for alpha or PNG or High Quality/Lossless
    assertFalse(
      MemoryBudgetCalculator.shouldUseRgb565(
        hasAlpha = true,
        outputFormat = OutputFormat.JPEG,
        mode = CompressionMode.MAXIMUM_COMPRESSION,
        estimatedArgbBytes = 48_000_000L,
        memoryBudgetBytes = 32_000_000L,
      ),
    )
    assertFalse(
      MemoryBudgetCalculator.shouldUseRgb565(
        hasAlpha = false,
        outputFormat = OutputFormat.PNG,
        mode = CompressionMode.MAXIMUM_COMPRESSION,
        estimatedArgbBytes = 48_000_000L,
        memoryBudgetBytes = 32_000_000L,
      ),
    )
    assertFalse(
      MemoryBudgetCalculator.shouldUseRgb565(
        hasAlpha = false,
        outputFormat = OutputFormat.JPEG,
        mode = CompressionMode.HIGH_QUALITY,
        estimatedArgbBytes = 48_000_000L,
        memoryBudgetBytes = 32_000_000L,
      ),
    )
    // Allowed for opaque JPEG in Maximum Compression mode
    assertTrue(
      MemoryBudgetCalculator.shouldUseRgb565(
        hasAlpha = false,
        outputFormat = OutputFormat.JPEG,
        mode = CompressionMode.MAXIMUM_COMPRESSION,
        estimatedArgbBytes = 10_000_000L,
        memoryBudgetBytes = 32_000_000L,
      ),
    )

    // Huge panorama clamping stays strictly within memory budget while preserving aspect ratio
    val (fitW, fitH, clamped) = MemoryBudgetCalculator.fitDimensionsWithinBudget(
      requestedWidth = 24_000,
      requestedHeight = 6_000,
      bytesPerPixel = 4,
      memoryBudgetBytes = 32L * 1024L * 1024L,
    )
    assertTrue(clamped)
    assertTrue(fitW <= MemoryBudgetCalculator.MAX_SAFE_DIMENSION)
    assertTrue(MemoryBudgetCalculator.estimateDecodeBytes(fitW, fitH, 4) <= 32L * 1024L * 1024L)
  }

  private fun sampleHeicBytes(brand: String = "heic", padBytes: Int = 1200): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x00, 0x00, 0x00, 0x18))
    out.write("ftyp".toByteArray(Charsets.US_ASCII))
    out.write(brand.toByteArray(Charsets.US_ASCII))
    out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00))
    out.write("mif1".toByteArray(Charsets.US_ASCII))
    out.write("heic".toByteArray(Charsets.US_ASCII))
    out.write(ByteArray(padBytes) { 0x55 })
    return out.toByteArray()
  }

  @Test
  fun formatDetectorIdentifiesHeicHeifAndJpegWithStandaloneMarkers() {
    val heic = ImageFormatDetector.inspect(sampleHeicBytes("heic"))
    assertEquals(DetectedImageFormat.HEIF, heic.format)
    assertTrue(heic.isValid)

    val mif1 = ImageFormatDetector.inspect(sampleHeicBytes("mif1"))
    assertEquals(DetectedImageFormat.HEIF, mif1.format)
    assertTrue(mif1.isValid)

    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
    out.write(byteArrayOf(0xFF.toByte(), 0xD0.toByte()))
    out.write(
      byteArrayOf(
        0xFF.toByte(), 0xC0.toByte(),
        0x00, 0x11, 0x08,
        0x04, 0x38,
        0x07, 0x80.toByte(),
        0x03, 0x01, 0x11, 0x00, 0x02, 0x11, 0x01, 0x03, 0x11, 0x01,
      ),
    )
    out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
    val jpg = ImageFormatDetector.inspect(out.toByteArray())
    assertEquals(DetectedImageFormat.JPEG, jpg.format)
    assertEquals(1920, jpg.width)
    assertEquals(1080, jpg.height)
  }

  @Test
  fun heicInputConvertsToMozJpegOxiPngAndLibWebPAndNeverUsesLosslessJpegTranscode() = runTest {
    val fakeNative = RecordingFakeNativeCodec(mozJpegOutputSize = 2000)
    val fakePixels = object : PixelImageBridge {
      override fun probeOrientedBounds(sourceBytes: ByteArray): Pair<Int, Int> = 3024 to 4032
      override fun decodeToRgba(
        sourceBytes: ByteArray,
        targetWidth: Int,
        targetHeight: Int,
        hasAlphaHint: Boolean,
        outputFormat: OutputFormat,
        mode: CompressionMode,
      ): DecodedRgbaImage {
        return DecodedRgbaImage(ByteArray(targetWidth * targetHeight * 4), targetWidth, targetHeight, hasAlpha = false)
      }
      override fun encodeRgbaToRawPng(rgba: DecodedRgbaImage): ByteArray {
        return samplePngBytes(rgba.width, rgba.height, hasAlpha = false, padBytes = 900)
      }
    }
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
    )

    val heicInput = sampleHeicBytes("heic", padBytes = 500)

    val autoOut = manager.compressBytes(
      imageId = "h1",
      displayName = "IMG_0001.heic",
      sourceBytes = heicInput,
      config = CompressionConfig(compressionMode = CompressionMode.SMART, outputFormat = OutputFormat.AUTO, targetWidth = 3024, targetHeight = 4032),
    ) as SmartCompressionOutcome.Success
    assertEquals(DetectedImageFormat.HEIF, autoOut.result.detectedInputFormat)
    assertEquals(OutputFormat.JPEG, autoOut.result.outputFormat)
    assertEquals(CodecEngineType.MOZJPEG, autoOut.result.engineUsed)
    assertFalse(autoOut.result.keptOriginalBecauseLarger)
    assertTrue(fakeNative.calls.last().startsWith("mozjpeg_rgba:"))

    val losslessOut = manager.compressBytes(
      imageId = "h2",
      displayName = "IMG_0001.heic",
      sourceBytes = heicInput,
      config = CompressionConfig(compressionMode = CompressionMode.LOSSLESS, outputFormat = OutputFormat.AUTO, targetWidth = 3024, targetHeight = 4032),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.MOZJPEG, losslessOut.result.engineUsed)
    assertTrue(fakeNative.calls.last().startsWith("mozjpeg_rgba:q=95"))

    val pngOut = manager.compressBytes(
      imageId = "h3",
      displayName = "IMG_0001.heic",
      sourceBytes = heicInput,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.PNG, targetWidth = 3024, targetHeight = 4032),
    ) as SmartCompressionOutcome.Success
    assertEquals(OutputFormat.PNG, pngOut.result.outputFormat)
    assertEquals(CodecEngineType.OXIPNG, pngOut.result.engineUsed)

    val webpOut = manager.compressBytes(
      imageId = "h4",
      displayName = "IMG_0001.heic",
      sourceBytes = heicInput,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.WEBP, targetWidth = 3024, targetHeight = 4032),
    ) as SmartCompressionOutcome.Success
    assertEquals(OutputFormat.WEBP, webpOut.result.outputFormat)
    assertEquals(CodecEngineType.LIBWEBP, webpOut.result.engineUsed)
  }

  @Test
  fun tinyAndHeaderlessDimensionImagesDoNotThrowCoerceInException() = runTest {
    val fakeNative = RecordingFakeNativeCodec(mozJpegOutputSize = 200)
    val fakePixels = object : PixelImageBridge {
      override fun probeOrientedBounds(sourceBytes: ByteArray): Pair<Int, Int>? = null
      override fun decodeToRgba(
        sourceBytes: ByteArray,
        targetWidth: Int,
        targetHeight: Int,
        hasAlphaHint: Boolean,
        outputFormat: OutputFormat,
        mode: CompressionMode,
      ): DecodedRgbaImage {
        val w = targetWidth.coerceAtLeast(1)
        val h = targetHeight.coerceAtLeast(1)
        return DecodedRgbaImage(ByteArray(w * h * 4), w, h, hasAlpha = false)
      }
      override fun encodeRgbaToRawPng(rgba: DecodedRgbaImage): ByteArray = samplePngBytes(rgba.width, rgba.height)
    }
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
    )

    val tinyJpeg = sampleJpegBytes(width = 32, height = 32, padBytes = 400)
    val tinyOutcome = manager.compressBytes(
      imageId = "tiny",
      displayName = "avatar.jpg",
      sourceBytes = tinyJpeg,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO, targetWidth = 32, targetHeight = 32),
    )
    assertTrue(tinyOutcome is SmartCompressionOutcome.Success)

    val headerlessJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x00, 0x04, 0x00, 0x00, 0xFF.toByte(), 0xD9.toByte()) + ByteArray(600) { 0x11 }
    val headerlessOutcome = manager.compressBytes(
      imageId = "hdr",
      displayName = "camera_huge_exif.jpg",
      sourceBytes = headerlessJpeg,
      config = CompressionConfig(compressionMode = CompressionMode.SMART, outputFormat = OutputFormat.AUTO, targetWidth = 0, targetHeight = 0),
    )
    assertTrue(headerlessOutcome is SmartCompressionOutcome.Success)

    val tinySource = ImageSourceItem("t1", "icon.png", 500, 24, 24, "image/png", detectedFormat = DetectedImageFormat.PNG)
    val est = manager.estimate(tinySource, CompressionConfig(targetWidth = 24, targetHeight = 24))
    assertEquals(24, est.outputWidth)
    assertEquals(24, est.outputHeight)
  }

  @Test
  fun compressWithProgressAndBatchFlowRespectFlowContextInvariant() = runTest {
    val fakeNative = RecordingFakeNativeCodec(mozJpegOutputSize = 500, oxiPngOutputSize = 400)
    val fakePixels = FakePixelBridge()
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
    )

    val tmpJpg = File.createTempFile("shrinklab_test_", ".jpg").apply {
      writeBytes(sampleJpegBytes(800, 600, padBytes = 2000))
      deleteOnExit()
    }
    val tmpPng = File.createTempFile("shrinklab_test_", ".png").apply {
      writeBytes(samplePngBytes(640, 480, hasAlpha = true, padBytes = 1800))
      deleteOnExit()
    }

    val jpgItem = ImageSourceItem(
      id = "flow_jpg",
      displayName = "Alpine_Lake.jpg",
      originalSizeBytes = tmpJpg.length(),
      originalWidth = 800,
      originalHeight = 600,
      mimeType = "image/jpeg",
      detectedFormat = DetectedImageFormat.JPEG,
      cachedFilePath = tmpJpg.absolutePath,
    )
    val pngItem = ImageSourceItem(
      id = "flow_png",
      displayName = "ShrinkLab_Badge.png",
      originalSizeBytes = tmpPng.length(),
      originalWidth = 640,
      originalHeight = 480,
      mimeType = "image/png",
      detectedFormat = DetectedImageFormat.PNG,
      hasAlpha = true,
      cachedFilePath = tmpPng.absolutePath,
    )

    val singleEvents = manager.compressWithProgress(
      jpgItem,
      CompressionConfig(compressionMode = CompressionMode.SMART, outputFormat = OutputFormat.AUTO, targetWidth = 800, targetHeight = 600),
    ).toList()
    assertTrue(singleEvents.any { it is CompressionProgressEvent.Progress })
    val singleCompleted = singleEvents.filterIsInstance<CompressionProgressEvent.Completed>()
    assertEquals(1, singleCompleted.size)
    assertEquals(CodecEngineType.MOZJPEG, singleCompleted.single().result.engineUsed)
    assertTrue(singleEvents.filterIsInstance<CompressionProgressEvent.Failed>().isEmpty())

    val batchUseCase = BatchCompressUseCase(manager, maxConcurrentWorkers = 2)
    val batchEvents = batchUseCase(
      listOf(
        jpgItem to CompressionConfig(compressionMode = CompressionMode.TARGET_SIZE, targetSizeKB = 200, targetWidth = 800, targetHeight = 600),
        pngItem to CompressionConfig(compressionMode = CompressionMode.SMART, outputFormat = OutputFormat.AUTO, targetWidth = 640, targetHeight = 480),
      ),
    ).toList()

    val batchFinished = batchEvents.filterIsInstance<BatchProgressEvent.BatchFinished>().single()
    assertEquals(2, batchFinished.succeededCount)
    assertEquals(0, batchFinished.failedCount)
    assertTrue(batchEvents.filterIsInstance<BatchProgressEvent.ItemFailed>().isEmpty())
    assertEquals(2, batchEvents.filterIsInstance<BatchProgressEvent.ItemCompleted>().size)
  }

  @Test
  fun formattersMatchAndroidDecimalUnitsAndExactEstimateMatchesCompressedOutputByteForByte() = runTest {
    assertEquals("1.0 MB", Formatters.formatBytes(1_000_000L))
    assertEquals("963 KB", Formatters.formatBytes(963_000L))
    assertEquals("1 MB", Formatters.formatTargetLabel(1000, SizeUnit.MB))
    assertEquals("500 KB", Formatters.formatTargetLabel(500, SizeUnit.KB))

    val fakeNative = RecordingFakeNativeCodec(mozJpegOutputSize = 950_000)
    val fakePixels = FakePixelBridge()
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
    )

    val tmpJpg = File.createTempFile("shrinklab_exact_", ".jpg").apply {
      writeBytes(sampleJpegBytes(1200, 900, padBytes = 2_000_000))
      deleteOnExit()
    }
    val item = ImageSourceItem(
      id = "exact_jpg",
      displayName = "1000087320.jpg",
      originalSizeBytes = tmpJpg.length(),
      originalWidth = 1200,
      originalHeight = 900,
      mimeType = "image/jpeg",
      detectedFormat = DetectedImageFormat.JPEG,
      cachedFilePath = tmpJpg.absolutePath,
    )
    val cfg = CompressionConfig(
      compressionMode = CompressionMode.TARGET_SIZE,
      targetSizeKB = 1000,
      targetUnit = SizeUnit.MB,
      outputFormat = OutputFormat.AUTO,
      targetWidth = 1200,
      targetHeight = 900,
    )

    val exactEstimate = manager.measureExactEstimate(item, cfg)
    assertTrue(exactEstimate != null && exactEstimate.isExactMeasurement)
    assertTrue(exactEstimate!!.estimatedBytes <= 1_000_000L)

    val callsAfterEstimate = fakeNative.calls.size
    val events = manager.compressWithProgress(item, cfg).toList()
    val completed = events.filterIsInstance<CompressionProgressEvent.Completed>().single().result

    assertEquals(exactEstimate.estimatedBytes, completed.compressedBytes)
    assertEquals(exactEstimate.outputWidth, completed.outputWidth)
    assertEquals(exactEstimate.outputHeight, completed.outputHeight)
    assertEquals(callsAfterEstimate, fakeNative.calls.size)
  }

  @Test
  fun targetSizeBoundedBinarySearchReusesSingleDecodeAndReportsUnreachableHonesty() = runTest {
    val fakeNative = RecordingFakeNativeCodec(mozJpegOutputSize = 400_000, oxiPngOutputSize = 350_000)
    val fakePixels = FakePixelBridge()
    val manager = SmartCompressionManager(
      context = null,
      metadataProcessor = ImageMetadataProcessor(null),
      nativeCodec = fakeNative,
      pixelBridge = fakePixels,
      maxTargetSearchAttempts = 7,
    )

    // 1. Feasible JPEG Target Size with autoScale=false -> 1 decode, <= 7 native encode attempts
    val feasible = manager.compressBytes(
      imageId = "ts_ok",
      displayName = "photo.jpg",
      sourceBytes = sampleJpegBytes(1200, 900, padBytes = 800_000),
      config = CompressionConfig(
        compressionMode = CompressionMode.TARGET_SIZE,
        targetSizeKB = 250,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 1200,
        targetHeight = 900,
        autoScaleEnabled = false,
      ),
    ) as SmartCompressionOutcome.Success

    assertEquals(1, fakePixels.decodeCalls)
    assertTrue("Binary search must be bounded to <= 7 attempts", fakeNative.calls.size <= 7)
    assertTrue(feasible.result.compressedBytes <= 250_000L)

    // 2. Unreachable JPEG target with autoScale=false -> honest detail reporting
    val unreachable = manager.compressBytes(
      imageId = "ts_unreach",
      displayName = "photo.jpg",
      sourceBytes = sampleJpegBytes(1200, 900, padBytes = 800_000),
      config = CompressionConfig(
        compressionMode = CompressionMode.TARGET_SIZE,
        targetSizeKB = 10,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 1200,
        targetHeight = 900,
        autoScaleEnabled = false,
      ),
    ) as SmartCompressionOutcome.Success
    assertTrue(unreachable.result.engineDetail.contains("unreachable", ignoreCase = true))

    // 3. Lossless PNG under aggressive Target Size -> never converts to JPEG, reports PNG lossless honesty
    val pngTarget = manager.compressBytes(
      imageId = "ts_png",
      displayName = "diagram.png",
      sourceBytes = samplePngBytes(800, 600, hasAlpha = true, padBytes = 500_000),
      config = CompressionConfig(
        compressionMode = CompressionMode.TARGET_SIZE,
        targetSizeKB = 20,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 800,
        targetHeight = 600,
        autoScaleEnabled = false,
      ),
    ) as SmartCompressionOutcome.Success
    assertEquals(OutputFormat.PNG, pngTarget.result.outputFormat)
    assertEquals(CodecEngineType.OXIPNG, pngTarget.result.engineUsed)
    assertTrue(pngTarget.result.wasLossless)
    assertTrue(pngTarget.result.engineDetail.contains("PNG is lossless", ignoreCase = true))
  }
}
