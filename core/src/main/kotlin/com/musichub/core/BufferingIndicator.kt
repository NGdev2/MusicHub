package com.musichub.core

import kotlinx.coroutines.delay

fun shouldIndicateBuffering(saved: Boolean, buffering: Boolean, error: Boolean): Boolean =
    !saved && buffering && !error

/** Suppress transient online buffering without delaying actual playback. */
suspend fun revealBufferingIndicator(reveal: () -> Unit) {
    delay(350)
    reveal()
}
