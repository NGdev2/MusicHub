package com.musichub.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppTheme { DARK, LIGHT, SYSTEM }
data class AppSettings(val theme: AppTheme = AppTheme.DARK, val autoSave: Boolean = false)

private val Context.settingsData by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val autoSaveKey = booleanPreferencesKey("auto_save")
    val values = context.settingsData.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { preferences ->
            val theme = AppTheme.entries.firstOrNull { it.name == preferences[themeKey] } ?: AppTheme.DARK
            AppSettings(theme, preferences[autoSaveKey] ?: false)
        }

    suspend fun setTheme(theme: AppTheme) {
        context.settingsData.edit { it[themeKey] = theme.name }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.settingsData.edit { it[autoSaveKey] = enabled }
    }
}
