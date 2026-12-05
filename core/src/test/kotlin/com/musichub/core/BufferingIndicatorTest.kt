package com.musichub.core

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BufferingIndicatorTest {
    @Test fun onlyOnlineBufferingWithoutErrorIsEligible() {
        for (saved in listOf(false, true)) {
            for (buffering in listOf(false, true)) {
                for (error in listOf(false, true)) {
                    assertEquals(!saved && buffering && !error,
                        shouldIndicateBuffering(saved, buffering, error))
                }
            }
        }
    }

    @Test fun briefOnlineBufferingDoesNotReveal() = runBlocking {
        var visible = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            revealBufferingIndicator { visible = true }
        }
        delay(50)
        job.cancelAndJoin()
        assertFalse(visible)
    }

    @Test fun sustainedOnlineBufferingRevealsAfterGracePeriod() = runBlocking {
        var calls = 0
        val start = System.nanoTime()
        revealBufferingIndicator { calls++ }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(1, calls)
        assertTrue(elapsedMs >= 300)
    }

    @Test fun cancelledOnlineTrackCannotRevealDuringNewTrack() = runBlocking {
        val revealed = mutableListOf<String>()
        val old = launch(start = CoroutineStart.UNDISPATCHED) {
            revealBufferingIndicator { revealed += "old" }
        }
        old.cancelAndJoin()
        revealBufferingIndicator { revealed += "new" }
        assertEquals(listOf("new"), revealed)
    }
}
