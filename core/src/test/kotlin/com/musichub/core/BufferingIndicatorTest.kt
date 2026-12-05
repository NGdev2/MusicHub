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
    @Test fun briefSavedSeekDoesNotReveal() = runBlocking {
        var visible = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            revealBufferingIndicator(saved = true) { visible = true }
        }
        delay(100)
        job.cancelAndJoin()
        assertFalse(visible)
    }

    @Test fun briefOnlineBufferingDoesNotReveal() = runBlocking {
        var visible = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            revealBufferingIndicator(saved = false) { visible = true }
        }
        delay(50)
        job.cancelAndJoin()
        assertFalse(visible)
    }

    @Test fun sustainedBufferingRevealsAfterGracePeriod() = runBlocking {
        for (saved in listOf(true, false)) {
            var calls = 0
            val start = System.nanoTime()
            revealBufferingIndicator(saved) { calls++ }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            assertEquals(1, calls)
            assertTrue(elapsedMs >= if (saved) 700 else 300)
        }
    }

    @Test fun cancelledTrackCannotRevealDuringNewTrack() = runBlocking {
        val revealed = mutableListOf<String>()
        val old = launch(start = CoroutineStart.UNDISPATCHED) {
            revealBufferingIndicator(saved = true) { revealed += "old" }
        }
        old.cancelAndJoin()
        revealBufferingIndicator(saved = false) { revealed += "new" }
        assertEquals(listOf("new"), revealed)
    }
}
