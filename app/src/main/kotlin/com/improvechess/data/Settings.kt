package com.improvechess.data

import androidx.datastore.preferences.core.longPreferencesKey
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
/** The colours: black and white with one accent, or the original wooden browns. Each has a light and a dark version. */
enum class ThemeStyle { MODERN, CLASSIC }
enum class ColorChoice { WHITE, BLACK, RANDOM }

data class AppSettings(
    val takebacksEnabled: Boolean = false,
    /** Buttons under the board that step back through the last 5 positions of a game (display only). */
    val moveArrows: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeStyle: ThemeStyle = ThemeStyle.MODERN,
    val lastColor: ColorChoice = ColorChoice.WHITE,
    val lastLevel: Int = 3,
    /** Look for a new version on GitHub when the app starts (at most once a day). */
    val autoUpdateCheck: Boolean = true,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val takebacks = booleanPreferencesKey("takebacks")
        val moveArrows = booleanPreferencesKey("move_arrows")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val theme = stringPreferencesKey("theme")
        val themeStyle = stringPreferencesKey("theme_style")
        val lastColor = stringPreferencesKey("last_color")
        val lastLevel = intPreferencesKey("last_level")
        val analysisVersion = intPreferencesKey("analysis_version")
        val autoUpdateCheck = booleanPreferencesKey("auto_update_check")
        val lastUpdateCheck = longPreferencesKey("last_update_check")
    }

    suspend fun lastUpdateCheck(): Long = context.dataStore.data.first()[Keys.lastUpdateCheck] ?: 0L
    suspend fun setLastUpdateCheck(v: Long) = context.dataStore.edit { it[Keys.lastUpdateCheck] = v }
    suspend fun setAutoUpdateCheck(v: Boolean) = context.dataStore.edit { it[Keys.autoUpdateCheck] = v }

    /** Version of the analysis rules the stored analyses were made with (0 = before versioning). */
    suspend fun analysisVersion(): Int = context.dataStore.data.first()[Keys.analysisVersion] ?: 0
    suspend fun setAnalysisVersion(v: Int) = context.dataStore.edit { it[Keys.analysisVersion] = v }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings() = AppSettings(
        takebacksEnabled = this[Keys.takebacks] ?: false,
        moveArrows = this[Keys.moveArrows] ?: false,
        soundEnabled = this[Keys.sound] ?: true,
        hapticsEnabled = this[Keys.haptics] ?: true,
        themeMode = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        themeStyle = this[Keys.themeStyle]?.let { runCatching { ThemeStyle.valueOf(it) }.getOrNull() } ?: ThemeStyle.MODERN,
        lastColor = this[Keys.lastColor]?.let { runCatching { ColorChoice.valueOf(it) }.getOrNull() } ?: ColorChoice.WHITE,
        lastLevel = this[Keys.lastLevel] ?: 3,
        autoUpdateCheck = this[Keys.autoUpdateCheck] ?: true,
    )

    suspend fun setTakebacks(v: Boolean) = context.dataStore.edit { it[Keys.takebacks] = v }
    suspend fun setMoveArrows(v: Boolean) = context.dataStore.edit { it[Keys.moveArrows] = v }
    suspend fun setSound(v: Boolean) = context.dataStore.edit { it[Keys.sound] = v }
    suspend fun setHaptics(v: Boolean) = context.dataStore.edit { it[Keys.haptics] = v }
    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[Keys.theme] = v.name }
    suspend fun setThemeStyle(v: ThemeStyle) = context.dataStore.edit { it[Keys.themeStyle] = v.name }
    suspend fun setNewGameDefaults(color: ColorChoice, level: Int) = context.dataStore.edit {
        it[Keys.lastColor] = color.name
        it[Keys.lastLevel] = level
    }
}
