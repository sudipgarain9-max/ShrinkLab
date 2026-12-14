package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters
import com.example.domain.model.ImageSourceItem
import com.example.ui.components.ImageThumbnail
import com.example.ui.theme.ShrinkLabIcons
import com.example.ui.theme.ShrinkLabMonoStyle

/**
 * Compact geometric ShrinkLab brand emblem rendered using Material 3 theme tokens
 * so it stays crisp across densities, light/dark modes, and Dynamic Color.
 */
@Composable
fun ShrinkLabBrandLogo(
  modifier: Modifier = Modifier,
) {
  val containerColor = MaterialTheme.colorScheme.primary
  val markColor = MaterialTheme.colorScheme.onPrimary
  val logoDescription = stringResource(R.string.cd_shrinklab_logo)

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier
      .size(32.dp)
      .semantics { contentDescription = logoDescription },
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
      val stroke = Stroke(
        width = size.minDimension * 0.12f,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
      )
      // Outer subtle frame corners suggesting inward image compression
      val cornerLen = size.minDimension * 0.28f
      // Top-left corner
      drawLine(markColor.copy(alpha = 0.72f), Offset(0f, cornerLen), Offset(0f, 0f), stroke.width, StrokeCap.Round)
      drawLine(markColor.copy(alpha = 0.72f), Offset(0f, 0f), Offset(cornerLen, 0f), stroke.width, StrokeCap.Round)
      // Bottom-right corner
      drawLine(
        markColor.copy(alpha = 0.72f),
        Offset(size.width, size.height - cornerLen),
        Offset(size.width, size.height),
        stroke.width,
        StrokeCap.Round,
      )
      drawLine(
        markColor.copy(alpha = 0.72f),
        Offset(size.width - cornerLen, size.height),
        Offset(size.width, size.height),
        stroke.width,
        StrokeCap.Round,
      )

      // Inner compressed photo card
      val inset = size.minDimension * 0.2f
      drawRoundRect(
        color = markColor,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2f, size.height - inset * 2f),
        cornerRadius = CornerRadius(size.minDimension * 0.16f),
      )

      // Minimal lens dot inside the compressed photo frame
      drawCircle(
        color = containerColor,
        radius = size.minDimension * 0.11f,
        center = Offset(size.width * 0.5f, size.height * 0.5f),
      )
    }
  }
}

/**
 * Compact, refined Material 3 hero card pairing clean editorial typography
 * with a lightweight geometric image-compression graphic.
 */
@Composable
fun HomeHeroSection(
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    shape = RoundedCornerShape(24.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 22.dp, vertical = 22.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = stringResource(R.string.home_hero_title),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = stringResource(R.string.home_hero_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
        )
      }

      Spacer(modifier = Modifier.width(16.dp))
      GeometricCompressionMark()
    }
  }
}

/**
 * Minimal geometric illustration representing lossless/high-fidelity image compression:
 * a soft outer source frame converging into a crisp inner compressed photo frame.
 */
