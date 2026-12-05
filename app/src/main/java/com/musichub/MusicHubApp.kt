package com.musichub

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.musichub.data.Library
import com.musichub.data.MusicDatabase
import com.musichub.data.PlayerStore
import com.musichub.download.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MusicHubApp : Application() {
    val database by lazy { Room.databaseBuilder(this, MusicDatabase::class.java, "music.db").build() }
    val library by lazy { Library(this, database.saved()) }
    val playerStore by lazy { PlayerStore(this) }
    val downloads by lazy { Downloads(this) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                library.reconcile()
            } catch (error: Exception) {
                android.util.Log.w("MusicHubApp", "Library reconciliation failed", error)
            }
        }
    }
}

val Context.musicHub: MusicHubApp get() = applicationContext as MusicHubApp
