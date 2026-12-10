package com.esmohamed609.personalfinance.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.esmohamed609.personalfinance.core.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemeSettingsStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun storeFile(): File = File(tempFolder.root, "settings.preferences_pb")

    /** Opens a store on [file]; cancel [job] to close it so another instance can open the same file. */
    private fun openStore(file: File, job: Job): ThemeSettingsStore {
        val scope = CoroutineScope(Dispatchers.IO + job)
        return ThemeSettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    @Test
    fun defaultsToSystemWhenNothingSaved() = runBlocking {
        val job = Job()
        val store = openStore(storeFile(), job)

        assertEquals(ThemeMode.SYSTEM, store.themeMode.first())
        job.cancelAndJoin()
    }

    @Test
    fun savedChoiceIsEmittedImmediately() = runBlocking {
        val job = Job()
        val store = openStore(storeFile(), job)

        store.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, store.themeMode.first())
        job.cancelAndJoin()
    }

    @Test
    fun choicePersistsAcrossStoreInstances() = runBlocking {
        val file = storeFile()

        val firstJob = Job()
        openStore(file, firstJob).setThemeMode(ThemeMode.LIGHT)
        firstJob.cancelAndJoin()

        // A fresh DataStore on the same file stands in for an app restart.
        val secondJob = Job()
        val reopened = openStore(file, secondJob)
        assertEquals(ThemeMode.LIGHT, reopened.themeMode.first())
        secondJob.cancelAndJoin()
    }

    @Test
    fun unknownStoredValueFallsBackToSystem() = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { storeFile() }
        dataStore.edit { it[ThemeSettingsStore.THEME_MODE_KEY] = "SEPIA" }

        assertEquals(ThemeMode.SYSTEM, ThemeSettingsStore(dataStore).themeMode.first())
        job.cancelAndJoin()
    }
}
