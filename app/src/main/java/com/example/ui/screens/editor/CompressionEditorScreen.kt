package com.example.ui.screens.editor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import com.example.data.Formatters
import com.example.domain.model.AdvancedCodecSettings
import com.example.domain.model.CompressionMode
import com.example.domain.model.ExifMode
import com.example.domain.model.OutputFormat
import com.example.domain.model.SizeUnit
import com.example.ui.components.AdvancedCodecCard
import com.example.ui.components.BeforeAfterPreview
import com.example.ui.components.CompressionTargetCard
import com.example.ui.components.DimensionEditorCard
import com.example.ui.components.ExifPolicyCard
import com.example.ui.components.FormatSelectorCard
import com.example.ui.components.SizeComparisonCard
import com.example.ui.theme.ShrinkLabMonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionEditorScreen(
  uiState: EditorUiState,
  onNavigateBack: () -> Unit,
  onOpenMetadataEditor: (String) -> Unit,
  onModeSelected: (CompressionMode) -> Unit,
  onTargetChanged: (Int, SizeUnit?) -> Unit,
  onUnitChanged: (SizeUnit) -> Unit,
  onQualityChange: (Int) -> Unit,
  onFormatSelected: (OutputFormat) -> Unit,
  onWidthChange: (String) -> Unit,
  onHeightChange: (String) -> Unit,
  onToggleAspectLock: () -> Unit,
  onApplyScalePreset: (ScalePreset) -> Unit,
  onExifModeSelected: (ExifMode) -> Unit,
  onToggleAdvancedCodec: () -> Unit,
  onUpdateAdvancedCodec: ((AdvancedCodecSettings) -> AdvancedCodecSettings) -> Unit,
  onSplitFractionChange: (Float) -> Unit,
  onToggleCompareMode: (Boolean) -> Unit,
  onCompressNow: () -> Unit,
  onCancelCompression: () -> Unit,
  onSaveToGallery: () -> Unit,
  onShareOutput: () -> Unit,
  onResetConfig: () -> Unit,
  onRefreshMetadata: () -> Unit,
  onMessageShown: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pendingLegacyAction by remember { mutableStateOf<String?>(null) }

  val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    val action = pendingLegacyAction
    pendingLegacyAction = null
    if (granted) {
      when (action) {
        "compress" -> onCompressNow()
        "save" -> onSaveToGallery()
      }
    } else {
      if (action == "compress") {
        onCompressNow()
      }
      scope.launch {
        snackbarHostState.showSnackbar(
          if (action == "compress") {
            "Storage permission denied — saved to cache only. Grant storage permission to save to Gallery."
          } else {
            "Storage permission is required on Android 7–9 to save images to Gallery."
          },
        )
      }
    }
  }

  fun runWithLegacyStoragePermission(action: String, block: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      block()
      return
    }
    val hasPerm = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.WRITE_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED
    if (hasPerm) {
      block()
    } else {
      pendingLegacyAction = action
      legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
  }

  LifecycleResumeEffect(Unit) {
    onRefreshMetadata()
    onPauseOrDispose { }
  }

  LaunchedEffect(uiState.saveSuccessMessage) {
    uiState.saveSuccessMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onMessageShown()
    }
  }

  val image = uiState.image
  val estimate = uiState.estimate
  val result = uiState.result

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Single Photo Editor",
              style = MaterialTheme.typography.titleLarge,
            )
            if (image != null) {
              Text(
                text = "${image.displayName} • ${image.detectedFormat.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("editor_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        actions = {
          if (image != null) {
            IconButton(
              onClick = { onOpenMetadataEditor(image.id) },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("editor_top_metadata_button"),
            ) {
              Icon(
                imageVector = ShrinkLabIcons.DataObject,
                contentDescription = "Metadata Editor",
              )
            }
          }
          IconButton(
            onClick = onResetConfig,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("editor_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = "Reset settings",
            )
          }
        },
      )
    },
    bottomBar = {
      if (image != null) {
        Surface(
          tonalElevation = 2.dp,
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AnimatedVisibility(visible = uiState.isCompressing) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  LinearProgressIndicator(
                    progress = { uiState.compressionProgress },
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Text(
                    text = uiState.compressionStageLabel,
                    style = ShrinkLabMonoStyle,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (uiState.isCompressing) {
                  OutlinedButton(
                    onClick = onCancelCompression,
                    shape = CircleShape,
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(48.dp)
                      .testTag("cancel_compression_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Close,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cancel Compression")
                  }
                } else {
                  Button(
                    onClick = { runWithLegacyStoragePermission("compress", onCompressNow) },
                    shape = CircleShape,
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("compress_now_button"),
                  ) {
                    Icon(
                      imageVector = ShrinkLabIcons.RocketLaunch,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (result != null) "Re-Compress" else "Compress Now")
                  }

                  if (result != null) {
                    if (!result.savedToGallery) {
                      OutlinedButton(
                        onClick = { runWithLegacyStoragePermission("save", onSaveToGallery) },
                        shape = CircleShape,
                        modifier = Modifier
                          .height(48.dp)
                          .testTag("save_output_button"),
                      ) {
                        Icon(
                          imageVector = ShrinkLabIcons.SaveAlt,
                          contentDescription = null,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                      }
                    }

                    FilledTonalButton(
                      onClick = onShareOutput,
                      shape = CircleShape,
                      modifier = Modifier
                        .height(48.dp)
                        .testTag("share_output_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Share")
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    if (image == null || estimate == null) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Text("Loading workspace...")
      }
      return@Scaffold
    }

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          BeforeAfterPreview(
            image = image,
            quality = uiState.config.quality,
            outputFormat = result?.outputFormat ?: estimate.resolvedFormat,
            estimatedOutputBytes = result?.compressedBytes ?: estimate.estimatedBytes,
            actualOutputFilePath = result?.outputFilePath ?: estimate.previewFilePath,
            splitFraction = uiState.splitFraction,
            onSplitFractionChange = onSplitFractionChange,
            isToggleAfterMode = uiState.isToggleAfterMode,
            onToggleModeChange = onToggleCompareMode,
          )
        }

        item {
          SizeComparisonCard(
            originalBytes = image.originalSizeBytes,
            targetBytes = result?.compressedBytes ?: estimate.estimatedBytes,
            savingsPercent = result?.savingsPercent ?: estimate.savingsPercent,
            isActualResult = result != null,
            outputDimensions = Formatters.formatDimensions(
              result?.outputWidth ?: estimate.outputWidth,
              result?.outputHeight ?: estimate.outputHeight,
            ),
            formatLabel = "${(result?.outputFormat ?: estimate.resolvedFormat).label} • ${(result?.engineUsed ?: estimate.resolvedEngine).shortTag}",
            elapsedMillis = result?.elapsedMillis,
            isExactEstimate = estimate.isExactMeasurement,
            isMeasuring = uiState.isMeasuringEstimate && result == null,
            modifier = Modifier.testTag("size_comparison_card"),
          )
        }

        if (uiState.errorMessage != null) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_error_banner"),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(ShrinkLabIcons.ErrorOutline, contentDescription = null)
                Text(
                  text = uiState.errorMessage,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          }
        }

        if (result != null) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("actual_stats_banner"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = when {
                    result.keptOriginalBecauseLarger && result.savedToGallery ->
                      "Original Retained • Saved to Pictures/ShrinkLab"
                    result.keptOriginalBecauseLarger ->
                      "Original Retained • Already Optimal"
                    result.savedToGallery ->
                      "Saved to Pictures/ShrinkLab • ${result.displayName}"
                    else ->
                      "Output Ready • ${result.displayName}"
                  },
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "${result.detectedInputFormat.label} → ${result.engineUsed.displayName} • Saved ${Formatters.formatSignedBytesDelta(result.savedBytes)}",
                  style = ShrinkLabMonoStyle,
                )
                Text(
                  text = buildString {
                    append(result.engineDetail)
                    if (result.wasLossless) append(" • Lossless")
                    if (result.preservedAnimation) append(" • Animation preserved")
                  },
                  style = MaterialTheme.typography.labelSmall,
                )
              }
            }
          }
        }

        item {
          CompressionTargetCard(
            compressionMode = uiState.config.compressionMode,
            targetKB = uiState.config.targetSizeKB,
            targetUnit = uiState.config.targetUnit,
            quality = uiState.config.quality,
            supportsLossy = estimate.resolvedFormat.supportsLossy,
            onModeSelected = onModeSelected,
            onTargetChanged = onTargetChanged,
            onUnitChanged = onUnitChanged,
            onQualityChange = onQualityChange,
          )
        }

        item {
          FormatSelectorCard(
            selectedFormat = uiState.config.outputFormat,
            resolvedEngineLabel = "Engine: ${estimate.resolvedEngine.displayName}",
            onFormatSelected = onFormatSelected,
          )
        }

        item {
          AdvancedCodecCard(
            expanded = uiState.showAdvancedCodecSettings,
            settings = uiState.config.advanced,
            onToggleExpand = onToggleAdvancedCodec,
            onUpdate = onUpdateAdvancedCodec,
          )
        }

        item {
          DimensionEditorCard(
            widthInput = uiState.widthInput,
            heightInput = uiState.heightInput,
            originalWidth = image.originalWidth,
            originalHeight = image.originalHeight,
            lockAspectRatio = uiState.config.lockAspectRatio,
            onWidthChange = onWidthChange,
            onHeightChange = onHeightChange,
            onToggleAspectLock = onToggleAspectLock,
            onApplyPreset = onApplyScalePreset,
          )
        }

        item {
          ExifPolicyCard(
            selectedMode = uiState.config.exifMode,
            exifBytesRemaining = estimate.exifBytesRemaining,
            onSelectMode = onExifModeSelected,
            onOpenMetadataEditor = { onOpenMetadataEditor(image.id) },
          )
        }

        item {
          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
}
