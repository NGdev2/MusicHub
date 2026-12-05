package com.musichub.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** Existing image calls may finish; new network image requests wait for audio. */
class AudioPriority {
    private data class State(val buffering: Boolean = false, val downloading: Boolean = false)
    private val state = MutableStateFlow(State())

    val busy: Boolean get() = state.value.let { it.buffering || it.downloading }

    @Synchronized fun buffering(active: Boolean) {
        state.value = state.value.copy(buffering = active)
    }

    @Synchronized fun downloading(active: Boolean) {
        state.value = state.value.copy(downloading = active)
    }

    suspend fun awaitArtwork() {
        state.first { !it.buffering && !it.downloading }
    }
}
