package com.musichub

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.musichub.data.Library
import com.musichub.data.MusicDatabase
import com.musichub.data.PlayerStore
import com.musichub.download.Downloads

class MusicHubApp : Application() {
    val database by lazy { Room.databaseBuilder(this, MusicDatabase::class.java, "music.db").build() }
    val library by lazy { Library(this, database.saved()) }
    val playerStore by lazy { PlayerStore(this) }
    val downloads by lazy { Downloads(this) }
}

val Context.musicHub: MusicHubApp get() = applicationContext as MusicHubApp
