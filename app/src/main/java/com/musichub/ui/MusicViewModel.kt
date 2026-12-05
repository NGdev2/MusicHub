package com.musichub.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.core.Track
import com.musichub.core.estimateBytes
import com.musichub.data.AppTheme
import com.musichub.extractor.YouTube
import com.musichub.musicHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SearchState {
    data object Initial : SearchState
    data object Loading : SearchState
    data object Offline : SearchState
    data object Failed : SearchState
    data class Results(val tracks: List<Track>) : SearchState
}

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.musicHub
    private var searchJob: Job? = null
    private val _search = MutableStateFlow<SearchState>(SearchState.Initial)
    val search = _search.asStateFlow()
    val saved = app.library.tracks
    val settings = app.settings.values
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun search(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _search.value = SearchState.Initial
            return
        }
        searchJob = viewModelScope.launch {
            if (!online()) {
                _search.value = SearchState.Offline
                app.diagnostics.log("search.offline")
                return@launch
            }
            _search.value = SearchState.Loading
            val started = android.os.SystemClock.elapsedRealtime()
            try {
                val tracks = withContext(Dispatchers.IO) { YouTube.search(query) }
                _search.value = SearchState.Results(tracks)
                app.diagnostics.log("search.completed", mapOf("results" to tracks.size.toLong(),
                    "elapsedMs" to android.os.SystemClock.elapsedRealtime() - started))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                app.diagnostics.log("search.failed",
                    mapOf("elapsedMs" to android.os.SystemClock.elapsedRealtime() - started), error = error)
                _search.value = if (online()) SearchState.Failed else SearchState.Offline
            }
        }
    }

    fun observeDownload(id: String) = app.downloads.observe(id)
    fun save(track: Track) {
        try {
            app.downloads.save(track)
        } catch (error: Exception) {
            app.diagnostics.log("download.enqueue.failed", error = error)
            _message.value = "Не удалось поставить загрузку в очередь"
        }
    }

    suspend fun estimatedBytes(track: Track): Long? = try {
        withContext(Dispatchers.IO) {
            app.library.localFile(track.id)?.length()
                ?: YouTube.cachedAudio(track.id)?.estimatedBytes(track.durationMs)
                ?: estimateBytes(128, track.durationMs)
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        null
    }

    fun remove(id: String) {
        viewModelScope.launch {
            try {
                app.library.remove(id)
                app.diagnostics.log("library.removed")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                app.diagnostics.log("library.remove.failed", error = error)
                _message.value = "Не удалось удалить трек"
            }
        }
    }

    fun setTheme(theme: AppTheme) = settingAction { app.settings.setTheme(theme) }

    fun setAutoSave(enabled: Boolean) = settingAction { app.settings.setAutoSave(enabled) }

    fun exportLogs(uri: Uri) = settingAction {
        app.diagnostics.export(uri)
        _message.value = "Логи экспортированы"
    }

    fun clearLogs() = settingAction {
        app.diagnostics.clear()
        _message.value = "Логи очищены"
    }

    private fun settingAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                app.diagnostics.log("settings.failed", error = error)
                _message.value = "Не удалось выполнить операцию"
            }
        }
    }

    fun clearMessage() { _message.value = null }

    private fun online(): Boolean {
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
}
