package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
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
import com.example.ui.theme.ShrinkLabIcons
import com.example.ui.util.ShareHelper

private enum class TopLevelTab(
  val route: ShrinkLabRoute,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(
    route = ShrinkLabRoute.Home,
    labelRes = R.string.nav_home,
    selectedIcon = Icons.Filled.Home,
    unselectedIcon = Icons.Outlined.Home,
    testTag = "nav_tab_home",
  ),
  BATCH(
    route = ShrinkLabRoute.BatchCompression,
    labelRes = R.string.nav_batch,
    selectedIcon = ShrinkLabIcons.Collections,
    unselectedIcon = ShrinkLabIcons.Collections,
    testTag = "nav_tab_batch",
  ),
  SETTINGS(
    route = ShrinkLabRoute.SettingsAbout,
    labelRes = R.string.nav_settings,
    selectedIcon = Icons.Filled.Settings,
    unselectedIcon = Icons.Outlined.Settings,
    testTag = "nav_tab_settings",
  ),
}

@Composable
fun ShrinkLabApp(
  appContainer: AppContainer,
  modifier: Modifier = Modifier,
) {
  val navController = rememberNavController()
  val context = LocalContext.current
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination
  val galleryItems by appContainer.imageRepository.galleryItems.collectAsStateWithLifecycle()
  val selectedBatchCount = galleryItems.count { it.isSelectedInGallery }

  val currentTab = when {
    currentDestination?.hasRoute<ShrinkLabRoute.Home>() == true -> TopLevelTab.HOME
    currentDestination?.hasRoute<ShrinkLabRoute.BatchCompression>() == true -> TopLevelTab.BATCH
    currentDestination?.hasRoute<ShrinkLabRoute.SettingsAbout>() == true -> TopLevelTab.SETTINGS
    else -> null
  }
  val showTopLevelNav = currentTab != null

  fun navigateToTopLevel(target: ShrinkLabRoute) {
    navController.navigate(target) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    val navContent: @Composable (Modifier) -> Unit = { contentModifier ->
      NavHost(
        navController = navController,
        startDestination = ShrinkLabRoute.Home,
        enterTransition = {
          if (targetState.destination.isTopLevelDestination() && initialState.destination.isTopLevelDestination()) {
            fadeIn(animationSpec = tween(180))
          } else {
            slideIntoContainer(
              towards = AnimatedContentTransitionScope.SlideDirection.Start,
              animationSpec = tween(220),
            ) + fadeIn(animationSpec = tween(220))
          }
        },
        exitTransition = {
          fadeOut(animationSpec = tween(150))
        },
        popEnterTransition = {
          fadeIn(animationSpec = tween(180))
        },
        popExitTransition = {
          if (targetState.destination.isTopLevelDestination() && initialState.destination.isTopLevelDestination()) {
            fadeOut(animationSpec = tween(150))
          } else {
            slideOutOfContainer(
              towards = AnimatedContentTransitionScope.SlideDirection.End,
              animationSpec = tween(220),
            ) + fadeOut(animationSpec = tween(180))
          }
        },
        modifier = contentModifier.fillMaxSize(),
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
              navigateToTopLevel(ShrinkLabRoute.BatchCompression)
            },
            onNavigateToSettings = {
              navigateToTopLevel(ShrinkLabRoute.SettingsAbout)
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
            onNavigateBack = { navigateToTopLevel(ShrinkLabRoute.Home) },
            showBackButton = false,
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
            onNavigateBack = { navigateToTopLevel(ShrinkLabRoute.Home) },
            showBackButton = false,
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

    if (showTopLevelNav && useNavigationRail) {
      Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          windowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Start + WindowInsetsSides.Vertical,
          ),
          modifier = Modifier.fillMaxHeight(),
        ) {
          TopLevelTab.entries.forEach { tab ->
            val selected = currentTab == tab
            val label = stringResource(tab.labelRes)
            NavigationRailItem(
              selected = selected,
              onClick = { navigateToTopLevel(tab.route) },
              icon = {
                NavTabIcon(
                  tab = tab,
                  selected = selected,
                  badgeCount = if (tab == TopLevelTab.BATCH) selectedBatchCount else 0,
                  label = label,
                )
              },
              label = { Text(label) },
              modifier = Modifier.testTag(tab.testTag),
            )
          }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
          navContent(Modifier)
        }
      }
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          if (showTopLevelNav) {
            Column {
              HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
              )
              NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp,
              ) {
                TopLevelTab.entries.forEach { tab ->
                  val selected = currentTab == tab
                  val label = stringResource(tab.labelRes)
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateToTopLevel(tab.route) },
                    icon = {
                      NavTabIcon(
                        tab = tab,
                        selected = selected,
                        badgeCount = if (tab == TopLevelTab.BATCH) selectedBatchCount else 0,
                        label = label,
                      )
                    },
                    label = { Text(label) },
                    modifier = Modifier.testTag(tab.testTag),
                  )
                }
              }
            }
          }
        },
      ) { outerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(bottom = outerPadding.calculateBottomPadding())
            .consumeWindowInsets(outerPadding),
        ) {
          navContent(Modifier)
        }
      }
    }
  }
}

@Composable
private fun NavTabIcon(
  tab: TopLevelTab,
  selected: Boolean,
  badgeCount: Int,
  label: String,
) {
  val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
  if (badgeCount > 0) {
    BadgedBox(
      badge = {
        Badge {
          Text(if (badgeCount > 99) "99+" else badgeCount.toString())
        }
      },
    ) {
      Icon(imageVector = icon, contentDescription = label)
    }
  } else {
    Icon(imageVector = icon, contentDescription = label)
  }
}

private fun androidx.navigation.NavDestination.isTopLevelDestination(): Boolean =
  hasRoute<ShrinkLabRoute.Home>() ||
    hasRoute<ShrinkLabRoute.BatchCompression>() ||
    hasRoute<ShrinkLabRoute.SettingsAbout>()
