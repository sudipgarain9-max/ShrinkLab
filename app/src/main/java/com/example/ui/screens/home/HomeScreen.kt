package com.example.ui.screens.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.domain.model.CompressionMode
import com.example.domain.model.ImageSourceItem
import com.example.ui.components.ImageThumbnail
import com.example.ui.theme.ShrinkLabMonoStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
  var showQuickMenu by remember { mutableStateOf(false) }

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
    topBar = {
      TopAppBar(
        title = {},
        navigationIcon = {
          Box {
            IconButton(
              onClick = { showQuickMenu = true },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_menu_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Menu,
                contentDescription = "Navigation Menu",
              )
            }
            DropdownMenu(
              expanded = showQuickMenu,
              onDismissRequest = { showQuickMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text("Batch Compress") },
                leadingIcon = { Icon(ShrinkLabIcons.Collections, contentDescription = null) },
                onClick = {
                  showQuickMenu = false
                  onOpenBatchCompress()
                },
              )
              DropdownMenuItem(
                text = { Text("Single Photo Editor") },
                leadingIcon = { Icon(ShrinkLabIcons.Tune, contentDescription = null) },
                onClick = {
                  showQuickMenu = false
                  val firstPhoto = uiState.galleryItems.firstOrNull()
                  if (firstPhoto != null) {
                    onOpenSingleEditor(firstPhoto.id)
                  } else {
                    singlePhotoLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                  }
                },
              )
              DropdownMenuItem(
                text = { Text("Settings") },
                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                onClick = {
                  showQuickMenu = false
                  onNavigateToSettings()
                },
              )
            }
          }
        },
        actions = {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier.padding(end = 8.dp),
          ) {
            IconButton(
              onClick = onNavigateToSettings,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          HeroBannerCard()
        }

        if (uiState.isImportingMedia) {
          item {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }
        }

        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Primary Action Card: Select Multiple Images
            Surface(
              onClick = {
                multiPhotoLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              color = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("select_multiple_images_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = ShrinkLabIcons.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                  Column {
                    Text(
                      text = "Select Images",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                      text = if (allSelected) {
                        "All ${uiState.galleryItems.size} photos queued"
                      } else {
                        "Pick multiple photos from gallery"
                      },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    )
                  }
                }
                Surface(
                  color = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                  shape = RoundedCornerShape(999.dp),
                ) {
                  Text(
                    text = "+ Gallery",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  )
                }
              }
            }

            // Secondary Action Card: Single Photo Editor
            Surface(
              onClick = {
                singlePhotoLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              color = MaterialTheme.colorScheme.surfaceContainer,
              contentColor = MaterialTheme.colorScheme.onSurface,
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("select_single_image_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = ShrinkLabIcons.PhotoFilter,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                  Column {
                    Text(
                      text = "Single Photo Editor",
                      style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                      text = "Before/after preview, resize & EXIF",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Text(
                  text = "Open →",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        if (uiState.galleryItems.isNotEmpty()) {
          // Recent Picked Photos Strip
          item {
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
                    text = "Recent",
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
                  Text(if (allSelected) "Clear" else "Select All")
                }
              }

              LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(uiState.galleryItems, key = { it.id }) { photo ->
                  GallerySelectableTile(
                    item = photo,
                    onToggle = { onTogglePhotoSelection(photo.id) },
                    onOpenSingle = { onOpenSingleEditor(photo.id) },
                    modifier = Modifier.width(74.dp),
                  )
                }
              }

              Text(
                text = "Tap to select for batch • Long-press any photo for single editor",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          // Batch Selection Summary Card
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Batch Selection",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                  text = "Form Upload Ready",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                  SummaryStatColumn(
                    label = "Selected",
                    value = "${uiState.selectedCount} ${if (uiState.selectedCount == 1) "photo" else "photos"}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  SummaryStatColumn(
                    label = "Original Size",
                    value = Formatters.formatSizeMB(uiState.totalOriginalBytes),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  SummaryStatColumn(
                    label = "Per-Photo Limit",
                    value = limitDisplay,
                    valueColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          // Full-Width M3 Primary Pill Button
          item {
            Button(
              onClick = onOpenBatchCompress,
              enabled = uiState.selectedCount > 0,
              shape = CircleShape,
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("home_compress_button"),
            ) {
              Icon(
                imageVector = ShrinkLabIcons.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Compress ${uiState.selectedCount} ${if (uiState.selectedCount == 1) "Image" else "Images"}",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        item {
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }
  }
}

@Composable
private fun HeroBannerCard() {
  Card(
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Image\nCompressor",
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = "Smart native MozJPEG, OxiPNG & libwebp engine with exact KB/MB limits",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))
      CleanHeroPhotoIllustration()
    }
  }
}

@Composable
private fun CleanHeroPhotoIllustration() {
  val backColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
  val frontColor = MaterialTheme.colorScheme.primary
  val accentColor = MaterialTheme.colorScheme.onPrimary

  Box(
    modifier = Modifier.size(width = 84.dp, height = 72.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = backColor,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .size(width = 54.dp, height = 44.dp)
        .offset(x = 10.dp, y = (-8).dp)
        .rotate(10f),
    ) {}

    Surface(
      color = frontColor,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
      modifier = Modifier
        .size(width = 58.dp, height = 46.dp)
        .offset(x = (-6).dp, y = 6.dp)
        .rotate(-6f),
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
          color = accentColor.copy(alpha = 0.9f),
          radius = size.minDimension * 0.11f,
          center = Offset(size.width * 0.32f, size.height * 0.34f),
        )
        val backPeak = Path().apply {
          moveTo(size.width * 0.44f, size.height * 0.82f)
          lineTo(size.width * 0.66f, size.height * 0.44f)
          lineTo(size.width * 0.88f, size.height * 0.82f)
          close()
        }
        drawPath(backPeak, color = accentColor.copy(alpha = 0.5f))

        val frontPeak = Path().apply {
          moveTo(size.width * 0.14f, size.height * 0.82f)
          lineTo(size.width * 0.42f, size.height * 0.38f)
          lineTo(size.width * 0.68f, size.height * 0.82f)
          close()
        }
        drawPath(frontPeak, color = accentColor.copy(alpha = 0.92f))
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GallerySelectableTile(
  item: ImageSourceItem,
  onToggle: () -> Unit,
  onOpenSingle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .combinedClickable(
        onClick = onToggle,
        onLongClick = onOpenSingle,
      )
      .testTag("gallery_tile_${item.id}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(4f / 4.6f)
        .clip(RoundedCornerShape(12.dp))
        .then(
          if (item.isSelectedInGallery) {
            Modifier.background(MaterialTheme.colorScheme.primary)
          } else {
            Modifier
          },
        ),
    ) {
      ImageThumbnail(
        contentUri = item.contentUri,
        demoDrawableRes = item.demoDrawableRes,
        demoRawRes = item.demoRawRes,
        cachedFilePath = item.cachedFilePath,
        contentDescription = item.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .padding(if (item.isSelectedInGallery) 2.dp else 0.dp)
          .clip(RoundedCornerShape(10.dp)),
      )

      Surface(
        color = if (item.isSelectedInGallery) {
          MaterialTheme.colorScheme.primary
        } else {
          Color.Black.copy(alpha = 0.42f)
        },
        contentColor = if (item.isSelectedInGallery) {
          MaterialTheme.colorScheme.onPrimary
        } else {
          Color.White
        },
        shape = CircleShape,
        border = if (!item.isSelectedInGallery) {
          BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f))
        } else {
          null
        },
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(5.dp)
          .size(18.dp),
      ) {
        if (item.isSelectedInGallery) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.Check,
              contentDescription = "Selected",
              modifier = Modifier.size(11.dp),
            )
          }
        }
      }
    }

    Text(
      text = Formatters.formatSizeMB(item.originalSizeBytes),
      style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.labelSmall.fontSize),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
    )
    Text(
      text = item.displayName,
      style = MaterialTheme.typography.labelSmall.copy(
        fontFamily = MaterialTheme.typography.bodySmall.fontFamily,
      ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SummaryStatColumn(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Text(
      text = value,
      style = ShrinkLabMonoStyle.copy(fontWeight = FontWeight.Bold),
      color = valueColor,
      textAlign = TextAlign.Center,
      maxLines = 1,
    )
  }
}