@Composable
private fun GeometricCompressionMark(
  modifier: Modifier = Modifier,
) {
  val frameColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
  val bracketColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
  val cardColor = MaterialTheme.colorScheme.primary
  val detailColor = MaterialTheme.colorScheme.onPrimary
  val illustrationDesc = stringResource(R.string.cd_hero_illustration)

  Canvas(
    modifier = modifier
      .size(width = 78.dp, height = 70.dp)
      .semantics { contentDescription = illustrationDesc },
  ) {
    val w = size.width
    val h = size.height

    // Soft outer source photo silhouette
    drawRoundRect(
      color = frameColor,
      topLeft = Offset(w * 0.14f, h * 0.04f),
      size = Size(w * 0.78f, h * 0.74f),
      cornerRadius = CornerRadius(14.dp.toPx()),
    )

    // Subtle inward compression corner brackets
    val bracketStroke = 2.dp.toPx()
    val tick = 7.dp.toPx()
    // Top-right inward chevron cue
    drawLine(
      color = bracketColor,
      start = Offset(w * 0.94f, h * 0.08f),
      end = Offset(w * 0.84f, h * 0.18f),
      strokeWidth = bracketStroke,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = bracketColor,
      start = Offset(w * 0.84f, h * 0.18f),
      end = Offset(w * 0.84f + tick * 0.85f, h * 0.18f),
      strokeWidth = bracketStroke,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = bracketColor,
      start = Offset(w * 0.84f, h * 0.18f),
      end = Offset(w * 0.84f, h * 0.18f - tick * 0.85f),
      strokeWidth = bracketStroke,
      cap = StrokeCap.Round,
    )

    // Crisp foreground compressed image tile
    val cardLeft = w * 0.04f
    val cardTop = h * 0.24f
    val cardW = w * 0.74f
    val cardH = h * 0.72f
    drawRoundRect(
      color = cardColor,
      topLeft = Offset(cardLeft, cardTop),
      size = Size(cardW, cardH),
      cornerRadius = CornerRadius(13.dp.toPx()),
    )

    // Minimal geometric photo sun + dual peaks
    drawCircle(
      color = detailColor.copy(alpha = 0.92f),
      radius = cardH * 0.12f,
      center = Offset(cardLeft + cardW * 0.30f, cardTop + cardH * 0.33f),
    )

    val secondaryPeak = Path().apply {
      moveTo(cardLeft + cardW * 0.44f, cardTop + cardH * 0.82f)
      lineTo(cardLeft + cardW * 0.68f, cardTop + cardH * 0.44f)
      lineTo(cardLeft + cardW * 0.89f, cardTop + cardH * 0.82f)
      close()
    }
    drawPath(secondaryPeak, color = detailColor.copy(alpha = 0.46f))

    val primaryPeak = Path().apply {
      moveTo(cardLeft + cardW * 0.13f, cardTop + cardH * 0.82f)
      lineTo(cardLeft + cardW * 0.41f, cardTop + cardH * 0.39f)
      lineTo(cardLeft + cardW * 0.67f, cardTop + cardH * 0.82f)
      close()
    }
    drawPath(primaryPeak, color = detailColor.copy(alpha = 0.94f))
  }
}

/**
 * Primary hero action button: unmistakable filled primary Material 3 surface
 * making gallery photo selection the single dominant call-to-action on Home.
 */
@Composable
fun SelectImagesPrimaryAction(
  queuedCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val subtitle = when (queuedCount) {
    0 -> stringResource(R.string.home_select_images_subtitle)
    1 -> stringResource(R.string.home_select_images_queued_single)
    else -> stringResource(R.string.home_select_images_queued_plural, queuedCount)
  }

  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
    shape = RoundedCornerShape(22.dp),
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .testTag("select_multiple_images_button"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = ShrinkLabIcons.AddPhotoAlternate,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.home_select_images_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onPrimary,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Surface(
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = CircleShape,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/**
 * Secondary entry point for the Single Photo Editor, intentionally quieter in contrast
 * and scale so it remains visually subordinate to the primary Select Images action.
 */
@Composable
fun SinglePhotoEditorSecondaryAction(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .testTag("select_single_image_button"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = ShrinkLabIcons.PhotoFilter,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.home_single_editor_title),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.home_single_editor_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.home_single_editor_open),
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
}

/**
 * Ultra-minimal offline & native codec indicator anchored near the bottom
 * when no images are queued yet—avoids card clutter while reinforcing privacy.
 */
@Composable
fun OfflineEngineTrustStrip(
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = ShrinkLabIcons.PrivacyTip,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
      modifier = Modifier.size(14.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = stringResource(R.string.home_offline_trust_strip),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GallerySelectableTile(
  item: ImageSourceItem,
  onToggle: () -> Unit,
  onOpenSingle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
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
        .aspectRatio(4f / 4.5f)
        .clip(RoundedCornerShape(14.dp))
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
          .clip(RoundedCornerShape(12.dp)),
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
              contentDescription = stringResource(R.string.cd_selected),
              modifier = Modifier.size(11.dp),
            )
          }
        }
      }
    }

    Text(
      text = Formatters.formatSizeMB(item.originalSizeBytes),
      style = ShrinkLabMonoStyle.copy(
        fontWeight = FontWeight.Bold,
        fontSize = MaterialTheme.typography.labelSmall.fontSize,
      ),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
    )
    Text(
      text = item.displayName,
      style = MaterialTheme.typography.bodySmall.copy(
        fontSize = MaterialTheme.typography.labelSmall.fontSize,
      ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SummaryStatColumn(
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
