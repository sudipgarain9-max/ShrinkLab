package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.di.AppContainer
import com.example.di.ShrinkLabViewModelFactory
import com.example.ui.screens.batch.BatchCompressionScreen
import com.example.ui.screens.batch.BatchViewModel
import com.example.ui.screens.editor.CompressionEditorScreen
import com.example.ui.screens.editor.EditorViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.metadata.MetadataEditorScreen
import com.example.ui.screens.metadata.MetadataViewModel
import com.example.ui.screens.settings.SettingsAboutScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.util.ShareHelper

@Composable
fun ShrinkLabApp(
  appContainer: AppContainer,
  modifier: Modifier = Modifier,
) {
  val navController = rememberNavController()
  val context = LocalContext.current

  NavHost(
    navController = navController,
    startDestination = ShrinkLabRoute.Home,
    enterTransition = {
      slideIntoContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(220),
      ) + fadeIn(animationSpec = tween(220))
    },
    exitTransition = {
      fadeOut(animationSpec = tween(160))
    },
    popEnterTransition = {
      fadeIn(animationSpec = tween(200))
    },
    popExitTransition = {
      slideOutOfContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.End,
        animationSpec = tween(220),
      ) + fadeOut(animationSpec = tween(180))
    },
    modifier = modifier.fillMaxSize(),
  ) {
    composable<ShrinkLabRoute.Home> {
      val viewModel: HomeViewModel = viewModel(
        factory = ShrinkLabViewModelFactory(appContainer),
      )
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      HomeScreen(
        uiState = uiState,
        onTogglePhotoSelection = viewModel::togglePhotoSelection,
        onSelectAllOrClear = viewModel::selectAllOrClear,
        onSinglePhotoPicked = { uri ->
          viewModel.onSinglePhotoPicked(uri) { imageId ->
            navController.navigate(ShrinkLabRoute.CompressionEditor(imageId))
          }
        },
        onMultiplePhotosPicked = viewModel::onMultiplePhotosPicked,
        onOpenSingleEditor = { imageId ->
          navController.navigate(ShrinkLabRoute.CompressionEditor(imageId))
        },
        onOpenBatchCompress = {
          navController.navigate(ShrinkLabRoute.BatchCompression)
        },
        onNavigateToSettings = {
          navController.navigate(ShrinkLabRoute.SettingsAbout)
        },
      )
    }

    composable<ShrinkLabRoute.CompressionEditor> { entry ->
      val route = entry.toRoute<ShrinkLabRoute.CompressionEditor>()
      val viewModel: EditorViewModel = viewModel(
        key = "editor_${route.imageId}",
        factory = ShrinkLabViewModelFactory(appContainer, imageId = route.imageId),
      )
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      CompressionEditorScreen(
        uiState = uiState,
        onNavigateBack = { navController.popBackStack() },
        onOpenMetadataEditor = { imageId ->
          navController.navigate(ShrinkLabRoute.MetadataEditor(imageId))
        },
        onModeSelected = viewModel::setCompressionMode,
        onTargetChanged = viewModel::setTargetSize,
        onUnitChanged = viewModel::setTargetUnit,
        onQualityChange = viewModel::updateQuality,
        onFormatSelected = viewModel::updateFormat,
        onWidthChange = viewModel::updateWidthInput,
        onHeightChange = viewModel::updateHeightInput,
        onToggleAspectLock = viewModel::toggleAspectRatioLock,
        onApplyScalePreset = viewModel::applyScalePreset,
        onExifModeSelected = viewModel::updateExifMode,
        onToggleAdvancedCodec = viewModel::toggleAdvancedCodecSettings,
        onUpdateAdvancedCodec = viewModel::updateAdvancedSettings,
        onSplitFractionChange = viewModel::updateSplitFraction,
        onToggleCompareMode = viewModel::setComparisonMode,
        onCompressNow = viewModel::compressNow,
        onCancelCompression = viewModel::cancelCompression,
        onSaveToGallery = viewModel::saveOutputToGallery,
        onShareOutput = {
          val target = viewModel.resolveShareTarget()
          if (target != null) {
            ShareHelper.shareSingleImage(context, target.first, target.second)
          }
        },
        onResetConfig = viewModel::resetConfigToOriginal,
        onRefreshMetadata = viewModel::refreshMetadataFromRepository,
        onMessageShown = viewModel::clearMessage,
      )
    }

    composable<ShrinkLabRoute.BatchCompression> {
      val viewModel: BatchViewModel = viewModel(
        factory = ShrinkLabViewModelFactory(appContainer),
      )
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      BatchCompressionScreen(
        uiState = uiState,
        onNavigateBack = { navController.popBackStack() },
        onAppendPickedUris = viewModel::appendPickedUris,
        onRemoveItem = viewModel::removeItem,
        onOpenItemInEditor = { imageId ->
          navController.navigate(ShrinkLabRoute.CompressionEditor(imageId))
        },
        onModeSelected = viewModel::setCompressionMode,
        onTargetChanged = viewModel::setTargetSize,
        onUnitChanged = viewModel::setTargetUnit,
        onQualityChange = viewModel::updateQuality,
        onFormatSelected = viewModel::updateFormat,
        onToggleAutoScale = viewModel::toggleAutoScale,
        onOpenMetadataSheet = viewModel::openMetadataSheet,
        onCloseMetadataSheet = viewModel::closeMetadataSheet,
        onSelectMetadataPreset = viewModel::selectMetadataPreset,
        onToggleMetadataFlag = viewModel::toggleMetadataFlag,
        onResetMetadata = viewModel::resetMetadataPreset,
        onRunBatch = viewModel::runBatchCompression,
        onCancelBatch = viewModel::cancelBatchCompression,
        onSaveBatchToGallery = viewModel::saveCompletedBatchToGallery,
        onShareBatch = {
          val uris = viewModel.resolveShareUris()
          if (uris.isNotEmpty()) {
            ShareHelper.shareMultipleImages(context, uris)
          }
        },
        onDismissCompletionSheet = viewModel::dismissCompletionSheet,
        onMessageShown = viewModel::clearStatusMessage,
      )
    }

    composable<ShrinkLabRoute.MetadataEditor> { entry ->
      val route = entry.toRoute<ShrinkLabRoute.MetadataEditor>()
      val viewModel: MetadataViewModel = viewModel(
        key = "metadata_${route.imageId}",
        factory = ShrinkLabViewModelFactory(appContainer, imageId = route.imageId),
      )
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      MetadataEditorScreen(
        uiState = uiState,
        onNavigateBack = { navController.popBackStack() },
        onSelectMode = viewModel::selectMode,
        onTitleChange = viewModel::updateTitle,
        onAuthorChange = viewModel::updateAuthor,
        onCopyrightChange = viewModel::updateCopyright,
        onDateTakenChange = viewModel::updateDateTaken,
        onToggleGps = viewModel::toggleGps,
        onToggleStripCameraSpecs = viewModel::toggleStripCameraSpecs,
        onSaveAndClose = {
          viewModel.saveMetadata {
            navController.popBackStack()
          }
        },
        onBannerShown = viewModel::clearBanner,
      )
    }

    composable<ShrinkLabRoute.SettingsAbout> {
      val viewModel: SettingsViewModel = viewModel(
        factory = ShrinkLabViewModelFactory(appContainer),
      )
      val settings by viewModel.settingsState.collectAsStateWithLifecycle()

      SettingsAboutScreen(
        settings = settings,
        nativeVersionSummary = viewModel.nativeVersionSummary,
        onNavigateBack = { navController.popBackStack() },
        onCycleThemeMode = viewModel::cycleThemeMode,
        onSelectPaletteSeed = viewModel::updatePaletteSeed,
        onDynamicColorChange = viewModel::updateDynamicColor,
        onCycleDefaultTarget = viewModel::cycleDefaultTarget,
        onCycleDefaultFormat = viewModel::cycleDefaultFormat,
        onToggleAutoScale = viewModel::toggleAutoScaleForTarget,
        onToggleStripMetadata = viewModel::toggleStripMetadataInTargetMode,
        onToggleKeepOriginals = viewModel::toggleKeepOriginalImages,
        onTogglePreserveDate = viewModel::togglePreserveImageDate,
        onResetDefaults = viewModel::resetAllSettings,
      )
    }
  }
}
