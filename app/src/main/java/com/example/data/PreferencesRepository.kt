package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "universal_viewer_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPreset: AccentPreset = AccentPreset.GOLDEN_EMERALD,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.LIQUID_GLASS,
    val hardwareDecode: Boolean = true,
    val previewCacheMb: Float = 42.8f,
    val mountedSafTreeUris: Set<String> = emptySet(),
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val SURFACE_MATERIAL = stringPreferencesKey("surface_material")
        val HARDWARE_DECODE = booleanPreferencesKey("hardware_decode")
        val PREVIEW_CACHE_MB = floatPreferencesKey("preview_cache_mb")
        val MOUNTED_SAF_TREES = stringSetPreferencesKey("mounted_saf_trees")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.LIGHT,
            accentPreset = prefs[Keys.ACCENT_PRESET]?.let { name ->
                AccentPreset.entries.firstOrNull { it.name == name }
            } ?: AccentPreset.GOLDEN_EMERALD,
            surfaceMaterial = prefs[Keys.SURFACE_MATERIAL]?.let { name ->
                SurfaceMaterial.entries.firstOrNull { it.name == name }
            } ?: SurfaceMaterial.LIQUID_GLASS,
            hardwareDecode = prefs[Keys.HARDWARE_DECODE] ?: true,
            previewCacheMb = prefs[Keys.PREVIEW_CACHE_MB] ?: 42.8f,
            mountedSafTreeUris = prefs[Keys.MOUNTED_SAF_TREES] ?: emptySet(),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit {
            it[Keys.ACCENT_PRESET] = preset.name
            it[Keys.THEME_MODE] = if (preset.prefersDark) ThemeMode.DARK.name else ThemeMode.LIGHT.name
        }
    }

    suspend fun setSurfaceMaterial(material: SurfaceMaterial) {
        context.dataStore.edit { it[Keys.SURFACE_MATERIAL] = material.name }
    }

    suspend fun setHardwareDecode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HARDWARE_DECODE] = enabled }
    }

    suspend fun clearPreviewCache() {
        context.dataStore.edit { it[Keys.PREVIEW_CACHE_MB] = 0.0f }
    }

    suspend fun addSafTreeUri(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.MOUNTED_SAF_TREES] ?: emptySet()
            prefs[Keys.MOUNTED_SAF_TREES] = current + uriString
        }
    }
}
