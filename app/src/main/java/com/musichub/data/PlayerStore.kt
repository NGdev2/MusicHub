package com.musichub.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musichub.core.PlaybackState
import com.musichub.core.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Context.playerData by preferencesDataStore("player")

class PlayerStore(private val context: Context) {
    private val key = stringPreferencesKey("snapshot")
    private val updates = Channel<PlaybackState>(Channel.CONFLATED)
    @Volatile private var latest: PlaybackState? = null

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (state in updates) {
                try {
                    context.playerData.edit { it[key] = encode(state) }
                } catch (error: java.io.IOException) {
                    android.util.Log.w("PlayerStore", "Cannot save playback state", error)
                }
            }
        }
    }

    fun save(state: PlaybackState) {
        val normalized = state.normalized()
        latest = normalized
        updates.trySend(normalized)
    }

    suspend fun load(): PlaybackState = try {
        latest ?: context.playerData.data.first()[key]?.let(::decode) ?: PlaybackState()
    } catch (error: java.io.IOException) {
        PlaybackState()
    } catch (error: org.json.JSONException) {
        PlaybackState()
    } catch (error: IllegalArgumentException) {
        PlaybackState()
    }

    private fun encode(state: PlaybackState): String = JSONObject().apply {
        put("queue", JSONArray().apply {
            state.queue.forEach {
                put(JSONObject().put("id", it.id).put("title", it.title)
                    .put("channel", it.channel).put("duration", it.durationMs))
            }
        })
        put("index", state.index)
        put("position", state.positionMs)
        put("repeat", state.repeat)
        put("shuffle", state.shuffle)
    }.toString()

    private fun decode(value: String): PlaybackState {
        val json = JSONObject(value)
        val items = json.getJSONArray("queue")
        val queue = List(items.length()) {
            val item = items.getJSONObject(it)
            Track(item.getString("id"), item.getString("title"), item.getString("channel"), item.getLong("duration"))
        }
        return PlaybackState(queue, json.getInt("index"), json.getLong("position"),
            json.getInt("repeat"), json.getBoolean("shuffle")).normalized()
    }
}
