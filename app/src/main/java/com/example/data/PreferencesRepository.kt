package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.CompressionMode
import com.example.domain.model.ExifMode
import com.example.domain.model.OutputFormat
import com.example.domain.model.PaletteSeed
import com.example.domain.model.SizeUnit
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shrinkLabDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "shrinklab_settings")

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val PALETTE_SEED = stringPreferencesKey("palette_seed")
    val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
    val DEFAULT_COMPRESSION_MODE = stringPreferencesKey("default_compression_mode")
    val DEFAULT_TARGET_KB = intPreferencesKey("default_target_kb")
    val DEFAULT_TARGET_UNIT = stringPreferencesKey("default_target_unit")
    val DEFAULT_QUALITY = intPreferencesKey("default_quality")
    val DEFAULT_FORMAT = stringPreferencesKey("default_format")
    val DEFAULT_EXIF_MODE = stringPreferencesKey("default_exif_mode")
    val AUTO_SCALE_TARGET = booleanPreferencesKey("auto_scale_target")
    val STRIP_META_TARGET = booleanPreferencesKey("strip_meta_target")
    val KEEP_ORIGINALS = booleanPreferencesKey("keep_originals")
    val PRESERVE_DATE = booleanPreferencesKey("preserve_date")
  }

  val settingsFlow: Flow<AppSettings> =
    context.shrinkLabDataStore.data.map { prefs ->
      AppSettings(
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
          ?: ThemeMode.SYSTEM,
        paletteSeed = prefs[Keys.PALETTE_SEED]?.let { runCatching { PaletteSeed.valueOf(it) }.getOrNull() }
          ?: PaletteSeed.INDIGO,
        useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
        defaultCompressionMode = prefs[Keys.DEFAULT_COMPRESSION_MODE]?.let {
          runCatching { CompressionMode.valueOf(it) }.getOrNull()
        } ?: CompressionMode.SMART,
        defaultTargetKB = run {
          val unit = prefs[Keys.DEFAULT_TARGET_UNIT]?.let {
            runCatching { SizeUnit.valueOf(it) }.getOrNull()
          } ?: SizeUnit.KB
          val raw = prefs[Keys.DEFAULT_TARGET_KB] ?: 200
          val normalized = if (unit == SizeUnit.MB && raw == 1024) 1000 else raw
          normalized.coerceIn(10, 5000)
        },
        defaultTargetUnit = prefs[Keys.DEFAULT_TARGET_UNIT]?.let {
          runCatching { SizeUnit.valueOf(it) }.getOrNull()
        } ?: SizeUnit.KB,
        defaultQuality = (prefs[Keys.DEFAULT_QUALITY] ?: 80).coerceIn(10, 100),
        defaultFormat =
          prefs[Keys.DEFAULT_FORMAT]?.let { runCatching { OutputFormat.valueOf(it) }.getOrNull() }
            ?: OutputFormat.AUTO,
        defaultExifMode =
          prefs[Keys.DEFAULT_EXIF_MODE]?.let { runCatching { ExifMode.valueOf(it) }.getOrNull() }
            ?: ExifMode.STRIP_ALL,
        autoScaleForTarget = prefs[Keys.AUTO_SCALE_TARGET] ?: true,
        stripMetadataInTargetMode = prefs[Keys.STRIP_META_TARGET] ?: true,
        keepOriginalImages = prefs[Keys.KEEP_ORIGINALS] ?: false,
        preserveImageDate = prefs[Keys.PRESERVE_DATE] ?: true,
      )
    }

  suspend fun updateThemeMode(mode: ThemeMode) {
    context.shrinkLabDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun updatePaletteSeed(seed: PaletteSeed) {
    context.shrinkLabDataStore.edit {
      it[Keys.PALETTE_SEED] = seed.name
      it[Keys.USE_DYNAMIC_COLOR] = false
    }
  }

  suspend fun updateDynamicColor(enabled: Boolean) {
    context.shrinkLabDataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
  }

  suspend fun updateDefaultTarget(targetKB: Int, unit: SizeUnit) {
    context.shrinkLabDataStore.edit {
      it[Keys.DEFAULT_TARGET_KB] = targetKB.coerceIn(10, 5000)
      it[Keys.DEFAULT_TARGET_UNIT] = unit.name
      it[Keys.DEFAULT_COMPRESSION_MODE] = CompressionMode.TARGET_SIZE.name
    }
  }

  suspend fun updateDefaultQuality(quality: Int) {
    context.shrinkLabDataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.coerceIn(10, 100) }
  }

  suspend fun updateDefaultFormat(format: OutputFormat) {
    context.shrinkLabDataStore.edit { it[Keys.DEFAULT_FORMAT] = format.name }
  }

  suspend fun updateDefaultExifMode(mode: ExifMode) {
    context.shrinkLabDataStore.edit { it[Keys.DEFAULT_EXIF_MODE] = mode.name }
  }

  suspend fun updateAutoScaleForTarget(enabled: Boolean) {
    context.shrinkLabDataStore.edit { it[Keys.AUTO_SCALE_TARGET] = enabled }
  }

  suspend fun updateStripMetadataInTargetMode(enabled: Boolean) {
    context.shrinkLabDataStore.edit { it[Keys.STRIP_META_TARGET] = enabled }
  }

  suspend fun updateKeepOriginalImages(enabled: Boolean) {
    context.shrinkLabDataStore.edit { it[Keys.KEEP_ORIGINALS] = enabled }
  }

  suspend fun updatePreserveImageDate(enabled: Boolean) {
    context.shrinkLabDataStore.edit { it[Keys.PRESERVE_DATE] = enabled }
  }

  suspend fun resetToDefaults() {
    context.shrinkLabDataStore.edit { it.clear() }
  }
}
