package com.esmohamed609.personalfinance.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Persists whether balances are hidden on the dashboard, so the choice survives restarts. */
class PrivacySettingsStore(private val dataStore: DataStore<Preferences>) {

    /** True when the user chose to hide amounts. Defaults to showing them. */
    val hideBalances: Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[HIDE_BALANCES_KEY] ?: false }
        .distinctUntilChanged()

    suspend fun setHideBalances(hidden: Boolean) {
        dataStore.edit { preferences -> preferences[HIDE_BALANCES_KEY] = hidden }
    }

    companion object {
        internal val HIDE_BALANCES_KEY = booleanPreferencesKey("hide_balances")

        fun create(context: Context): PrivacySettingsStore =
            PrivacySettingsStore(context.applicationContext.settingsDataStore)
    }
}
