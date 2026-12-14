package com.example.ui.screens.batch

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Share
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.data.Formatters
import com.example.domain.model.BatchItemStatus
import com.example.domain.model.BatchQueueItem
import com.example.domain.model.CompressionMode
import com.example.domain.model.MetadataKeepFlags
import com.example.domain.model.MetadataPreset
import com.example.domain.model.OutputFormat
import com.example.domain.model.SizeUnit
import com.example.ui.components.CompressionTargetCard
import com.example.ui.components.ImageThumbnail
import com.example.ui.theme.ShrinkLabMonoStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchCompressionScreen(
  uiState: BatchUiState,
  onNavigateBack: () -> Unit,
  onAppendPickedUris: (List<android.net.Uri>) -> Unit,
  onRemoveItem: (String) -> Unit,
  onOpenItemInEditor: (String) -> Unit,
  onModeSelected: (CompressionMode) -> Unit,
  onTargetChanged: (Int, SizeUnit?) -> Unit,
  onUnitChanged: (SizeUnit) -> Unit,
  onQualityChange: (Int) -> Unit,
  onFormatSelected: (OutputFormat) -> Unit,
  onToggleAutoScale: (Boolean) -> Unit,
  onOpenMetadataSheet: () -> Unit,
  onCloseMetadataSheet: () -> Unit,
  onSelectMetadataPreset: (MetadataPreset) -> Unit,
  onToggleMetadataFlag: ((MetadataKeepFlags) -> MetadataKeepFlags) -> Unit,
  onResetMetadata: () -> Unit,
  onRunBatch: () -> Unit,
  onCancelBatch: () -> Unit,
  onSaveBatchToGallery: () -> Unit,
  onShareBatch: () -> Unit,
  onDismissCompletionSheet: () -> Unit,
  onMessageShown: () -> Unit,
  modifier: Modifier = Modifier,
  showBackButton: Boolean = true,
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
        "batch" -> onRunBatch()
        "save" -> onSaveBatchToGallery()
      }
    } else {
      if (action == "batch") {
        onRunBatch()
      }
      scope.launch {
        snackbarHostState.showSnackbar(
          if (action == "batch") {
            "Storage permission denied — batch saved to cache only. Grant storage permission to save to Gallery."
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

  val multiPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
  ) { uris ->
    if (uris.isNotEmpty()) {
      onAppendPickedUris(uris)
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    uiState.statusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onMessageShown()
    }
  }

  val targetDisplay = Formatters.formatTargetLabel(uiState.targetKB, uiState.targetUnit)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = if (showBackButton) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Batch Compress",
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          if (showBackButton) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("batch_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Home",
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = {
              multiPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("batch_add_photos_button"),
          ) {
            Icon(
              imageVector = ShrinkLabIcons.AddPhotoAlternate,
              contentDescription = "Add photos",
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.padding(end = 12.dp),
          ) {
            Text(
              text = "${uiState.items.size} ${if (uiState.items.size == 1) "photo" else "photos"}",
              style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        },
      )
    },
    bottomBar = {
      if (uiState.items.isNotEmpty()) {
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
              AnimatedVisibility(visible = uiState.isRunning) {
                val progress = if (uiState.items.isNotEmpty()) {
                  (uiState.completedCount + uiState.failedCount).toFloat() / uiState.items.size.toFloat()
                } else {
                  0f
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                  )
                  Text(
                    text = uiState.currentStageLabel.ifBlank {
                      "Compressing ${uiState.completedCount + uiState.failedCount} of ${uiState.items.size}..."
                    },
                    style = ShrinkLabMonoStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (uiState.isRunning) {
                  OutlinedButton(
                    onClick = onCancelBatch,
                    shape = CircleShape,
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(48.dp)
                      .testTag("cancel_batch_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Close,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel Batch")
                  }
                } else {
                  FilledTonalButton(
                    onClick = onOpenMetadataSheet,
                    shape = CircleShape,
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("batch_metadata_button"),
                  ) {
                    Icon(
                      imageVector = ShrinkLabIcons.DataObject,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Metadata")
                  }

                  Button(
                    onClick = { runWithLegacyStoragePermission("batch", onRunBatch) },
                    shape = CircleShape,
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("run_batch_button"),
                  ) {
                    Icon(
                      imageVector = ShrinkLabIcons.RocketLaunch,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Compress Now")
                  }
                }
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (uiState.items.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = ShrinkLabIcons.Collections,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(52.dp),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "No Photos Selected",
            style = MaterialTheme.typography.titleLarge,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Select photos first to configure per-photo target KB/MB limits.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(18.dp))
          Button(
            onClick = {
              multiPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            shape = CircleShape,
            modifier = Modifier.testTag("empty_batch_pick_button"),
          ) {
            Text("Pick Photos")
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Selected Photos Thumbnail Strip
          item {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(uiState.items, key = { "strip_${it.image.id}" }) { queueItem ->
                Box(
                  modifier = Modifier
                    .size(width = 62.dp, height = 60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenItemInEditor(queueItem.image.id) }
                    .testTag("strip_thumb_${queueItem.image.id}"),
                ) {
                  ImageThumbnail(
                    contentUri = queueItem.image.contentUri,
                    demoDrawableRes = queueItem.image.demoDrawableRes,
                    demoRawRes = queueItem.image.demoRawRes,
                    cachedFilePath = queueItem.image.cachedFilePath,
                    contentDescription = queueItem.image.displayName,
                    modifier = Modifier.fillMaxSize(),
                  )
                  Box(
                    modifier = Modifier
                      .align(Alignment.BottomCenter)
                      .fillMaxWidth()
                      .background(Color.Black.copy(alpha = 0.65f))
                      .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = Formatters.formatSizeMB(queueItem.image.originalSizeBytes),
                      style = ShrinkLabMonoStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = Color.White,
                      ),
                    )
                  }
                }
              }
            }
          }

          // Compression Target Card (Target Size vs Quality %)
          item {
            CompressionTargetCard(
              compressionMode = uiState.compressionMode,
              targetKB = uiState.targetKB,
              targetUnit = uiState.targetUnit,
              quality = uiState.quality,
              supportsLossy = uiState.outputFormat.supportsLossy,
              onModeSelected = onModeSelected,
              onTargetChanged = onTargetChanged,
              onUnitChanged = onUnitChanged,
              onQualityChange = onQualityChange,
            )
          }

          // Per-Photo Engine Plan
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Per-Photo Engine Plan",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text = "Individual size cap • Tap to edit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          item {
            Card(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                uiState.items.forEachIndexed { index, queueItem ->
                  PerPhotoPlanRow(
                    item = queueItem,
                    isBatchRunning = uiState.isRunning,
                    onClick = { onOpenItemInEditor(queueItem.image.id) },
                    onRemove = { onRemoveItem(queueItem.image.id) },
                  )
                  if (index < uiState.items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                  }
                }
              }
            }
          }

          // Format & Auto-Scale Row
          item {
            Card(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    OutputFormat.entries.forEach { fmt ->
                      val active = uiState.outputFormat == fmt
                      Surface(
                        onClick = { onFormatSelected(fmt) },
                        shape = CircleShape,
                        color = if (active) {
                          MaterialTheme.colorScheme.secondaryContainer
                        } else {
                          MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        contentColor = if (active) {
                          MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                          MaterialTheme.colorScheme.onSurface
                        },
                        border = BorderStroke(
                          1.dp,
                          if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.testTag("batch_format_${fmt.name.lowercase()}"),
                      ) {
                        Text(
                          text = fmt.label,
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                      }
                    }
                  }

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "Auto-scale",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                      checked = uiState.autoScaleEnabled,
                      onCheckedChange = onToggleAutoScale,
                      modifier = Modifier.testTag("batch_autoscale_switch"),
                    )
                  }
                }
              }
            }
          }

          // Estimated Batch Result Card
          item {
            val outBytes = if (uiState.isBatchFinished) uiState.totalActualBytes else uiState.totalEstimatedBytes
            val pct = if (uiState.isBatchFinished) uiState.actualSavingsPercent else uiState.estimatedSavingsPercent
            val isMeasuringAny = !uiState.isBatchFinished && uiState.items.any { it.isMeasuringEstimate }
            val allExactMeasured = !uiState.isBatchFinished && uiState.items.isNotEmpty() && uiState.items.all { it.isExactEstimate }
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_summary_card"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(
                      text = "Original Batch",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                      text = Formatters.formatBytes(uiState.totalOriginalBytes),
                      style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
                    )
                  }

                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )

                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = when {
                        uiState.isBatchFinished -> "Compressed Batch"
                        isMeasuringAny -> "Calculating Exact..."
                        allExactMeasured -> "Exact Output Batch"
                        else -> "Est. Batch Output"
                      },
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                      text = "${Formatters.formatBytes(outBytes)} ($pct% saved)",
                      style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.tertiary,
                    )
                  }
                }

                if (uiState.isBatchFinished && uiState.completedCount > 0) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "Auto-saved ${uiState.savedCount}/${uiState.completedCount} to Pictures/ShrinkLab",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    FilledTonalButton(
                      onClick = onShareBatch,
                      shape = CircleShape,
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.testTag("batch_summary_share_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Share All", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                } else if (uiState.compressionMode == CompressionMode.TARGET_SIZE) {
                  Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                      horizontalArrangement = Arrangement.Center,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      if (isMeasuringAny) {
                        CircularProgressIndicator(
                          strokeWidth = 2.dp,
                          modifier = Modifier.size(13.dp),
                        )
                      } else {
                        Icon(
                          imageVector = Icons.Outlined.CheckCircle,
                          contentDescription = null,
                          modifier = Modifier.size(15.dp),
                        )
                      }
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = if (isMeasuringAny) {
                          "Measuring exact native output ≤ $targetDisplay..."
                        } else {
                          "Guaranteed: All ${uiState.items.size} ${if (uiState.items.size == 1) "photo" else "photos"} ≤ $targetDisplay"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      )
                    }
                  }
                }
              }
            }
          }

          item {
            Spacer(modifier = Modifier.height(8.dp))
          }
        }
      }
    }
  }

  // Screen 03: Metadata Editor Modal Bottom Sheet
  if (uiState.showMetadataSheet) {
    MetadataEditorModalSheet(
      preset = uiState.metadataPreset,
      flags = uiState.metadataFlags,
      onSelectPreset = onSelectMetadataPreset,
      onToggleFlag = onToggleMetadataFlag,
      onReset = onResetMetadata,
      onDismiss = onCloseMetadataSheet,
    )
  }

  // Completion Summary Modal Bottom Sheet
  if (uiState.showCompletionSheet) {
    BatchCompletionModalSheet(
      uiState = uiState,
      targetDisplay = targetDisplay,
      onRetrySave = { runWithLegacyStoragePermission("save", onSaveBatchToGallery) },
      onShareAll = onShareBatch,
      onDismiss = onDismissCompletionSheet,
    )
  }
}

