package com.example.ui.components

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Formatters
import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.CompressionMode
import com.example.domain.model.ExifMode
import com.example.domain.model.OutputFormat
import com.example.domain.model.SizeUnit
import com.example.ui.screens.editor.ScalePreset
import com.example.ui.theme.ShrinkLabMonoStyle
import kotlin.math.roundToInt

data class TargetPreset(val label: String, val kb: Int, val unit: SizeUnit)

val TARGET_PRESETS = listOf(
  TargetPreset("50 KB", 50, SizeUnit.KB),
  TargetPreset("100 KB", 100, SizeUnit.KB),
  TargetPreset("200 KB", 200, SizeUnit.KB),
  TargetPreset("500 KB", 500, SizeUnit.KB),
  TargetPreset("1 MB", 1000, SizeUnit.MB),
)

@Composable
fun ImageThumbnail(
  contentUri: Uri?,
  @DrawableRes demoDrawableRes: Int?,
  contentDescription: String,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  cachedFilePath: String? = null,
  @RawRes demoRawRes: Int? = null,
) {
  val cachedFile = remember(cachedFilePath) {
    cachedFilePath?.let { java.io.File(it) }?.takeIf { it.exists() && it.length() > 0L }
  }
  when {
    demoDrawableRes != null -> {
      Image(
        painter = painterResource(id = demoDrawableRes),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
      )
    }
    demoRawRes != null -> {
      AsyncImage(
        model = demoRawRes,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
      )
    }
    cachedFile != null -> {
      AsyncImage(
        model = cachedFile,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
      )
    }
    contentUri != null -> {
      AsyncImage(
        model = contentUri,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
      )
    }
    else -> {
      Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = ShrinkLabIcons.Photo,
          contentDescription = contentDescription,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun SavingsBadge(
  savingsPercent: Float,
  modifier: Modifier = Modifier,
) {
  val isSaved = savingsPercent >= 0f
  val containerColor = if (isSaved) {
    MaterialTheme.colorScheme.tertiaryContainer
  } else {
    MaterialTheme.colorScheme.errorContainer
  }
  val contentColor = if (isSaved) {
    MaterialTheme.colorScheme.onTertiaryContainer
  } else {
    MaterialTheme.colorScheme.onErrorContainer
  }

  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = RoundedCornerShape(999.dp),
    modifier = modifier,
  ) {
    Text(
      text = Formatters.formatSavingsPercent(savingsPercent),
      style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompressionTargetCard(
  compressionMode: CompressionMode,
  targetKB: Int,
  targetUnit: SizeUnit,
  quality: Int,
  supportsLossy: Boolean,
  onModeSelected: (CompressionMode) -> Unit,
  onTargetChanged: (Int, SizeUnit?) -> Unit,
  onUnitChanged: (SizeUnit) -> Unit,
  onQualityChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var numericDraft by remember(targetKB, targetUnit) {
    mutableStateOf(
      if (targetUnit == SizeUnit.MB) {
        String.format(java.util.Locale.US, "%.2f", targetKB / 1_000.0).trimEnd('0').trimEnd('.')
      } else {
        targetKB.toString()
      },
    )
  }

  LaunchedEffect(targetKB, targetUnit) {
    numericDraft = if (targetUnit == SizeUnit.MB) {
      String.format(java.util.Locale.US, "%.2f", targetKB / 1_000.0).trimEnd('0').trimEnd('.')
    } else {
      targetKB.toString()
    }
  }

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Compression Mode",
          style = MaterialTheme.typography.titleSmall,
        )
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          shape = RoundedCornerShape(999.dp),
        ) {
          Text(
            text = compressionMode.shortLabel,
            style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      // 5 Smart Modes + Target-Size KB/MB selector
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        CompressionMode.entries.forEach { mode ->
          val selected = compressionMode == mode
          FilterChip(
            selected = selected,
            onClick = { onModeSelected(mode) },
            leadingIcon = if (selected) {
              {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp),
                )
              }
            } else {
              null
            },
            label = { Text(mode.shortLabel) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.testTag("mode_${mode.name.lowercase()}"),
          )
        }
      }

      Text(
        text = compressionMode.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (compressionMode == CompressionMode.TARGET_SIZE) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Max size per photo",
            style = MaterialTheme.typography.titleSmall,
          )
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              text = "≤ ${Formatters.formatTargetLabel(targetKB, targetUnit)} each",
              style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TARGET_PRESETS.forEach { preset ->
            val selected = targetKB == preset.kb
            FilterChip(
              selected = selected,
              onClick = { onTargetChanged(preset.kb, preset.unit) },
              leadingIcon = if (selected) {
                {
                  Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                  )
                }
              } else {
                null
              },
              label = { Text(preset.label, style = ShrinkLabMonoStyle) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
              modifier = Modifier.testTag("target_preset_${preset.kb}"),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = numericDraft,
            onValueChange = { raw ->
              numericDraft = raw
              raw.toDoubleOrNull()?.let { parsed ->
                if (parsed > 0.0) {
                  val kb = if (targetUnit == SizeUnit.MB) {
                    (parsed * 1_000.0).roundToInt().coerceIn(10, 5000)
                  } else {
                    parsed.roundToInt().coerceIn(10, 5000)
                  }
                  onTargetChanged(kb, null)
                }
              }
            },
            label = { Text("Exact Limit") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
              keyboardType = if (targetUnit == SizeUnit.MB) KeyboardType.Decimal else KeyboardType.Number,
            ),
            textStyle = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier
              .weight(1f)
              .testTag("target_exact_input"),
          )

          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(modifier = Modifier.padding(4.dp)) {
              SizeUnit.entries.forEach { unit ->
                val active = targetUnit == unit
                Surface(
                  color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                  contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onUnitChanged(unit) }
                    .minimumInteractiveComponentSize()
                    .testTag("unit_toggle_${unit.name.lowercase()}"),
                ) {
                  Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(unit.label, style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Slider(
            value = targetKB.coerceIn(20, 2000).toFloat(),
            onValueChange = { onTargetChanged((it / 10f).roundToInt() * 10, null) },
            valueRange = 20f..2000f,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("target_size_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            listOf("20 KB", "500 KB", "1 MB", "2 MB").forEach { lbl ->
              Text(
                text = lbl,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else if (compressionMode != CompressionMode.LOSSLESS) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (supportsLossy) "Quality Fine-Tune" else "OxiPNG Effort Mapping",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            text = if (supportsLossy) "$quality%" else "Lossless ($quality)",
            style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Slider(
            value = quality.toFloat(),
            onValueChange = { onQualityChange(((it / 5f).roundToInt() * 5).coerceIn(10, 100)) },
            valueRange = 10f..100f,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quality_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Smaller File",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Balanced",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "Best Quality",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
fun AdvancedCodecCard(
  expanded: Boolean,
  settings: AdvancedCodecSettings,
  onToggleExpand: () -> Unit,
  onUpdate: ((AdvancedCodecSettings) -> AdvancedCodecSettings) -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
          .minimumInteractiveComponentSize()
          .testTag("advanced_codec_toggle"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = ShrinkLabIcons.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text(
              text = "Advanced Codec Settings",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "MozJPEG progressive • OxiPNG L${settings.pngOptimizationLevel} • WebP E${settings.webpEffort}",
              style = ShrinkLabMonoStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Icon(
          imageVector = if (expanded) ShrinkLabIcons.ExpandLess else ShrinkLabIcons.ExpandMore,
          contentDescription = if (expanded) "Collapse" else "Expand",
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(top = 10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("MozJPEG Progressive Scans", style = MaterialTheme.typography.bodyMedium)
              Text(
                "Smaller files & progressive loading",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.jpegProgressive,
              onCheckedChange = { checked -> onUpdate { it.copy(jpegProgressive = checked) } },
              modifier = Modifier.testTag("adv_jpeg_progressive"),
            )
          }

          Column {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("OxiPNG Optimization Level", style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "Level ${settings.pngOptimizationLevel} (Lossless)",
                style = ShrinkLabMonoStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = settings.pngOptimizationLevel.toFloat(),
              onValueChange = { v -> onUpdate { it.copy(pngOptimizationLevel = v.roundToInt().coerceIn(0, 6)) } },
              valueRange = 0f..6f,
              steps = 5,
              modifier = Modifier.testTag("adv_png_level_slider"),
            )
          }

          Column {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("libwebp Compression Effort", style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "Method ${settings.webpEffort} / 6",
                style = ShrinkLabMonoStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = settings.webpEffort.toFloat(),
              onValueChange = { v -> onUpdate { it.copy(webpEffort = v.roundToInt().coerceIn(0, 6)) } },
              valueRange = 0f..6f,
              steps = 5,
              modifier = Modifier.testTag("adv_webp_effort_slider"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("libwebp Lossless Mode", style = MaterialTheme.typography.bodyMedium)
              Text(
                "Preserve exact RGBA pixels on WebP output",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.webpLossless,
              onCheckedChange = { checked -> onUpdate { it.copy(webpLossless = checked) } },
              modifier = Modifier.testTag("adv_webp_lossless"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Allow Larger Output", style = MaterialTheme.typography.bodyMedium)
              Text(
                "When off, keeps original if compressed file is larger",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.allowLargerOutput,
              onCheckedChange = { checked -> onUpdate { it.copy(allowLargerOutput = checked) } },
              modifier = Modifier.testTag("adv_allow_larger"),
            )
          }
        }
      }
    }
  }
}

@Composable
fun SizeComparisonCard(
  originalBytes: Long,
  targetBytes: Long,
  savingsPercent: Float,
  isActualResult: Boolean,
  outputDimensions: String,
  formatLabel: String,
  elapsedMillis: Long? = null,
  isExactEstimate: Boolean = false,
  isMeasuring: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = if (isActualResult) "Original Size" else "Input Size",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
          )
          Text(
            text = Formatters.formatBytes(originalBytes),
            style = ShrinkLabMonoStyle.copy(
              fontSize = MaterialTheme.typography.titleMedium.fontSize,
              fontWeight = FontWeight.Bold,
            ),
          )
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "$formatLabel • $outputDimensions",
            style = ShrinkLabMonoStyle,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (elapsedMillis != null) {
            Text(
              text = "Completed in ${Formatters.formatDuration(elapsedMillis)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = when {
              isActualResult -> "Compressed"
              isExactEstimate -> "Exact Output"
              isMeasuring -> "Measuring..."
              else -> "Est. Output"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
          )
          AnimatedContent(
            targetState = Formatters.formatBytes(targetBytes),
            label = "target_size_anim",
          ) { formattedSize ->
            Text(
              text = formattedSize,
              style = ShrinkLabMonoStyle.copy(
                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                fontWeight = FontWeight.Bold,
              ),
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (!isActualResult && isMeasuring) {
            CircularProgressIndicator(
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(14.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Outlined.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(16.dp),
            )
          }
          Text(
            text = when {
              isActualResult -> "Native output verified"
              isMeasuring -> "Calculating exact size..."
              isExactEstimate -> "Exact native size verified"
              else -> "Smart engine estimate"
            },
            style = MaterialTheme.typography.labelMedium,
          )
        }
        SavingsBadge(savingsPercent = savingsPercent)
      }
    }
  }
}

@Composable
fun FormatSelectorCard(
  selectedFormat: OutputFormat,
  resolvedEngineLabel: String? = null,
  onFormatSelected: (OutputFormat) -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Output Format",
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = resolvedEngineLabel ?: selectedFormat.mimeType,
          style = ShrinkLabMonoStyle,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        OutputFormat.entries.forEachIndexed { index, format ->
          SegmentedButton(
            selected = format == selectedFormat,
            onClick = { onFormatSelected(format) },
            shape = SegmentedButtonDefaults.itemShape(
              index = index,
              count = OutputFormat.entries.size,
            ),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("format_option_${format.name.lowercase()}"),
          ) {
            Text(
              text = format.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Text(
        text = selectedFormat.summary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DimensionEditorCard(
  widthInput: String,
  heightInput: String,
  originalWidth: Int,
  originalHeight: Int,
  lockAspectRatio: Boolean,
  onWidthChange: (String) -> Unit,
  onHeightChange: (String) -> Unit,
  onToggleAspectLock: () -> Unit,
  onApplyPreset: (ScalePreset) -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Output Dimensions",
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = "Source: ${Formatters.formatDimensions(originalWidth, originalHeight)}",
          style = ShrinkLabMonoStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = widthInput,
          onValueChange = onWidthChange,
          label = { Text("Width (px)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          textStyle = ShrinkLabMonoStyle,
          modifier = Modifier
            .weight(1f)
            .testTag("width_input"),
        )

        IconButton(
          onClick = onToggleAspectLock,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("aspect_lock_button"),
        ) {
          Icon(
            imageVector = if (lockAspectRatio) Icons.Filled.Lock else ShrinkLabIcons.LockOpen,
            contentDescription = if (lockAspectRatio) "Unlock aspect ratio" else "Lock aspect ratio",
            tint = if (lockAspectRatio) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          )
        }

        OutlinedTextField(
          value = heightInput,
          onValueChange = onHeightChange,
          label = { Text("Height (px)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          textStyle = ShrinkLabMonoStyle,
          modifier = Modifier
            .weight(1f)
            .testTag("height_input"),
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ScalePreset.entries.forEach { preset ->
          val targetW = (originalWidth * preset.multiplier).roundToInt()
          val isMatched = widthInput.toIntOrNull() == targetW
          FilterChip(
            selected = isMatched,
            onClick = { onApplyPreset(preset) },
            label = { Text(preset.label) },
            modifier = Modifier.testTag("scale_preset_${preset.name.lowercase()}"),
          )
        }
      }
    }
  }
}

@Composable
fun ExifPolicyCard(
  selectedMode: ExifMode,
  exifBytesRemaining: Long,
  onSelectMode: (ExifMode) -> Unit,
  onOpenMetadataEditor: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = ShrinkLabIcons.PrivacyTip,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "EXIF & Privacy",
            style = MaterialTheme.typography.titleSmall,
          )
        }
        Text(
          text = if (exifBytesRemaining == 0L) "0 B EXIF" else "~${Formatters.formatBytes(exifBytesRemaining)}",
          style = ShrinkLabMonoStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        ExifMode.entries.forEachIndexed { index, mode ->
          SegmentedButton(
            selected = mode == selectedMode,
            onClick = { onSelectMode(mode) },
            shape = SegmentedButtonDefaults.itemShape(
              index = index,
              count = ExifMode.entries.size,
            ),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("exif_mode_${mode.name.lowercase()}"),
          ) {
            Text(
              text = mode.shortLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Text(
        text = selectedMode.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (onOpenMetadataEditor != null) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenMetadataEditor)
            .minimumInteractiveComponentSize()
            .testTag("open_metadata_editor_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Metadata Editor",
              style = MaterialTheme.typography.labelLarge,
            )
            Text(
              text = "Customize →",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}
