package com.musichub.extractor

import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveExtractionTest {
    @Test fun paginatesSearchWithoutDuplicateTracks() {
        val query = System.getenv("MUSICHUB_LIVE_QUERY").orEmpty().trim()
        assumeTrue("Set MUSICHUB_LIVE_QUERY to enable the live pagination check", query.isNotEmpty())
        val session = YouTube.searchSession(query)
        val first = session.page(0, 20)
        assertTrue(first.tracks.isNotEmpty())
        assertTrue(first.tracks.size <= 20)
        if (first.hasNext) {
            val second = session.page(1, 20)
            if (second.index == 1) {
                assertTrue(second.tracks.isNotEmpty())
                assertTrue(first.tracks.map { it.id }.intersect(second.tracks.map { it.id }.toSet()).isEmpty())
            } else assertTrue(!second.hasNext)
        }
        assertEquals(first.tracks, session.page(0, 20).tracks)
    }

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