@Composable
private fun PerPhotoPlanRow(
  item: BatchQueueItem,
  isBatchRunning: Boolean,
  onClick: () -> Unit,
  onRemove: () -> Unit,
) {
  val outBytes = item.result?.compressedBytes ?: item.estimatedBytes
  val origLabel = Formatters.formatBytes(item.image.originalSizeBytes)
  val outLabel = Formatters.formatBytes(outBytes)
  val summaryLine = if (item.alreadyUnderLimit) {
    "Already ≤ limit ($origLabel kept)"
  } else {
    "$origLabel → $outLabel"
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp)
      .testTag("batch_item_${item.image.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    ImageThumbnail(
      contentUri = item.image.contentUri,
      demoDrawableRes = item.image.demoDrawableRes,
      demoRawRes = item.image.demoRawRes,
      cachedFilePath = item.image.cachedFilePath,
      contentDescription = item.image.displayName,
      modifier = Modifier
        .size(38.dp)
        .clip(RoundedCornerShape(8.dp)),
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = item.image.displayName,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = when (item.status) {
          BatchItemStatus.PROCESSING -> "Running ${item.resolvedEngine.displayName}..."
          BatchItemStatus.COMPLETED -> "Verified • ${item.engineDetail}"
          BatchItemStatus.FAILED -> item.errorMessage?.replace('\n', ' ')?.trim()?.ifBlank { null }
            ?: "Failed to compress"
          BatchItemStatus.CANCELLED -> "Cancelled"
          BatchItemStatus.QUEUED -> when {
            item.isMeasuringEstimate -> "Calculating exact size..."
            item.isExactEstimate -> "Exact • ${item.engineDetail}"
            else -> "${item.image.detectedFormat.label} • ${item.engineDetail}"
          }
        },
        style = MaterialTheme.typography.labelSmall,
        color = when (item.status) {
          BatchItemStatus.PROCESSING -> MaterialTheme.colorScheme.primary
          BatchItemStatus.FAILED -> MaterialTheme.colorScheme.error
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = if (item.status == BatchItemStatus.FAILED) 2 else 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Surface(
      color = if (item.alreadyUnderLimit) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.tertiaryContainer
      },
      contentColor = if (item.alreadyUnderLimit) {
        MaterialTheme.colorScheme.onSecondaryContainer
      } else {
        MaterialTheme.colorScheme.onTertiaryContainer
      },
      shape = CircleShape,
    ) {
      Text(
        text = summaryLine,
        style = ShrinkLabMonoStyle.copy(
          fontSize = MaterialTheme.typography.labelSmall.fontSize,
          fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }

    when (item.status) {
      BatchItemStatus.PROCESSING -> {
        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
      }
      BatchItemStatus.COMPLETED -> {
        Icon(
          imageVector = Icons.Outlined.CheckCircle,
          contentDescription = "Done",
          tint = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.size(18.dp),
        )
      }
      BatchItemStatus.FAILED -> {
        Icon(
          imageVector = Icons.Outlined.Info,
          contentDescription = "Failed",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp),
        )
      }
      BatchItemStatus.QUEUED, BatchItemStatus.CANCELLED -> {
        if (!isBatchRunning) {
          IconButton(
            onClick = onRemove,
            modifier = Modifier
              .size(32.dp)
              .testTag("remove_batch_${item.image.id}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = "Remove ${item.image.displayName}",
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetadataEditorModalSheet(
  preset: MetadataPreset,
  flags: MetadataKeepFlags,
  onSelectPreset: (MetadataPreset) -> Unit,
  onToggleFlag: ((MetadataKeepFlags) -> MetadataKeepFlags) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var showPresetMenu by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Metadata Editor",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("sheet_metadata_close"),
        ) {
          Icon(Icons.Outlined.Close, contentDescription = "Close")
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Preset",
          style = MaterialTheme.typography.labelLarge,
        )
        Box {
          Surface(
            onClick = { showPresetMenu = true },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("metadata_preset_selector"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text = preset.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Choose preset")
            }
          }

          DropdownMenu(
            expanded = showPresetMenu,
            onDismissRequest = { showPresetMenu = false },
          ) {
            MetadataPreset.entries.forEach { option ->
              DropdownMenuItem(
                text = {
                  Column {
                    Text(option.label, style = MaterialTheme.typography.labelLarge)
                    Text(
                      option.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                },
                onClick = {
                  showPresetMenu = false
                  onSelectPreset(option)
                },
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "What to keep",
          style = MaterialTheme.typography.labelLarge,
        )
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            MetadataSwitchRow("Image Description", flags.description) {
              onToggleFlag { it.copy(description = !it.description) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            MetadataSwitchRow("Copyright", flags.copyright) {
              onToggleFlag { it.copy(copyright = !it.copyright) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            MetadataSwitchRow("EXIF Data", flags.exif) {
              onToggleFlag { it.copy(exif = !it.exif) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            MetadataSwitchRow("GPS Location", flags.gps) {
              onToggleFlag { it.copy(gps = !it.gps) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            MetadataSwitchRow("Camera Information", flags.camera) {
              onToggleFlag { it.copy(camera = !it.camera) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            MetadataSwitchRow("Date & Time", flags.datetime) {
              onToggleFlag { it.copy(datetime = !it.datetime) }
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Stripping metadata saves 15–45 KB per photo to help pass strict online form upload portals.",
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = onReset,
          shape = CircleShape,
          modifier = Modifier
            .weight(1f)
            .height(46.dp)
            .testTag("sheet_metadata_reset"),
        ) {
          Text("Reset")
        }
        Button(
          onClick = onDismiss,
          shape = CircleShape,
          modifier = Modifier
            .weight(1f)
            .height(46.dp)
            .testTag("sheet_metadata_done"),
        ) {
          Text("Done")
        }
      }
    }
  }
}

@Composable
private fun MetadataSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
    )
    Switch(
      checked = checked,
      onCheckedChange = { onCheckedChange() },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchCompletionModalSheet(
  uiState: BatchUiState,
  targetDisplay: String,
  onRetrySave: () -> Unit,
  onShareAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Outlined.CheckCircle, contentDescription = null)
            }
          }
          Column {
            Text(
              text = "Batch Compression Done",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = if (uiState.compressionMode == CompressionMode.TARGET_SIZE) {
                "${uiState.completedCount} ${if (uiState.completedCount == 1) "photo" else "photos"} verified ≤ $targetDisplay"
              } else {
                "Auto-saved ${uiState.savedCount} ${if (uiState.savedCount == 1) "photo" else "photos"} to Pictures/ShrinkLab"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        IconButton(onClick = onDismiss) {
          Icon(Icons.Outlined.Close, contentDescription = "Close")
        }
      }

      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 220.dp),
      ) {
        LazyColumn(
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(uiState.items, key = { "done_${it.image.id}" }) { item ->
            val outBytes = item.result?.compressedBytes ?: item.estimatedBytes
            val origLabel = Formatters.formatBytes(item.image.originalSizeBytes)
            val outLabel = Formatters.formatBytes(outBytes)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = item.image.displayName,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = if (item.alreadyUnderLimit) "$outLabel (kept)" else "$origLabel → $outLabel",
                style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Saved to Pictures/ShrinkLab (${uiState.savedCount}/${uiState.completedCount})",
            style = MaterialTheme.typography.labelMedium,
          )
          Text(
            text = "${Formatters.formatSizeMB(uiState.totalOriginalBytes)} → ${Formatters.formatBytes(uiState.totalActualBytes)}",
            style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = onDismiss,
          shape = CircleShape,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("batch_completion_done_button"),
        ) {
          Text("Close")
        }
        if (uiState.savedCount < uiState.completedCount) {
          OutlinedButton(
            onClick = onRetrySave,
            shape = CircleShape,
            modifier = Modifier
              .height(48.dp)
              .testTag("batch_save_all_button"),
          ) {
            Text("Retry Save")
          }
        }
        Button(
          onClick = onShareAll,
          shape = CircleShape,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("batch_share_all_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Share All")
        }
      }
    }
  }
}
