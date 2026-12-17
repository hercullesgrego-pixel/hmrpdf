/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "horus_pdf_preferences"
)

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class LibraryLayoutMode {
    LIST,
    GRID
}

enum class SortOption {
    DATE_DESC,
    NAME_ASC,
    SIZE_DESC
}

data class UserPreferencesState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val isGridView: Boolean = false,
    val sortOption: SortOption = SortOption.DATE_DESC,
    val isHorizontalReading: Boolean = false
) {
    val layoutMode: LibraryLayoutMode
        get() = if (isGridView) LibraryLayoutMode.GRID else LibraryLayoutMode.LIST
}

class UserPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val IS_GRID_VIEW = booleanPreferencesKey("is_grid_view")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val HORIZONTAL_READING = booleanPreferencesKey("horizontal_reading")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val SYNC_WIFI_ONLY = booleanPreferencesKey("cloud_sync_wifi_only")
        val CONNECTED_EMAIL = stringPreferencesKey("connected_account_email")
        val LAST_DEFAULT_PROMPT_MS = longPreferencesKey("last_default_prompt_ms")
        val NEVER_ASK_DEFAULT = booleanPreferencesKey("never_ask_default_pdf")
    }

    private val safeData: Flow<Preferences> = context.userPrefsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val themeModeFlow: Flow<AppThemeMode> = safeData.map { prefs ->
        prefs[Keys.THEME_MODE]
            ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
            ?: AppThemeMode.SYSTEM
    }

    val isGridViewFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.IS_GRID_VIEW] ?: false
    }

    val sortOptionFlow: Flow<SortOption> = safeData.map { prefs ->
        prefs[Keys.SORT_OPTION]
            ?.let { runCatching { SortOption.valueOf(it) }.getOrNull() }
            ?: SortOption.DATE_DESC
    }

    val horizontalReadingFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.HORIZONTAL_READING] ?: false
    }

    val onboardingCompletedFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val syncEnabledFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.SYNC_ENABLED] ?: false
    }

    val syncWifiOnlyFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.SYNC_WIFI_ONLY] ?: true
    }

    val connectedEmailFlow: Flow<String?> = safeData.map { prefs ->
        prefs[Keys.CONNECTED_EMAIL]
    }

    val shouldPromptDefaultPdfFlow: Flow<Boolean> = safeData.map { prefs ->
        val neverAsk = prefs[Keys.NEVER_ASK_DEFAULT] ?: false
        if (neverAsk) return@map false

        val lastPrompt = prefs[Keys.LAST_DEFAULT_PROMPT_MS] ?: 0L
        val sevenDaysMs = 7L * 24 * 60 * 60 * 1000
        (System.currentTimeMillis() - lastPrompt) >= sevenDaysMs
    }

    val preferencesFlow: Flow<UserPreferencesState> = safeData.map { prefs ->
        UserPreferencesState(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.SYSTEM,
            isGridView = prefs[Keys.IS_GRID_VIEW] ?: false,
            sortOption = prefs[Keys.SORT_OPTION]
                ?.let { runCatching { SortOption.valueOf(it) }.getOrNull() }
                ?: SortOption.DATE_DESC,
            isHorizontalReading = prefs[Keys.HORIZONTAL_READING] ?: false
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setGridView(isGrid: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.IS_GRID_VIEW] = isGrid
        }
    }

    suspend fun setLayoutMode(mode: LibraryLayoutMode) {
        setGridView(mode == LibraryLayoutMode.GRID)
    }

    suspend fun setSortOption(option: SortOption) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.SORT_OPTION] = option.name
        }
    }

    suspend fun setHorizontalReading(horizontal: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.HORIZONTAL_READING] = horizontal
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setSyncEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.SYNC_ENABLED] = enabled
        }
    }

    suspend fun setSyncWifiOnly(wifiOnly: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.SYNC_WIFI_ONLY] = wifiOnly
        }
    }

    suspend fun setConnectedAccount(email: String?) {
        context.userPrefsDataStore.edit { prefs ->
            if (email == null) {
                prefs.remove(Keys.CONNECTED_EMAIL)
                prefs[Keys.SYNC_ENABLED] = false
            } else {
                prefs[Keys.CONNECTED_EMAIL] = email
            }
        }
    }

    suspend fun markDefaultPromptShown() {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.LAST_DEFAULT_PROMPT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun setNeverAskDefaultPdf(neverAsk: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.NEVER_ASK_DEFAULT] = neverAsk
        }
    }
}
