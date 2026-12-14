package com.example.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.domain.model.AppSettings
import com.example.domain.model.PaletteSeed
import com.example.ui.theme.ShrinkLabMonoStyle
import com.example.ui.theme.previewColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAboutScreen(
  settings: AppSettings,
  nativeVersionSummary: String,
  onNavigateBack: () -> Unit,
  onCycleThemeMode: () -> Unit,
  onSelectPaletteSeed: (PaletteSeed) -> Unit,
  onDynamicColorChange: (Boolean) -> Unit,
  onCycleDefaultTarget: () -> Unit,
  onCycleDefaultFormat: () -> Unit,
  onToggleAutoScale: (Boolean) -> Unit,
  onToggleStripMetadata: (Boolean) -> Unit,
  onToggleKeepOriginals: (Boolean) -> Unit,
  onTogglePreserveDate: (Boolean) -> Unit,
  onResetDefaults: () -> Unit,
  modifier: Modifier = Modifier,
  showBackButton: Boolean = true,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var aboutDialogTopic by remember { mutableStateOf<Pair<String, String>?>(null) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = if (showBackButton) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          if (showBackButton) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = {
              onResetDefaults()
              scope.launch { snackbarHostState.showSnackbar("Restored default settings") }
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("settings_reset_defaults_button"),
          ) {
            Icon(
              imageVector = ShrinkLabIcons.RestartAlt,
              contentDescription = "Reset defaults",
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // General Section
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "General",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SettingsValueRow(
                  label = "Theme",
                  value = settings.themeMode.label,
                  onClick = onCycleThemeMode,
                  testTag = "settings_theme_row",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Color Palette Selector (4 M3 HCT Swatches)
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(
                      text = "Color Palette",
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      text = if (settings.useDynamicColor) "System Material You" else settings.paletteSeed.displayName,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaletteSeed.entries.forEach { seed ->
                      val colors = seed.previewColors()
                      val selected = !settings.useDynamicColor && settings.paletteSeed == seed
                      Box(
                        modifier = Modifier
                          .size(28.dp)
                          .clip(CircleShape)
                          .clickable { onSelectPaletteSeed(seed) }
                          .testTag("palette_swatch_${seed.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                      ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                          Box(
                            modifier = Modifier
                              .weight(1f)
                              .fillMaxHeight()
                              .background(colors.primary),
                          )
                          Box(
                            modifier = Modifier
                              .weight(1f)
                              .fillMaxHeight()
                              .background(colors.container),
                          )
                        }
                        if (selected) {
                          Surface(
                            color = Color.Black.copy(alpha = 0.28f),
                            shape = CircleShape,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxSize(),
                          ) {
                            Box(contentAlignment = Alignment.Center) {
                              Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = seed.displayName,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                              )
                            }
                          }
                        }
                      }
                    }
                  }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                  SettingsSwitchRow(
                    label = "Use System Dynamic Color",
                    checked = settings.useDynamicColor,
                    onCheckedChange = onDynamicColorChange,
                    testTag = "dynamic_color_switch",
                  )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsValueRow(
                  label = "Default Target Size",
                  value = Formatters.formatTargetLabel(settings.defaultTargetKB, settings.defaultTargetUnit),
                  onClick = onCycleDefaultTarget,
                  testTag = "settings_default_target_row",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsValueRow(
                  label = "Default Format",
                  value = settings.defaultFormat.label,
                  onClick = onCycleDefaultFormat,
                  testTag = "settings_default_format_row",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      scope.launch {
                        snackbarHostState.showSnackbar("Output directory: /Pictures/Compressor")
                      }
                    }
                    .padding(vertical = 12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(
                      text = "Save Compressed Images To",
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      text = "/Pictures/ShrinkLab",
                      style = ShrinkLabMonoStyle,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        // Batch Engine Section
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Batch Engine",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SettingsSwitchRow(
                  label = "Auto-scale dimensions for strict KB limits",
                  checked = settings.autoScaleForTarget,
                  onCheckedChange = onToggleAutoScale,
                  testTag = "switch_autoscale",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsSwitchRow(
                  label = "Strip metadata automatically in Target Size mode",
                  checked = settings.stripMetadataInTargetMode,
                  onCheckedChange = onToggleStripMetadata,
                  testTag = "switch_strip_meta",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsSwitchRow(
                  label = "Keep Original Images",
                  checked = settings.keepOriginalImages,
                  onCheckedChange = onToggleKeepOriginals,
                  testTag = "switch_keep_originals",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SettingsSwitchRow(
                  label = "Preserve Image Date",
                  checked = settings.preserveImageDate,
                  onCheckedChange = onTogglePreserveDate,
                  testTag = "switch_preserve_date",
                )
              }
            }
          }
        }

        // About Section
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "About",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("about_shrinklab_card"),
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.padding(bottom = 12.dp),
                ) {
                  Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(42.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(ShrinkLabIcons.Image, contentDescription = null)
                    }
                  }
                  Column {
                    Text(
                      text = "ShrinkLab",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                      text = "Version ${com.example.BuildConfig.VERSION_NAME} • Native Multi-Format Engine",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = nativeVersionSummary,
                      style = ShrinkLabMonoStyle,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                AboutActionRow(
                  icon = ShrinkLabIcons.Code,
                  label = "Third-Party Native Codec Licenses",
                  onClick = {
                    aboutDialogTopic = "Third-Party Native Licenses" to
                      "ShrinkLab uses three open-source native compression engines offline:\n\n" +
                      "• MozJPEG v4.1.5 (JPEG/JPG) — BSD-3-Clause, zlib License, and IJG License.\n" +
                      "• OxiPNG v10.2.1 (PNG lossless) — MIT License (with audited permissive Rust dependencies).\n" +
                      "• libwebp v1.6.0 (static WebP lossy & lossless) — BSD-3-Clause + WebM Patent License.\n\n" +
                      "Full license texts and copyright notices are bundled in THIRD_PARTY_LICENSES."
                  },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                AboutActionRow(
                  icon = ShrinkLabIcons.PrivacyTip,
                  label = "Privacy Policy",
                  onClick = {
                    aboutDialogTopic = "Privacy Policy" to
                      "ShrinkLab uses the zero-permission Android Photo Picker and executes MozJPEG, OxiPNG, and libwebp 100% offline on-device without uploading your photos."
                  },
                )
              }
            }
          }
        }

        item {
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }
  }

  aboutDialogTopic?.let { (title, body) ->
    AlertDialog(
      onDismissRequest = { aboutDialogTopic = null },
      title = { Text(title) },
      text = { Text(body) },
      confirmButton = {
        TextButton(onClick = { aboutDialogTopic = null }) {
          Text("Close")
        }
      },
    )
  }
}

@Composable
private fun SettingsValueRow(
  label: String,
  value: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .padding(vertical = 12.dp)
      .testTag(testTag),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier
        .weight(1f)
        .padding(end = 12.dp),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun AboutActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}
