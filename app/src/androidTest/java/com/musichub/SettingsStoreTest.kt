package com.musichub

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musichub.data.AppSettings
import com.musichub.data.AppTheme
import com.musichub.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SettingsStoreTest {
    @Test fun defaultsAndPersistentSettings() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<MusicHubApp>()
        val file = File(app.cacheDir, UUID.randomUUID().toString() + ".preferences_pb")
        val firstJob = SupervisorJob()
        val secondJob = SupervisorJob()
        try {
            val first = SettingsStore(PreferenceDataStoreFactory.create(
                scope = CoroutineScope(firstJob + Dispatchers.IO), produceFile = { file }))
            assertEquals(AppSettings(), first.values.first())
            first.setTheme(AppTheme.LIGHT)
            first.setAutoSave(true)
            first.setSearchPageSize(50)
            assertEquals(AppSettings(AppTheme.LIGHT, true, 50), first.values.first())
            firstJob.cancelAndJoin()
            val second = SettingsStore(PreferenceDataStoreFactory.create(
                scope = CoroutineScope(secondJob + Dispatchers.IO), produceFile = { file }))
            assertEquals(AppSettings(AppTheme.LIGHT, true, 50), second.values.first())
            second.setTheme(AppTheme.SYSTEM)
            second.setAutoSave(false)
            second.setSearchPageSize(-1)
            assertEquals(AppSettings(AppTheme.SYSTEM, false, 20), second.values.first())
        } finally {
            firstJob.cancelAndJoin()
            secondJob.cancelAndJoin()
            file.delete()
        }
        Unit
    }
}
