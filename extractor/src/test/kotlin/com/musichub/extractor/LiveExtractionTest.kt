package com.musichub.extractor

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveExtractionTest {
    @Test fun searchesAndResolvesAudio() {
        val query = System.getenv("MUSICHUB_LIVE_QUERY").orEmpty().trim()
        assumeTrue("Set MUSICHUB_LIVE_QUERY to enable the live metadata check", query.isNotEmpty())
        val results = YouTube.search(query)
        assertTrue(results.isNotEmpty(), "No videos returned for the test query")
        val requestedId = System.getenv("MUSICHUB_LIVE_VIDEO_ID").orEmpty().trim()
        val track = if (requestedId.isEmpty()) results.first()
            else assertNotNull(results.firstOrNull { it.id == requestedId }, "Test video not found")
        val source = YouTube.audio(track.id)
        assertTrue(source.url.startsWith("https://"))
        assertTrue(source.estimatedBytes(track.durationMs)?.let { it > 0 } == true)
    }
}
