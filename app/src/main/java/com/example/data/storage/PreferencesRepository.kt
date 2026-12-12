package com.example.data.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppThemeAccent
import com.example.domain.model.DensityMode
import com.example.domain.model.SortField
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.archiverPrefs by preferencesDataStore(name = "archiver_yv_settings")

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: AppThemeAccent = AppThemeAccent.EMERALD,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val densityMode: DensityMode = DensityMode.COMFORTABLE,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val defaultThreads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8),
    val parallelQueue: Boolean = true,
    val smartExtractEnabled: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val AMOLED = booleanPreferencesKey("amoled_black")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val HIDDEN = booleanPreferencesKey("show_hidden")
        val DENSITY = stringPreferencesKey("density")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val THREADS = intPreferencesKey("default_threads")
        val PARALLEL = booleanPreferencesKey("parallel_queue")
        val SMART_EXTRACT = booleanPreferencesKey("smart_extract")
    }

    val preferences: Flow<AppPreferences> = context.archiverPrefs.data.map { prefs ->
        AppPreferences(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
            accent = runCatching { AppThemeAccent.valueOf(prefs[Keys.ACCENT] ?: "") }.getOrDefault(AppThemeAccent.EMERALD),
            amoledBlack = prefs[Keys.AMOLED] ?: true,
            dynamicColor = prefs[Keys.DYNAMIC] ?: false,
            showHiddenFiles = prefs[Keys.HIDDEN] ?: false,
            densityMode = runCatching { DensityMode.valueOf(prefs[Keys.DENSITY] ?: "") }.getOrDefault(DensityMode.COMFORTABLE),
            sortField = runCatching { SortField.valueOf(prefs[Keys.SORT_FIELD] ?: "") }.getOrDefault(SortField.NAME),
            sortAscending = prefs[Keys.SORT_ASC] ?: true,
            defaultThreads = prefs[Keys.THREADS] ?: Runtime.getRuntime().availableProcessors().coerceIn(2, 8),
            parallelQueue = prefs[Keys.PARALLEL] ?: true,
            smartExtractEnabled = prefs[Keys.SMART_EXTRACT] ?: true
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.archiverPrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateAccent(accent: AppThemeAccent) {
        context.archiverPrefs.edit { it[Keys.ACCENT] = accent.name }
    }

    suspend fun updateAmoledBlack(enabled: Boolean) {
        context.archiverPrefs.edit { it[Keys.AMOLED] = enabled }
    }

    suspend fun updateDynamicColor(enabled: Boolean) {
        context.archiverPrefs.edit { it[Keys.DYNAMIC] = enabled }
    }

    suspend fun updateShowHidden(show: Boolean) {
        context.archiverPrefs.edit { it[Keys.HIDDEN] = show }
    }

    suspend fun updateDensity(mode: DensityMode) {
        context.archiverPrefs.edit { it[Keys.DENSITY] = mode.name }
    }

    suspend fun updateSort(field: SortField, ascending: Boolean) {
        context.archiverPrefs.edit {
            it[Keys.SORT_FIELD] = field.name
            it[Keys.SORT_ASC] = ascending
        }
    }

    suspend fun updateThreadCount(threads: Int) {
        context.archiverPrefs.edit { it[Keys.THREADS] = threads.coerceIn(1, 16) }
    }

    suspend fun updateParallelQueue(parallel: Boolean) {
        context.archiverPrefs.edit { it[Keys.PARALLEL] = parallel }
    }

    suspend fun updateSmartExtract(enabled: Boolean) {
        context.archiverPrefs.edit { it[Keys.SMART_EXTRACT] = enabled }
    }
}
