package com.example.data

import com.example.domain.model.SizeUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {
  const val BYTES_PER_KB: Long = 1_000L
  const val BYTES_PER_MB: Long = 1_000_000L
  const val KB_PER_MB: Int = 1_000

  fun formatBytes(bytes: Long): String {
    val safe = abs(bytes)
    return when {
      safe >= 999_500L -> String.format(Locale.US, "%.1f MB", safe / 1_000_000.0)
      safe >= BYTES_PER_KB -> "${(safe / 1_000.0).roundToInt()} KB"
      else -> "$safe B"
    }
  }

  fun formatSizeMB(bytes: Long): String {
    val safe = abs(bytes)
    return if (safe >= 999_500L) {
      String.format(Locale.US, "%.1f MB", safe / 1_000_000.0)
    } else if (safe >= BYTES_PER_KB) {
      "${(safe / 1_000.0).roundToInt()} KB"
    } else {
      "$safe B"
    }
  }

  fun formatTargetLabel(targetKB: Int, unit: SizeUnit): String {
    return if (unit == SizeUnit.MB) {
      val mb = targetKB / 1_000.0
      val formatted = if (abs(mb - mb.roundToInt()) < 0.01) {
        mb.roundToInt().toString()
      } else {
        String.format(Locale.US, "%.2f", mb).trimEnd('0').trimEnd('.')
      }
      "$formatted MB"
    } else {
      "$targetKB KB"
    }
  }

  fun formatSignedBytesDelta(savedBytes: Long): String {
    return if (savedBytes >= 0L) {
      "-${formatBytes(savedBytes)}"
    } else {
      "+${formatBytes(abs(savedBytes))}"
    }
  }

  fun formatSavingsPercent(percent: Float): String {
    val rounded = percent.roundToInt()
    return if (rounded >= 0) "$rounded% saved" else "+${abs(rounded)}%"
  }

  fun formatDimensions(width: Int, height: Int): String = "$width × $height"

  fun formatDuration(millis: Long): String {
    return if (millis >= 1000L) {
      String.format(Locale.US, "%.2fs", millis / 1000.0)
    } else {
      "${millis}ms"
    }
  }
}
