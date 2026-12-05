package com.musichub

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musichub.core.TrackSort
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
            first.setSearchSort(TrackSort.DURATION_ASC)
            first.setLibrarySort(TrackSort.DURATION_DESC)
            assertEquals(AppSettings(AppTheme.LIGHT, true, 50, TrackSort.DURATION_ASC, TrackSort.DURATION_DESC),
                first.values.first())
            firstJob.cancelAndJoin()
            val second = SettingsStore(PreferenceDataStoreFactory.create(
                scope = CoroutineScope(secondJob + Dispatchers.IO), produceFile = { file }))
            assertEquals(AppSettings(AppTheme.LIGHT, true, 50, TrackSort.DURATION_ASC, TrackSort.DURATION_DESC),
                second.values.first())
            second.setTheme(AppTheme.SYSTEM)
            second.setAutoSave(false)
            second.setSearchPageSize(-1)
            second.setSearchSort(TrackSort.SAVED_OLDEST)
            second.setLibrarySort(TrackSort.SAVED_OLDEST)
            assertEquals(AppSettings(AppTheme.SYSTEM, false, 20, TrackSort.ORIGINAL, TrackSort.SAVED_OLDEST),
                second.values.first())
        } finally {
            firstJob.cancelAndJoin()
            secondJob.cancelAndJoin()
            file.delete()
        }
        Unit
    }
}
