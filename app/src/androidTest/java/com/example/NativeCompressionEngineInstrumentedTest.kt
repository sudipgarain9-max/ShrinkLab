package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.domain.engine.SmartCompressionManager
import com.example.domain.engine.SmartCompressionOutcome
import com.example.domain.engine.metadata.ImageMetadataProcessor
import com.example.domain.engine.nativecodec.NativeCodecBridge
import com.example.domain.model.CodecEngineType
import com.example.domain.model.CompressionConfig
import com.example.domain.model.CompressionMode
import com.example.domain.model.DetectedImageFormat
import com.example.domain.model.OutputFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * On-device / emulator Android Instrumented JNI test suite verifying real native execution of:
 *  - libshrinklab_codecs.so (MozJPEG v4.1.5 + libwebp v1.6.0)
 *  - liboxipng_jni.so       (OxiPNG v10.2.1 Rust JNI)
 *
 * Run on a connected device or emulator with:
 *   gradle :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class NativeCompressionEngineInstrumentedTest {

  private fun createTestBitmap(withAlpha: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    if (withAlpha) {
      canvas.drawColor(Color.TRANSPARENT)
    } else {
      canvas.drawColor(Color.rgb(24, 58, 92))
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in 0 until 8) {
      paint.color = Color.argb(if (withAlpha) 180 else 255, 30 * i, 200 - 20 * i, 140)
      canvas.drawCircle(32f + i * 26f, 128f, 36f, paint)
    }
    return bmp
  }

  @Test
  fun nativeLibrariesLoadAndCompressJpegPngAndWebP() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    assertTrue("libshrinklab_codecs.so must load", NativeCodecBridge.isCodecsLibraryLoaded)
    assertTrue("liboxipng_jni.so must load", NativeCodecBridge.isOxiPngLibraryLoaded)

    val manager = SmartCompressionManager(
      context = context,
      metadataProcessor = ImageMetadataProcessor(context),
      nativeCodec = NativeCodecBridge,
    )

    // 1. MozJPEG lossy & lossless transcode
    val jpgOutStream = ByteArrayOutputStream()
    createTestBitmap(withAlpha = false).compress(Bitmap.CompressFormat.JPEG, 95, jpgOutStream)
    val jpgBytes = jpgOutStream.toByteArray()

    val mozLossy = manager.compressBytes(
      imageId = "inst_jpg",
      displayName = "sample.jpg",
      sourceBytes = jpgBytes,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO, targetWidth = 256, targetHeight = 256),
    ) as SmartCompressionOutcome.Success
    assertEquals(DetectedImageFormat.JPEG, mozLossy.result.detectedInputFormat)
    assertEquals(CodecEngineType.MOZJPEG, mozLossy.result.engineUsed)
    assertTrue(mozLossy.outputBytes.size < jpgBytes.size)

    val mozLossless = manager.compressBytes(
      imageId = "inst_jpg_ll",
      displayName = "sample.jpg",
      sourceBytes = jpgBytes,
      config = CompressionConfig(compressionMode = CompressionMode.LOSSLESS, outputFormat = OutputFormat.AUTO, targetWidth = 256, targetHeight = 256),
    ) as SmartCompressionOutcome.Success
    assertTrue(mozLossless.result.wasLossless)

    // 2. OxiPNG strictly lossless pixel & alpha preservation
    val origPngBitmap = createTestBitmap(withAlpha = true)
    val pngOutStream = ByteArrayOutputStream()
    origPngBitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOutStream)
    val pngBytes = pngOutStream.toByteArray()

    val oxiOutcome = manager.compressBytes(
      imageId = "inst_png",
      displayName = "alpha.png",
      sourceBytes = pngBytes,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.AUTO, targetWidth = 256, targetHeight = 256),
    ) as SmartCompressionOutcome.Success
    assertEquals(DetectedImageFormat.PNG, oxiOutcome.result.detectedInputFormat)
    assertTrue(oxiOutcome.result.wasLossless)

    val decodedAfter = BitmapFactory.decodeByteArray(oxiOutcome.outputBytes, 0, oxiOutcome.outputBytes.size)
    assertEquals(origPngBitmap.width, decodedAfter.width)
    assertEquals(origPngBitmap.height, decodedAfter.height)
    assertEquals(origPngBitmap.getPixel(128, 128), decodedAfter.getPixel(128, 128))
    assertEquals(origPngBitmap.getPixel(0, 0), decodedAfter.getPixel(0, 0))

    // 3. libwebp lossless & lossy encoding
    val webpOutcome = manager.compressBytes(
      imageId = "inst_webp",
      displayName = "alpha.png",
      sourceBytes = pngBytes,
      config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.WEBP, targetWidth = 256, targetHeight = 256),
    ) as SmartCompressionOutcome.Success
    assertEquals(CodecEngineType.LIBWEBP, webpOutcome.result.engineUsed)
    assertEquals(OutputFormat.WEBP, webpOutcome.result.outputFormat)

    // 4. Disk-backed direct-to-file native MozJPEG encoding
    val tempSource = java.io.File(context.cacheDir, "inst_direct_src.jpg").apply {
      writeBytes(jpgBytes)
    }
    try {
      val fileOutcome = manager.compressFile(
        imageId = "inst_jpg_file",
        displayName = "sample.jpg",
        sourceFile = tempSource,
        config = CompressionConfig(compressionMode = CompressionMode.BALANCED, outputFormat = OutputFormat.JPEG, targetWidth = 256, targetHeight = 256),
      ) as SmartCompressionOutcome.Success
      val outputPath = fileOutcome.result.outputFilePath
      assertTrue("Disk-backed output file must exist", outputPath != null && java.io.File(outputPath).exists())
      assertTrue(fileOutcome.result.compressedBytes > 0L)
      outputPath?.let { java.io.File(it).delete() }
    } finally {
      tempSource.delete()
      origPngBitmap.recycle()
      decodedAfter.recycle()
    }
  }
}
