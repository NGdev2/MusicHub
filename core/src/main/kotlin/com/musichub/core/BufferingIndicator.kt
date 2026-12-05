package com.musichub.core

import kotlinx.coroutines.delay

/** Suppress transient decoder/seek buffering without delaying actual playback. */
suspend fun revealBufferingIndicator(saved: Boolean, reveal: () -> Unit) {
    delay(if (saved) 750L else 350L)
    reveal()
}
