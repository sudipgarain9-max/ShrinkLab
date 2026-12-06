package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.PaletteSeed
import com.example.domain.model.ThemeMode

val ShrinkLabShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ShrinkLabTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  paletteSeed: PaletteSeed = PaletteSeed.INDIGO,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val useDarkTheme = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }

  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    useDarkTheme -> buildDarkColorScheme(paletteSeed)
    else -> buildLightColorScheme(paletteSeed)
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = ShrinkLabShapes,
    content = content,
  )
}
