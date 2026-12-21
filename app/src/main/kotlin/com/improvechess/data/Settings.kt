package com.improvechess.data

import kotlinx.coroutines.flow.first
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ColorChoice { WHITE, BLACK, RANDOM }

data class AppSettings(
    val takebacksEnabled: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastColor: ColorChoice = ColorChoice.WHITE,
    val lastLevel: Int = 3,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val takebacks = booleanPreferencesKey("takebacks")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val theme = stringPreferencesKey("theme")
        val lastColor = stringPreferencesKey("last_color")
        val lastLevel = intPreferencesKey("last_level")
        val analysisVersion = intPreferencesKey("analysis_version")
    }

    /** Version of the analysis rules the stored analyses were made with (0 = before versioning). */
    suspend fun analysisVersion(): Int = context.dataStore.data.first()[Keys.analysisVersion] ?: 0
    suspend fun setAnalysisVersion(v: Int) = context.dataStore.edit { it[Keys.analysisVersion] = v }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings() = AppSettings(
        takebacksEnabled = this[Keys.takebacks] ?: false,
        soundEnabled = this[Keys.sound] ?: true,
        hapticsEnabled = this[Keys.haptics] ?: true,
        themeMode = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        lastColor = this[Keys.lastColor]?.let { runCatching { ColorChoice.valueOf(it) }.getOrNull() } ?: ColorChoice.WHITE,
        lastLevel = this[Keys.lastLevel] ?: 3,
    )

    suspend fun setTakebacks(v: Boolean) = context.dataStore.edit { it[Keys.takebacks] = v }
    suspend fun setSound(v: Boolean) = context.dataStore.edit { it[Keys.sound] = v }
    suspend fun setHaptics(v: Boolean) = context.dataStore.edit { it[Keys.haptics] = v }
    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[Keys.theme] = v.name }
    suspend fun setNewGameDefaults(color: ColorChoice, level: Int) = context.dataStore.edit {
        it[Keys.lastColor] = color.name
        it[Keys.lastLevel] = level
    }
}
