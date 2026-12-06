package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.theme.ShrinkLabIcons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Formatters
import com.example.domain.model.ImageSourceItem
import com.example.domain.model.OutputFormat
import com.example.ui.theme.ShrinkLabMonoStyle
import java.io.File
import kotlin.math.roundToInt

@Composable
fun BeforeAfterPreview(
  image: ImageSourceItem,
  quality: Int,
  outputFormat: OutputFormat,
  estimatedOutputBytes: Long,
  actualOutputFilePath: String?,
  splitFraction: Float,
  onSplitFractionChange: (Float) -> Unit,
  isToggleAfterMode: Boolean,
  onToggleModeChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showOriginalInToggle by remember { mutableStateOf(false) }
  val actualOutputFile = remember(actualOutputFilePath) {
    actualOutputFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = !isToggleAfterMode,
          onClick = { onToggleModeChange(false) },
          leadingIcon = {
            Icon(
              imageVector = ShrinkLabIcons.Compare,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = { Text("Split View") },
          modifier = Modifier.testTag("compare_mode_split"),
        )
        FilterChip(
          selected = isToggleAfterMode,
          onClick = { onToggleModeChange(true) },
          leadingIcon = {
            Icon(
              imageVector = ShrinkLabIcons.Visibility,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = { Text("Tap Flip") },
          modifier = Modifier.testTag("compare_mode_flip"),
        )
      }

      Text(
        text = if (isToggleAfterMode) {
          if (showOriginalInToggle) "Showing: Original" else "Tap image to compare"
        } else if (actualOutputFile != null) {
          "Real output preview"
        } else {
          "Drag divider"
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(250.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        .testTag("before_after_canvas"),
    ) {
      val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)

      if (isToggleAfterMode) {
        val showingBefore = showOriginalInToggle
        if (!showingBefore && actualOutputFile != null) {
          AsyncImage(
            model = actualOutputFile,
            contentDescription = "Compressed output image",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(Unit) {
                detectTapGestures(onTap = { showOriginalInToggle = !showOriginalInToggle })
              },
          )
        } else {
          ImageThumbnail(
            contentUri = image.contentUri,
            demoDrawableRes = image.demoDrawableRes,
            demoRawRes = image.demoRawRes,
            cachedFilePath = image.cachedFilePath,
            contentDescription = if (showingBefore) "Original image preview" else "Target preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(Unit) {
                detectTapGestures(onTap = { showOriginalInToggle = !showOriginalInToggle })
              },
          )
        }

        PreviewPill(
          text = if (showingBefore) {
            "BEFORE • ${Formatters.formatBytes(image.originalSizeBytes)}"
          } else {
            val tag = if (actualOutputFile != null) "COMPRESSED" else "EST"
            "$tag (${outputFormat.label}) • ${Formatters.formatBytes(estimatedOutputBytes)}"
          },
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(12.dp),
        )
      } else {
        // Base layer: After (real compressed file once generated, else source preview)
        if (actualOutputFile != null) {
          AsyncImage(
            model = actualOutputFile,
            contentDescription = "Actual compressed output",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          ImageThumbnail(
            contentUri = image.contentUri,
            demoDrawableRes = image.demoDrawableRes,
            demoRawRes = image.demoRawRes,
            cachedFilePath = image.cachedFilePath,
            contentDescription = "Preview output",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }

        // Left clipped layer: Before (original crisp image)
        ImageThumbnail(
          contentUri = image.contentUri,
          demoDrawableRes = image.demoDrawableRes,
          demoRawRes = image.demoRawRes,
          cachedFilePath = image.cachedFilePath,
          contentDescription = "Original uncompressed source",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
              clipRect(right = size.width * splitFraction) {
                this@drawWithContent.drawContent()
              }
            },
        )

        // Interactive Drag Overlay
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(widthPx) {
              detectHorizontalDragGestures { change, dragAmount ->
                change.consume()
                onSplitFractionChange((splitFraction + dragAmount / widthPx).coerceIn(0.05f, 0.95f))
              }
            },
        ) {
          val dividerX = (widthPx * splitFraction).roundToInt()

          Box(
            modifier = Modifier
              .offset { IntOffset(dividerX - 1, 0) }
              .width(2.dp)
              .fillMaxHeight()
              .background(Color.White.copy(alpha = 0.92f)),
          )

          Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            shadowElevation = 6.dp,
            modifier = Modifier
              .offset { IntOffset(dividerX - 18.dp.roundToPx(), 0) }
              .align(Alignment.CenterStart)
              .size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = ShrinkLabIcons.DragIndicator,
                contentDescription = "Split preview handle",
                modifier = Modifier.size(18.dp),
              )
            }
          }

          androidx.compose.animation.AnimatedVisibility(
            visible = splitFraction > 0.22f,
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(10.dp),
          ) {
            PreviewPill(text = "ORIG • ${Formatters.formatBytes(image.originalSizeBytes)}")
          }

          androidx.compose.animation.AnimatedVisibility(
            visible = splitFraction < 0.78f,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(10.dp),
          ) {
            PreviewPill(text = "${outputFormat.label} • ${Formatters.formatBytes(estimatedOutputBytes)}")
          }
        }
      }
    }
  }
}

@Composable
private fun PreviewPill(
  text: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.Black.copy(alpha = 0.68f),
    contentColor = Color.White,
    shape = RoundedCornerShape(999.dp),
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = ShrinkLabMonoStyle,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}
