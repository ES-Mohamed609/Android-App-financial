package com.esmohamed609.personalfinance.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.esmohamed609.personalfinance.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Persists the user's theme choice in Preferences DataStore.
 *
 * Takes the [DataStore] in its constructor so tests can supply a file-backed instance;
 * app code should use [ThemeSettingsStore.create].
 */
class ThemeSettingsStore(private val dataStore: DataStore<Preferences>) {

    /** Emits the saved theme mode, or [ThemeMode.SYSTEM] when nothing (or an unknown value) is stored. */
    val themeMode: Flow<ThemeMode> = dataStore.data
        .map { preferences -> preferences[THEME_MODE_KEY].toThemeMode() }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences -> preferences[THEME_MODE_KEY] = mode.name }
    }

    companion object {
        internal val THEME_MODE_KEY = stringPreferencesKey("theme_mode")

        /** Returns a store backed by the app's single settings DataStore file. */
        fun create(context: Context): ThemeSettingsStore =
            ThemeSettingsStore(context.applicationContext.settingsDataStore)
    }
}

private fun String?.toThemeMode(): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == this } ?: ThemeMode.SYSTEM

// The delegate guarantees one DataStore instance per process for this file.
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
