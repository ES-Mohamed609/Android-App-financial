package com.esmohamed609.personalfinance.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrivacySettingsStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun open(file: File, job: Job) =
        PrivacySettingsStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file })

    @Test
    fun hiddenBalancesSurviveReopening() = runBlocking {
        val file = File(tempFolder.root, "settings.preferences_pb")
        val first = Job()
        val store = open(file, first)
        assertFalse(store.hideBalances.first())
        store.setHideBalances(true)
        first.cancelAndJoin()

        val second = Job()
        assertTrue(open(file, second).hideBalances.first())
        second.cancelAndJoin()
    }
}
