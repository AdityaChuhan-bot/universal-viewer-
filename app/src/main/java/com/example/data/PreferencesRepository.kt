package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.io.IOException
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "universal_viewer_prefs")

data class PersistedRecentFile(
    val id: String,
    val uriString: String?,
    val localFilePath: String?,
    val name: String,
    val extension: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val openedAtMillis: Long,
    val isPinned: Boolean,
    val lastPage: Int,
    val totalPages: Int,
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.GOLDEN_EMERALD,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.LIQUID_GLASS,
    val hardwareDecode: Boolean = true,
    val checkForUpdatesEnabled: Boolean = true,
    val dismissedReleaseTag: String = "",
    val mountedSafTreeUris: Set<String> = emptySet(),
    val persistedRecentFiles: List<PersistedRecentFile> = emptyList(),
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val SURFACE_MATERIAL = stringPreferencesKey("surface_material")
        val HARDWARE_DECODE = booleanPreferencesKey("hardware_decode")
        val CHECK_FOR_UPDATES = booleanPreferencesKey("check_for_updates")
        val DISMISSED_RELEASE_TAG = stringPreferencesKey("dismissed_release_tag")
        val MOUNTED_SAF_TREES = stringSetPreferencesKey("mounted_saf_trees")
        val RECENT_FILES_JSON = stringPreferencesKey("recent_files_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.SYSTEM,
            accentPreset = prefs[Keys.ACCENT_PRESET]?.let { name ->
                AccentPreset.entries.firstOrNull { it.name == name }
            } ?: AccentPreset.GOLDEN_EMERALD,
            surfaceMaterial = prefs[Keys.SURFACE_MATERIAL]?.let { name ->
                SurfaceMaterial.entries.firstOrNull { it.name == name }
            } ?: SurfaceMaterial.LIQUID_GLASS,
            hardwareDecode = prefs[Keys.HARDWARE_DECODE] ?: true,
            checkForUpdatesEnabled = prefs[Keys.CHECK_FOR_UPDATES] ?: true,
            dismissedReleaseTag = prefs[Keys.DISMISSED_RELEASE_TAG].orEmpty(),
            mountedSafTreeUris = prefs[Keys.MOUNTED_SAF_TREES] ?: emptySet(),
            persistedRecentFiles = decodeRecentFiles(prefs[Keys.RECENT_FILES_JSON]),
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

    suspend fun setCheckForUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CHECK_FOR_UPDATES] = enabled }
    }

    suspend fun setDismissedReleaseTag(tag: String) {
        context.dataStore.edit { it[Keys.DISMISSED_RELEASE_TAG] = tag }
    }

    suspend fun addSafTreeUri(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.MOUNTED_SAF_TREES] ?: emptySet()
            prefs[Keys.MOUNTED_SAF_TREES] = current + uriString
        }
    }

    suspend fun removeSafTreeUri(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.MOUNTED_SAF_TREES] ?: emptySet()
            prefs[Keys.MOUNTED_SAF_TREES] = current - uriString
        }
    }

    suspend fun saveRecentFiles(records: List<PersistedRecentFile>) {
        val capped = records.take(MAX_PERSISTED_RECENTS)
        context.dataStore.edit { prefs ->
            prefs[Keys.RECENT_FILES_JSON] = encodeRecentFiles(capped)
        }
    }

    companion object {
        const val MAX_PERSISTED_RECENTS = 50

        fun encodeRecentFiles(records: List<PersistedRecentFile>): String {
            val array = JSONArray()
            records.forEach { rec ->
                val obj = JSONObject()
                obj.put("id", rec.id)
                if (rec.uriString != null) obj.put("uriString", rec.uriString)
                if (rec.localFilePath != null) obj.put("localFilePath", rec.localFilePath)
                obj.put("name", rec.name)
                obj.put("extension", rec.extension)
                if (rec.mimeType != null) obj.put("mimeType", rec.mimeType)
                obj.put("sizeBytes", rec.sizeBytes)
                obj.put("lastModifiedMillis", rec.lastModifiedMillis)
                obj.put("openedAtMillis", rec.openedAtMillis)
                obj.put("isPinned", rec.isPinned)
                obj.put("lastPage", rec.lastPage)
                obj.put("totalPages", rec.totalPages)
                array.put(obj)
            }
            return array.toString()
        }

        fun decodeRecentFiles(rawJson: String?): List<PersistedRecentFile> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(rawJson)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                        val ext = obj.optString("extension").ifBlank { "FILE" }
                        add(
                            PersistedRecentFile(
                                id = id,
                                uriString = obj.optString("uriString").takeIf { it.isNotBlank() },
                                localFilePath = obj.optString("localFilePath").takeIf { it.isNotBlank() },
                                name = name,
                                extension = ext,
                                mimeType = obj.optString("mimeType").takeIf { it.isNotBlank() },
                                sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                                lastModifiedMillis = obj.optLong("lastModifiedMillis", 0L),
                                openedAtMillis = obj.optLong("openedAtMillis", 0L),
                                isPinned = obj.optBoolean("isPinned", false),
                                lastPage = obj.optInt("lastPage", 1).coerceAtLeast(1),
                                totalPages = obj.optInt("totalPages", 1).coerceAtLeast(1),
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
