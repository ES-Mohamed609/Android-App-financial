package com.esmohamed609.personalfinance.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

// The delegate guarantees one DataStore instance per process for this file. Every settings store
// shares it.
internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
