package com.musichub.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.core.Track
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
                return@launch
            }
            _search.value = SearchState.Loading
            try {
                _search.value = SearchState.Results(withContext(Dispatchers.IO) { YouTube.search(query) })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _search.value = if (online()) SearchState.Failed else SearchState.Offline
            }
        }
    }

    fun observeDownload(id: String) = app.downloads.observe(id)
    fun save(track: Track) = app.downloads.save(track)

    suspend fun estimatedBytes(track: Track): Long? = try {
        withContext(Dispatchers.IO) {
            app.library.localFile(track.id)?.length() ?: YouTube.audio(track.id).estimatedBytes(track.durationMs)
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
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _message.value = "Не удалось удалить трек"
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
