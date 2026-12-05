package com.musichub

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musichub.core.AUDIO_BLOCK_BYTES
import com.musichub.core.AudioRange
import com.musichub.player.PlaybackCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@OptIn(UnstableApi::class)
class PlaybackCacheTest {
    @Test fun reusesCommittedPlaybackBytesWithoutUpstream() = runBlocking {
        withContext(Dispatchers.IO) {
            val app = ApplicationProvider.getApplicationContext<MusicHubApp>()
            val directory = File(app.cacheDir, "playback-cache-test-" + UUID.randomUUID())
            val target = File(app.cacheDir, "playback-cache-output-" + UUID.randomUUID())
            val cache = PlaybackCache(app, app.diagnostics, directory)
            val bytes = ByteArray(AUDIO_BLOCK_BYTES.toInt() + 137) { (it * 31).toByte() }
            val key = "a".repeat(64)
            val url = "https://example.test/audio"
            var opens = 0
            try {
                val reader = cache.factory(DataSource.Factory { opens++; ByteArrayDataSource(bytes) }).createDataSource()
                try {
                    reader.open(DataSpec.Builder().setUri(url).setKey(key)
                        .setFlags(DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION).build())
                    val buffer = ByteArray(8192)
                    while (reader.read(buffer, 0, buffer.size) >= 0) Unit
                } finally { reader.close() }
                assertEquals(1, opens)
                val range = AudioRange(100, AUDIO_BLOCK_BYTES + 137)
                assertEquals(range.length, cache.copyPrefix(key, url, range, target))
                assertArrayEquals(bytes.copyOfRange(100, bytes.size), target.readBytes())
                assertEquals(1, opens)
                assertEquals(0L, cache.copyPrefix("b".repeat(64), url, range, target))
            } finally {
                cache.release()
                directory.deleteRecursively()
                target.delete()
            }
        }
        Unit
    }
}
