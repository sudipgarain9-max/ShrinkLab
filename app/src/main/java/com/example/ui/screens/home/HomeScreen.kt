package com.example.ui.screens.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters
import com.example.domain.model.CompressionMode
import com.example.ui.theme.ShrinkLabIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  uiState: HomeUiState,
  onTogglePhotoSelection: (String) -> Unit,
  onSelectAllOrClear: () -> Unit,
  onSinglePhotoPicked: (Uri) -> Unit,
  onMultiplePhotosPicked: (List<Uri>) -> Unit,
  onOpenSingleEditor: (String) -> Unit,
  onOpenBatchCompress: () -> Unit,
  onNavigateToSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val singlePhotoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    uri?.let(onSinglePhotoPicked)
  }

  val multiPhotoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
  ) { uris ->
    if (uris.isNotEmpty()) {
      onMultiplePhotosPicked(uris)
    }
  }

  val allSelected = uiState.galleryItems.isNotEmpty() && uiState.selectedCount == uiState.galleryItems.size
  val limitDisplay = if (uiState.settings.defaultCompressionMode == CompressionMode.TARGET_SIZE) {
    "≤ ${Formatters.formatTargetLabel(uiState.settings.defaultTargetKB, uiState.settings.defaultTargetUnit)}"
  } else {
    uiState.settings.defaultCompressionMode.shortLabel
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("home_brand_header"),
          ) {
            ShrinkLabBrandLogo()
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onNavigateToSettings,
            modifier = Modifier
              .padding(end = 6.dp)
              .minimumInteractiveComponentSize()
              .testTag("home_settings_button"),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              shape = CircleShape,
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Outlined.Settings,
                  contentDescription = stringResource(R.string.cd_settings),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val scrollState = rememberScrollState()
      val hasQueuedPhotos = uiState.galleryItems.isNotEmpty()

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 680.dp)
          .heightIn(min = maxHeight)
          .verticalScroll(scrollState)
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        HomeHeroSection()

        AnimatedVisibility(visible = uiState.isImportingMedia) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SelectImagesPrimaryAction(
            queuedCount = uiState.galleryItems.size,
            onClick = {
              multiPhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
          )

          SinglePhotoEditorSecondaryAction(
            onClick = {
              singlePhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
          )
        }

        AnimatedVisibility(
          visible = hasQueuedPhotos,
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically(),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Recent Picked Photos Strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = stringResource(R.string.home_recent_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  )
                  Text(
                    text = "(${uiState.galleryItems.size})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                TextButton(
                  onClick = onSelectAllOrClear,
                  modifier = Modifier.testTag("select_all_clear_button"),
                ) {
                  Text(
                    text = stringResource(
                      if (allSelected) R.string.home_recent_clear else R.string.home_recent_select_all,
                    ),
                  )
                }
              }

              LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                items(uiState.galleryItems, key = { it.id }) { photo ->
                  GallerySelectableTile(
                    item = photo,
                    onToggle = { onTogglePhotoSelection(photo.id) },
                    onOpenSingle = { onOpenSingleEditor(photo.id) },
                    modifier = Modifier.width(76.dp),
                  )
                }
              }

              Text(
                text = stringResource(R.string.home_recent_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            // Batch Selection Summary Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.home_batch_selection_title),
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text = stringResource(R.string.home_batch_ready_badge),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                  SummaryStatColumn(
                    label = stringResource(R.string.home_stat_selected),
                    value = "${uiState.selectedCount} ${if (uiState.selectedCount == 1) "photo" else "photos"}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  SummaryStatColumn(
                    label = stringResource(R.string.home_stat_original_size),
                    value = Formatters.formatSizeMB(uiState.totalOriginalBytes),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  SummaryStatColumn(
                    label = stringResource(R.string.home_stat_limit),
                    value = limitDisplay,
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }

            Button(
              onClick = onOpenBatchCompress,
              enabled = uiState.selectedCount > 0,
              shape = CircleShape,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("home_compress_button"),
            ) {
              Icon(
                imageVector = ShrinkLabIcons.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (uiState.selectedCount == 1) {
                  stringResource(R.string.home_compress_single)
                } else {
                  stringResource(R.string.home_compress_plural, uiState.selectedCount)
                },
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        if (!hasQueuedPhotos) {
          Spacer(modifier = Modifier.weight(1f))
          OfflineEngineTrustStrip()
        } else {
          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
}
