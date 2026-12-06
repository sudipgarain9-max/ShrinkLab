package com.example

import com.example.data.Formatters
import com.example.domain.engine.MemoryBudgetCalculator
import com.example.domain.model.SizeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure JVM unit tests for ShrinkLab formatting and memory budget utilities.
 */
class ExampleUnitTest {

  @Test
  fun formattersFormatSizesTargetsAndSavingsConsistently() {
    assertEquals("512 B", Formatters.formatBytes(512L))
    assertEquals("125 KB", Formatters.formatBytes(125_000L))
    assertEquals("2.5 MB", Formatters.formatBytes(2_500_000L))
    assertEquals("200 KB", Formatters.formatTargetLabel(200, SizeUnit.KB))
    assertEquals("1.5 MB", Formatters.formatTargetLabel(1_500, SizeUnit.MB))
    assertEquals("62% saved", Formatters.formatSavingsPercent(62.4f))
    assertEquals("-400 KB", Formatters.formatSignedBytesDelta(400_000L))
    assertEquals("1920 × 1080", Formatters.formatDimensions(1920, 1080))
    assertEquals("1.25s", Formatters.formatDuration(1_250L))
  }

  @Test
  fun memoryBudgetCalculatorComputesSafeDownsamplingAndBounds() {
    val bytes12Mp = MemoryBudgetCalculator.estimateDecodeBytes(4000, 3000, 4)
    assertEquals(48_000_000L, bytes12Mp)
    val sampleSize = MemoryBudgetCalculator.calculateInSampleSize(
      sourceWidth = 4000,
      sourceHeight = 3000,
      targetWidth = 1000,
      targetHeight = 750,
    )
    assertEquals(4, sampleSize)
    assertEquals(0, sampleSize and (sampleSize - 1))
  }
}
