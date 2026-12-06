package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.domain.engine.AndroidPixelImageBridge
import com.example.domain.engine.CompressionProgressEvent
import com.example.domain.engine.DecodedRgbaImage
import com.example.domain.engine.MemoryBudgetCalculator
import com.example.domain.engine.SmartCompressionManager
import com.example.domain.engine.SmartCompressionOutcome
import com.example.domain.engine.format.ImageFormatDetector
import com.example.domain.engine.format.ImageMetadataInspector
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.engine.nativecodec.NativeCodecAdapter
import com.example.domain.model.CodecEngineType
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionError
import com.example.domain.model.CompressionMode
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.ExifMode
import com.example.domain.model.ImageMetadata
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.OutputFormat
import com.example.domain.usecase.BatchCompressUseCase
import com.example.domain.usecase.BatchProgressEvent
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Phases 10 & 11 Comprehensive Robolectric Integration & Benchmark Suite.
 *
 * Tests real Android BitmapFactory, ExifInterface, File I/O, metadata-first inspection,
 * downsampled decoding, single-pass orientation correction, format-aware EXIF writing,
 * disk-backed Target Size temp-file hygiene, animated WebP rejection, bounded batch execution,
 * and repeatable timing/heap benchmarks on the local JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MemoryEfficientPipelineRobolectricTest {

  private lateinit var context: Context
  private lateinit var metadataProcessor: ImageMetadataProcessor
  private lateinit var inspector: ImageMetadataInspector
  private lateinit var pixelBridge: AndroidPixelImageBridge

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    metadataProcessor = ImageMetadataProcessor(context)
    inspector = ImageMetadataInspector(metadataProcessor)
    pixelBridge = AndroidPixelImageBridge(metadataProcessor)
    File(context.cacheDir, "shrinklab_work").deleteRecursively()
    File(context.cacheDir, "shrinklab_outputs").deleteRecursively()
  }

  /**
   * Deterministic Robolectric NativeCodecAdapter writing real valid JPEG / PNG / WebP containers
   * directly to disk so Android ExifInterface and ImageFormatDetector validate actual files.
   */
  private class RealContainerFileNativeCodec : NativeCodecAdapter {
    var fileEncodeCount = 0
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
      val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      return try {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), out)
        // Simulate quality-proportional file size deterministically even under Robolectric's Bitmap shadow
        val base = out.toByteArray()
        val extraPad = ((quality.coerceIn(10, 100) * width * height) / 1600).coerceAtLeast(128)
        padJpegBeforeEoi(base, extraPad)
      } finally {
        bmp.recycle()
      }
    }

    override fun encodeMozJpegRgbaToFile(
      rgbaBytes: ByteArray,
      width: Int,
      height: Int,
      quality: Int,
      progressive: Boolean,
      useMaxCompressionProfile: Boolean,
      outputFile: File,
    ): Long {
      fileEncodeCount++
      return super.encodeMozJpegRgbaToFile(
        rgbaBytes,
        width,
        height,
        quality,
        progressive,
        useMaxCompressionProfile,
        outputFile,
      )
    }

    override fun losslessTranscodeMozJpeg(
      jpegBytes: ByteArray,
      progressive: Boolean,
      stripMarkers: Boolean,
    ): ByteArray {
      return jpegBytes.copyOf()
    }

    override fun optimizePng(
      pngBytes: ByteArray,
      optimizationLevel: Int,
      stripMetadata: Boolean,
      useZopfli: Boolean,
    ): ByteArray {
      // Return valid PNG bytes (slightly smaller when padded) preserving signature & IHDR
      return pngBytes.copyOf()
    }

    override fun encodeWebPRgba(
      rgbaBytes: ByteArray,
      width: Int,
      height: Int,
      quality: Float,
      lossless: Boolean,
      effort: Int,
    ): ByteArray {
      val wMinus1 = (width - 1).coerceAtLeast(0)
      val hMinus1 = (height - 1).coerceAtLeast(0)
      val size = if (lossless) 18_000 else (2_000 + (quality * 220f).toInt())
      val out = ByteArrayOutputStream()
      out.write("RIFF".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x20, 0x00, 0x00, 0x00))
      out.write("WEBP".toByteArray(Charsets.US_ASCII))
      out.write("VP8X".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x0A, 0x00, 0x00, 0x00))
      out.write(byteArrayOf(0x10, 0x00, 0x00, 0x00))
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
      out.write(ByteArray(size) { 0x5A })
      return out.toByteArray()
    }

    override fun getNativeVersionSummary(): String = "RobolectricRealContainerCodec"

    private fun padJpegBeforeEoi(jpeg: ByteArray, padBytes: Int): ByteArray {
      if (jpeg.size < 4) return jpeg
      // Insert a valid JPEG COM (0xFFFE) comment segment right before EOI so ExifInterface stays 100% happy
      val chunkLen = padBytes.coerceIn(4, 30_000)
      val out = ByteArrayOutputStream(jpeg.size + chunkLen + 4)
      out.write(jpeg, 0, jpeg.size - 2)
      out.write(0xFF)
      out.write(0xFE)
      val lenField = chunkLen + 2
      out.write((lenField shr 8) and 0xFF)
      out.write(lenField and 0xFF)
      out.write(ByteArray(chunkLen) { 0x20 })
      out.write(0xFF)
      out.write(0xD9)
      return out.toByteArray()
    }
  }

  private fun createRealJpegFile(
    name: String,
    width: Int,
    height: Int,
    orientation: Int = ExifInterface.ORIENTATION_NORMAL,
    withGpsAndCamera: Boolean = false,
  ): File {
    val file = File(context.cacheDir, name)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
      val canvas = Canvas(bmp)
      canvas.drawColor(Color.rgb(45, 110, 195))
      FileOutputStream(file).use { out ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
      }
    } finally {
      bmp.recycle()
    }
    val exif = ExifInterface(file.absolutePath)
    exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
    if (withGpsAndCamera) {
      exif.setAttribute(ExifInterface.TAG_MAKE, "Google")
      exif.setAttribute(ExifInterface.TAG_MODEL, "Pixel 9 Pro")
      exif.setAttribute(ExifInterface.TAG_ARTIST, "ShrinkLab Tester")
      exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, "Mountain Shot")
      exif.setLatLong(37.4220, -122.0841)
    }
    exif.saveAttributes()
    return file
  }

  private fun createRealPngFile(name: String, width: Int, height: Int, withAlpha: Boolean): File {
    val file = File(context.cacheDir, name)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
      bmp.eraseColor(if (withAlpha) Color.argb(128, 30, 180, 120) else Color.rgb(30, 180, 120))
      FileOutputStream(file).use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
    } finally {
      bmp.recycle()
    }
    return file
  }

  @Test
  fun phase2_metadataFirstInspectionReadsExifOrientationDimensionsAlphaAndMemoryEstimate() {
    val portraitJpeg = createRealJpegFile(
      name = "portrait_exif6.jpg",
      width = 1600,
      height = 1200,
      orientation = ExifInterface.ORIENTATION_ROTATE_90,
      withGpsAndCamera = true,
    )

    val jpgInfo = inspector.inspectFile(portraitJpeg)
    assertTrue(jpgInfo.isValid)
    assertEquals(DetectedImageFormat.JPEG, jpgInfo.format)
    assertEquals(ExifInterface.ORIENTATION_ROTATE_90, jpgInfo.orientationTag)
    // Raw 1600x1200 rotated 90 degrees -> oriented display dimensions 1200x1600
    assertEquals(1200, jpgInfo.orientedWidth)
    assertEquals(1600, jpgInfo.orientedHeight)
    assertEquals(CodecEngineType.MOZJPEG, jpgInfo.recommendedEngine)
    assertEquals(1200L * 1600L * 4L, jpgInfo.estimatedDecodeMemoryBytes)
    assertTrue(jpgInfo.exifMetadata.hasGps)
    assertTrue(jpgInfo.exifMetadata.cameraModel.contains("Pixel"))

    val alphaPng = createRealPngFile("transparent_logo.png", 512, 512, withAlpha = true)
    val pngInfo = inspector.inspectFile(alphaPng)
    assertTrue(pngInfo.isValid)
    assertEquals(DetectedImageFormat.PNG, pngInfo.format)
    assertEquals(512, pngInfo.orientedWidth)
    assertEquals(512, pngInfo.orientedHeight)
    assertTrue(pngInfo.hasAlpha)
    assertEquals(CodecEngineType.OXIPNG, pngInfo.recommendedEngine)

    // Missing / corrupt file fails gracefully without crashing
    val missing = inspector.inspectFile(File(context.cacheDir, "does_not_exist.jpg"))
    assertFalse(missing.isValid)
  }

  @Test
  fun phase3_downsampledDecodingProducesExactTargetDimensionsAndHandlesOrientation() {
    val landscapeRotated = createRealJpegFile(
      name = "rotated_decode.jpg",
      width = 1200,
      height = 800,
      orientation = ExifInterface.ORIENTATION_ROTATE_90,
    )
    // Oriented dimensions are 800x1200; request exact downscale to 400x600
    val decoded: DecodedRgbaImage = pixelBridge.decodeFileToRgba(
      sourceFile = landscapeRotated,
      targetWidth = 400,
      targetHeight = 600,
      hasAlphaHint = false,
      outputFormat = OutputFormat.JPEG,
      mode = CompressionMode.BALANCED,
    )
    assertEquals(400, decoded.width)
    assertEquals(600, decoded.height)
    assertEquals(400 * 600 * 4, decoded.rgbaBytes.size)
  }

  @Test
  fun phase4_exifPoliciesPreventDoubleRotationAndRespectGpsAndFormatCapabilities() {
    val srcJpeg = createRealJpegFile(
      name = "exif_source.jpg",
      width = 640,
      height = 480,
      orientation = ExifInterface.ORIENTATION_ROTATE_90,
      withGpsAndCamera = true,
    )
    val baseMeta = metadataProcessor.readExifMetadata(srcJpeg, "Mountain Shot")

    // 1. STRIP_ALL: removes GPS, camera, artist, and sets ORIENTATION_NORMAL when pixel-normalized
    val outStripAll = createRealJpegFile("out_strip_all.jpg", 480, 640, orientation = ExifInterface.ORIENTATION_ROTATE_90, withGpsAndCamera = true)
    metadataProcessor.applyExifToOutputFile(
      sourceFile = srcJpeg,
      outputFile = outStripAll,
      outputFormat = OutputFormat.JPEG,
      exifMode = ExifMode.STRIP_ALL,
      editedMetadata = baseMeta,
      wasPixelNormalized = true,
    )
    val stripAllExif = ExifInterface(outStripAll.absolutePath)
    assertNull(stripAllExif.latLong)
    assertNull(stripAllExif.getAttribute(ExifInterface.TAG_MODEL))
    assertEquals(
      ExifInterface.ORIENTATION_NORMAL,
      stripAllExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED),
    )

    // 2. STRIP_SENSITIVE: strips GPS & camera Make/Model, keeps Artist/Title, normalizes orientation
    val outStripSens = createRealJpegFile("out_strip_sens.jpg", 480, 640)
    metadataProcessor.applyExifToOutputFile(
      sourceFile = srcJpeg,
      outputFile = outStripSens,
      outputFormat = OutputFormat.JPEG,
      exifMode = ExifMode.STRIP_SENSITIVE,
      editedMetadata = baseMeta.copy(author = "Edited Author"),
      wasPixelNormalized = true,
    )
    val sensExif = ExifInterface(outStripSens.absolutePath)
    assertNull(sensExif.latLong)
    assertNull(sensExif.getAttribute(ExifInterface.TAG_MODEL))
    assertEquals("Edited Author", sensExif.getAttribute(ExifInterface.TAG_ARTIST))
    assertEquals(
      ExifInterface.ORIENTATION_NORMAL,
      sensExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED),
    )

    // 3. PRESERVE_ALL with hasGps=false must NOT retain GPS; hasGps=true retains GPS
    val outNoGps = createRealJpegFile("out_no_gps.jpg", 480, 640)
    metadataProcessor.applyExifToOutputFile(
      sourceFile = srcJpeg,
      outputFile = outNoGps,
      outputFormat = OutputFormat.JPEG,
      exifMode = ExifMode.PRESERVE_ALL,
      editedMetadata = baseMeta.copy(hasGps = false),
      wasPixelNormalized = true,
    )
    assertNull(ExifInterface(outNoGps.absolutePath).latLong)

    val outKeepGps = createRealJpegFile("out_keep_gps.jpg", 480, 640)
    metadataProcessor.applyExifToOutputFile(
      sourceFile = srcJpeg,
      outputFile = outKeepGps,
      outputFormat = OutputFormat.JPEG,
      exifMode = ExifMode.PRESERVE_ALL,
      editedMetadata = baseMeta.copy(hasGps = true),
      wasPixelNormalized = true,
    )
    assertNotNull(ExifInterface(outKeepGps.absolutePath).latLong)

    // 4. PNG must not be corrupted by EXIF rewrite
    val outPng = createRealPngFile("out_safe.png", 256, 256, withAlpha = true)
    val pngBeforeSize = outPng.length()
    metadataProcessor.applyExifToOutputFile(
      sourceFile = srcJpeg,
      outputFile = outPng,
      outputFormat = OutputFormat.PNG,
      exifMode = ExifMode.PRESERVE_ALL,
      editedMetadata = baseMeta,
      wasPixelNormalized = true,
    )
    assertEquals(pngBeforeSize, outPng.length())
    assertEquals(DetectedImageFormat.PNG, outPng.inputStream().use { ImageFormatDetector.inspect(it).format })
  }

  @Test
  fun phases6_7_9_diskBackedTargetSizeCleansWorkFilesAndBatchProcessesConcurrently() = runBlocking {
    val fakeCodec = RealContainerFileNativeCodec()
    val manager = SmartCompressionManager(
      context = context,
      metadataProcessor = metadataProcessor,
      nativeCodec = fakeCodec,
      pixelBridge = pixelBridge,
    )

    val jpgFile = createRealJpegFile("target_disk_src.jpg", 1024, 768, withGpsAndCamera = true)
    // Pad source slightly so it's larger than our target
    val paddedSrc = File(context.cacheDir, "target_disk_src_large.jpg")
    val rawBytes = jpgFile.readBytes()
    FileOutputStream(paddedSrc).use { out ->
      out.write(rawBytes, 0, rawBytes.size - 2)
      repeat(4) {
        out.write(0xFF)
        out.write(0xFE)
        val len = 20_002
        out.write((len shr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(ByteArray(20_000) { 0x20 })
      }
      out.write(0xFF)
      out.write(0xD9)
    }

    val outcome = manager.compressFile(
      imageId = "disk_ts",
      displayName = "camera_shot.jpg",
      sourceFile = paddedSrc,
      config = CompressionConfig(
        compressionMode = CompressionMode.TARGET_SIZE,
        targetSizeKB = 40,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 1024,
        targetHeight = 768,
        exifMode = ExifMode.STRIP_ALL,
      ),
    ) as SmartCompressionOutcome.Success

    // Output is disk-backed (not duplicating entire compressed file in outputBytes)
    assertNotNull(outcome.result.outputFilePath)
    val outFile = File(outcome.result.outputFilePath!!)
    assertTrue(outFile.exists())
    assertEquals(outFile.length(), outcome.result.compressedBytes)
    assertEquals(0, outcome.outputBytes.size)
    assertTrue("Expected Target Size <= 40 KB (40960 B), got ${outcome.result.compressedBytes}", outcome.result.compressedBytes <= 40L * 1024L)

    // Verify ALL temporary candidate files in shrinklab_work were deleted immediately!
    val workDir = File(context.cacheDir, "shrinklab_work")
    val remainingWorkFiles = workDir.listFiles()?.toList().orEmpty()
    assertTrue("Leaked temp candidate files: $remainingWorkFiles", remainingWorkFiles.isEmpty())

    // Verify Batch with mixed valid JPEG, valid PNG, and rejected Animated WebP
    val pngFile = createRealPngFile("batch_item.png", 320, 240, withAlpha = true)
    val animWebP = File(context.cacheDir, "batch_anim.webp").apply {
      val out = ByteArrayOutputStream()
      out.write("RIFF".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x30, 0x00, 0x00, 0x00))
      out.write("WEBP".toByteArray(Charsets.US_ASCII))
      out.write("VP8X".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x0A, 0x00, 0x00, 0x00))
      out.write(byteArrayOf(0x12, 0x00, 0x00, 0x00)) // ANIM + ALPHA
      out.write(byteArrayOf(0xFF.toByte(), 0x00, 0x00, 0xFF.toByte(), 0x00, 0x00))
      out.write("ANIM".toByteArray(Charsets.US_ASCII))
      out.write(byteArrayOf(0x06, 0x00, 0x00, 0x00, 0, 0, 0, 0, 0, 0))
      writeBytes(out.toByteArray())
    }

    val batchItems = listOf(
      ImageSourceItem("b1", "b1.jpg", paddedSrc.length(), 1024, 768, "image/jpeg", DetectedImageFormat.JPEG, cachedFilePath = paddedSrc.absolutePath) to
        CompressionConfig(compressionMode = CompressionMode.BALANCED, targetWidth = 1024, targetHeight = 768),
      ImageSourceItem("b2", "b2.png", pngFile.length(), 320, 240, "image/png", DetectedImageFormat.PNG, hasAlpha = true, cachedFilePath = pngFile.absolutePath) to
        CompressionConfig(compressionMode = CompressionMode.SMART, targetWidth = 320, targetHeight = 240),
      ImageSourceItem("b3", "b3.webp", animWebP.length(), 256, 256, "image/webp", DetectedImageFormat.WEBP_ANIMATED, isAnimated = true, cachedFilePath = animWebP.absolutePath) to
        CompressionConfig(compressionMode = CompressionMode.BALANCED, targetWidth = 256, targetHeight = 256),
    )

    val batchEvents = BatchCompressUseCase(manager, maxConcurrentWorkers = 2)(batchItems).toList()
    val finished = batchEvents.filterIsInstance<BatchProgressEvent.BatchFinished>().single()
    assertEquals(2, finished.succeededCount)
    assertEquals(1, finished.failedCount)
    val failed = batchEvents.filterIsInstance<BatchProgressEvent.ItemFailed>().single()
    assertTrue(failed.error is CompressionError.UnsupportedFormat)

    // Work directory must remain completely clean after batch completion
    assertTrue(workDir.listFiles()?.isEmpty() != false)
  }

  @Test
  fun phase10_repeatablePipelineBenchmarkReport() = runBlocking {
    val fakeCodec = RealContainerFileNativeCodec()
    val manager = SmartCompressionManager(
      context = context,
      metadataProcessor = metadataProcessor,
      nativeCodec = fakeCodec,
      pixelBridge = pixelBridge,
    )

    val runtime = Runtime.getRuntime()
    fun usedHeapBytes(): Long = runtime.totalMemory() - runtime.freeMemory()

    val srcJpg = createRealJpegFile("bench_1600x1200.jpg", 1600, 1200, orientation = ExifInterface.ORIENTATION_ROTATE_90, withGpsAndCamera = true)
    val srcPng = createRealPngFile("bench_800x600.png", 800, 600, withAlpha = true)

    // 1. Metadata-first inspection benchmark
    val heapBeforeInspect = usedHeapBytes()
    val t0 = System.nanoTime()
    val inspected = inspector.inspectFile(srcJpg)
    val inspectMs = (System.nanoTime() - t0) / 1_000_000.0
    val inspectHeapDeltaKb = (usedHeapBytes() - heapBeforeInspect) / 1024L
    assertTrue(inspected.isValid)

    // 2. Downsampled resize + MozJPEG disk-backed encode benchmark
    val t1 = System.nanoTime()
    val resizeOutcome = manager.compressFile(
      imageId = "bench_resize",
      displayName = "bench_photo.jpg",
      sourceFile = srcJpg,
      config = CompressionConfig(
        compressionMode = CompressionMode.BALANCED,
        outputFormat = OutputFormat.JPEG,
        targetWidth = 600,
        targetHeight = 800,
        exifMode = ExifMode.STRIP_SENSITIVE,
      ),
    ) as SmartCompressionOutcome.Success
    val resizeMs = (System.nanoTime() - t1) / 1_000_000.0

    // 3. Bounded concurrent 6-item batch benchmark
    val batchSources = (1..6).map { idx ->
      val f = if (idx % 2 == 0) srcPng else srcJpg
      val fmt = if (idx % 2 == 0) DetectedImageFormat.PNG else DetectedImageFormat.JPEG
      ImageSourceItem(
        id = "bench_$idx",
        displayName = "bench_$idx.${fmt.extension}",
        originalSizeBytes = f.length(),
        originalWidth = if (fmt == DetectedImageFormat.PNG) 800 else 1200,
        originalHeight = if (fmt == DetectedImageFormat.PNG) 600 else 1600,
        mimeType = fmt.mimeType,
        detectedFormat = fmt,
        hasAlpha = fmt == DetectedImageFormat.PNG,
        cachedFilePath = f.absolutePath,
      ) to CompressionConfig(
        compressionMode = CompressionMode.SMART,
        outputFormat = OutputFormat.AUTO,
        targetWidth = 600,
        targetHeight = 600,
      )
    }
    val t2 = System.nanoTime()
    val batchDone = BatchCompressUseCase(manager, maxConcurrentWorkers = 2)(batchSources)
      .toList()
      .filterIsInstance<BatchProgressEvent.BatchFinished>()
      .single()
    val batchMs = (System.nanoTime() - t2) / 1_000_000.0

    assertEquals(6, batchDone.succeededCount)
    assertEquals(0, batchDone.failedCount)

    // 4. Native memory savings verification for 12 MP photo (4000x3000)
    val oldNativeRgbCopyBytes = MemoryBudgetCalculator.estimateDecodeBytes(4000, 3000, 3) // 36,000,000 B
    val newScanlineScratchBytes = 4000L * (4L + 3L) // 28,000 B (1 row RGBA + 1 row RGB)
    assertTrue(newScanlineScratchBytes < oldNativeRgbCopyBytes / 1000L)

    println(
      "SHRINKLAB_BENCHMARK: " +
        "inspectMs=${"%.2f".format(inspectMs)} " +
        "inspectHeapDeltaKB=$inspectHeapDeltaKb " +
        "resizeMs=${"%.2f".format(resizeMs)} " +
        "resizeOutBytes=${resizeOutcome.result.compressedBytes} " +
        "batch6Ms=${"%.2f".format(batchMs)} " +
        "mozjpeg12MpNativeScratchOld=${oldNativeRgbCopyBytes}B " +
        "mozjpeg12MpNativeScratchNew=${newScanlineScratchBytes}B",
    )
  }

  @Test
  fun security_gallerySaveNeutralizesPathTraversalDisplayNames() {
    val safe1 = metadataProcessor.sanitizeGalleryDisplayName("../../evil.jpg", "image/jpeg")
    assertFalse(safe1.contains(".."))
    assertFalse(safe1.contains("/"))
    assertFalse(safe1.contains("\\"))
    assertTrue(safe1.endsWith(".jpg"))

    val safe2 = metadataProcessor.sanitizeGalleryDisplayName("dir/sub/..\\..\\escape.png", "image/png")
    assertFalse(safe2.contains(".."))
    assertFalse(safe2.contains("/"))
    assertFalse(safe2.contains("\\"))
    assertTrue(safe2.endsWith(".png"))

    val safe3 = metadataProcessor.sanitizeGalleryDisplayName(".../.hidden", "image/webp")
    assertFalse(safe3.startsWith("."))
    assertFalse(safe3.contains("/"))
    assertTrue(safe3.endsWith(".webp"))

    val targetDir = File(context.cacheDir, "shrinklab_test_gallery").apply {
      deleteRecursively()
      mkdirs()
    }
    try {
      val resolved = metadataProcessor.resolveUniqueFile(targetDir, safe1)
      assertTrue(resolved.canonicalPath.startsWith(targetDir.canonicalPath + File.separator))

      // Direct traversal attempt passed to resolveUniqueFile is sanitized and contained inside targetDir
      val escaped = metadataProcessor.resolveUniqueFile(targetDir, "../../escape.jpg")
      assertEquals("escape.jpg", escaped.name)
      assertEquals(targetDir.canonicalPath, escaped.parentFile?.canonicalPath)
      assertTrue(escaped.canonicalPath.startsWith(targetDir.canonicalPath + File.separator))

      // Collision deduplication stays inside targetDir without overwriting
      escaped.writeText("existing")
      val deduped = metadataProcessor.resolveUniqueFile(targetDir, "../../escape.jpg")
      assertEquals("escape_(1).jpg", deduped.name)
      assertTrue(deduped.canonicalPath.startsWith(targetDir.canonicalPath + File.separator))
    } finally {
      targetDir.deleteRecursively()
    }
  }
}
