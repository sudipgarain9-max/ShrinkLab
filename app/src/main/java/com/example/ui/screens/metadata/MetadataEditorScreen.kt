package com.example.ui.screens.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.LocationOn
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.domain.model.ExifMode
import com.example.ui.components.ImageThumbnail
import com.example.ui.theme.ShrinkLabMonoStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MetadataEditorScreen(
  uiState: MetadataUiState,
  onNavigateBack: () -> Unit,
  onSelectMode: (ExifMode) -> Unit,
  onTitleChange: (String) -> Unit,
  onAuthorChange: (String) -> Unit,
  onCopyrightChange: (String) -> Unit,
  onDateTakenChange: (String) -> Unit,
  onToggleGps: (Boolean) -> Unit,
  onToggleStripCameraSpecs: (Boolean) -> Unit,
  onSaveAndClose: () -> Unit,
  onBannerShown: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.savedBannerMessage) {
    uiState.savedBannerMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onBannerShown()
    }
  }

  val image = uiState.image

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Metadata & EXIF Editor",
              style = MaterialTheme.typography.titleLarge,
            )
            if (image != null) {
              Text(
                text = image.displayName,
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
              .testTag("metadata_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        actions = {
          TextButton(
            onClick = onSaveAndClose,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("metadata_top_save_button"),
          ) {
            Text("Apply")
          }
        },
      )
    },
    bottomBar = {
      Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Button(
            onClick = onSaveAndClose,
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 720.dp)
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .height(50.dp)
              .testTag("metadata_apply_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Check,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Metadata Policy")
          }
        }
      }
    },
  ) { innerPadding ->
    if (image == null) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Text("Loading metadata...")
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
          .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ImageThumbnail(
                contentUri = image.contentUri,
                demoDrawableRes = image.demoDrawableRes,
                demoRawRes = image.demoRawRes,
                cachedFilePath = image.cachedFilePath,
                contentDescription = image.displayName,
                modifier = Modifier
                  .size(64.dp)
                  .clip(RoundedCornerShape(14.dp)),
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = image.displayName,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${Formatters.formatDimensions(image.originalWidth, image.originalHeight)} • ${Formatters.formatBytes(image.originalSizeBytes)}",
                  style = ShrinkLabMonoStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "Metadata Footprint: ${if (uiState.estimatedExifBytes == 0L) "0 B (Clean)" else "~${Formatters.formatBytes(uiState.estimatedExifBytes)}"}",
                  style = ShrinkLabMonoStyle,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = ShrinkLabIcons.PrivacyTip,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "EXIF Preservation Mode",
                  style = MaterialTheme.typography.titleSmall,
                )
              }

              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ExifMode.entries.forEachIndexed { index, mode ->
                  SegmentedButton(
                    selected = mode == uiState.mode,
                    onClick = { onSelectMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                      index = index,
                      count = ExifMode.entries.size,
                    ),
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .testTag("metadata_mode_${mode.name.lowercase()}"),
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
                text = uiState.mode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Editable IPTC / XMP Tags",
                style = MaterialTheme.typography.titleSmall,
              )

              OutlinedTextField(
                value = uiState.title,
                onValueChange = onTitleChange,
                label = { Text("Image Title / Description") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("metadata_title_input"),
              )

              OutlinedTextField(
                value = uiState.author,
                onValueChange = onAuthorChange,
                label = { Text("Author / Photographer") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("metadata_author_input"),
              )

              OutlinedTextField(
                value = uiState.copyright,
                onValueChange = onCopyrightChange,
                label = { Text("Copyright Notice") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("metadata_copyright_input"),
              )

              OutlinedTextField(
                value = uiState.dateTaken,
                onValueChange = onDateTakenChange,
                label = { Text("Date Taken") },
                singleLine = true,
                textStyle = ShrinkLabMonoStyle,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("metadata_date_input"),
              )
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = if (uiState.hasGps) Icons.Outlined.LocationOn else ShrinkLabIcons.LocationOff,
                  contentDescription = null,
                  tint = if (uiState.hasGps) {
                    MaterialTheme.colorScheme.error
                  } else {
                    MaterialTheme.colorScheme.tertiary
                  },
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = if (uiState.hasGps) "GPS Coordinates Included" else "GPS Location Stripped",
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Text(
                    text = if (uiState.hasGps && uiState.gpsLabel.isNotBlank()) {
                      uiState.gpsLabel
                    } else {
                      "Coordinates will not be written to output"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Switch(
                checked = uiState.hasGps,
                onCheckedChange = onToggleGps,
                modifier = Modifier.testTag("metadata_gps_switch"),
              )
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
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
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = ShrinkLabIcons.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column {
                    Text(
                      text = "Strip Camera & Exposure Specs",
                      style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                      text = if (uiState.stripCameraSpecs) "Device tags removed" else "Camera model & lens kept",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Switch(
                  checked = uiState.stripCameraSpecs,
                  onCheckedChange = onToggleStripCameraSpecs,
                  modifier = Modifier.testTag("metadata_strip_camera_switch"),
                )
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                listOf(
                  uiState.cameraModel.ifBlank { "Unknown Camera" },
                  uiState.aperture.ifBlank { "f/--" },
                  uiState.iso.ifBlank { "ISO --" },
                  uiState.focalLength.ifBlank { "--mm" },
                ).forEach { tag ->
                  AssistChip(
                    onClick = { },
                    enabled = !uiState.stripCameraSpecs,
                    label = { Text(tag, style = ShrinkLabMonoStyle) },
                  )
                }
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
}
