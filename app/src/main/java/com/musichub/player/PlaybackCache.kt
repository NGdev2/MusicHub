package com.musichub.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.musichub.core.AUDIO_BLOCK_BYTES
import com.musichub.core.AudioRange
import com.musichub.diagnostics.Diagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@OptIn(UnstableApi::class)
class PlaybackCache(context: Context, private val diagnostics: Diagnostics,
                    directory: File = File(context.cacheDir, "playback-audio")) {
    private val storage = lazy {
        SimpleCache(directory, LeastRecentlyUsedCacheEvictor(96L * 1024 * 1024),
            StandaloneDatabaseProvider(context.applicationContext))
    }

    fun factory(upstream: DataSource.Factory): DataSource.Factory = DataSource.Factory {
        try {
            val cache = storage.value
            CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream)
                .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(cache).setFragmentSize(AUDIO_BLOCK_BYTES))
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()
        } catch (error: Exception) {
            diagnostics.log("playback.cache.unavailable", error = error)
            upstream.createDataSource()
        }
    }

    /** Read committed bytes only; cache eviction or a missing span falls back to HTTP in the caller. */
    suspend fun copyPrefix(key: String, url: String, range: AudioRange, target: File): Long {
        val context = currentCoroutineContext()
        return try {
            val cache = storage.value
            val length = cache.getCachedLength(key, range.start, range.length).coerceIn(0, range.length)
            if (length == 0L) return 0
            val reader = CacheDataSource.Factory().setCache(cache)
                .setCacheWriteDataSinkFactory(null).createDataSource()
            try {
                reader.open(DataSpec.Builder().setUri(url).setKey(key)
                    .setPosition(range.start).setLength(length).build())
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var remaining = length
                    while (remaining > 0) {
                        context.ensureActive()
                        val count = reader.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                        if (count <= 0) throw IOException("Incomplete cached span")
                        output.write(buffer, 0, count)
                        remaining -= count
                    }
                }
            } finally { reader.close() }
            length
        } catch (error: CancellationException) {
            target.delete()
            throw error
        } catch (error: Exception) {
            target.delete()
            diagnostics.log("playback.cache.readFailed", error = error)
            0
        }
    }

    fun release() {
        if (storage.isInitialized()) storage.value.release()
    }
}
