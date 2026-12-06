package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppSettings
import com.example.ui.navigation.ShrinkLabApp
import com.example.ui.theme.ShrinkLabTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val appContainer = (application as ShrinkLabApplication).appContainer

    setContent {
      val settings by appContainer.preferencesRepository.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())

      ShrinkLabTheme(
        themeMode = settings.themeMode,
        paletteSeed = settings.paletteSeed,
        dynamicColor = settings.useDynamicColor,
      ) {
        ShrinkLabApp(appContainer = appContainer)
      }
    }
  }
}
