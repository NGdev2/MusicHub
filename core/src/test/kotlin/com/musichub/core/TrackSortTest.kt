package com.musichub.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class TrackSortTest {
    private val a = Track("aaaaaaaaaaa", "Beta", "A", 300)
    private val b = Track("bbbbbbbbbbb", "Alpha", "Z", 100)
    private val c = Track("ccccccccccc", "alpha", "A", 200)
    private val tracks = listOf(a, b, c)

    @Test fun relevanceAndAlphabeticalOrder() {
        assertSame(tracks, sortTracks(tracks, TrackSort.ORIGINAL, { it }))
        assertEquals(listOf(b, c, a), sortTracks(tracks, TrackSort.TITLE_ASC, { it }))
        assertEquals(listOf(a, b, c), sortTracks(tracks, TrackSort.TITLE_DESC, { it }))
        assertEquals(listOf(c, a, b), sortTracks(tracks, TrackSort.CHANNEL, { it }))
        assertEquals(listOf(a, b, c), tracks)
    }

    @Test fun durationAndQueueIndex() {
        val sorted = sortTracks(tracks, TrackSort.DURATION_ASC, { it })
        assertEquals(listOf(b, c, a), sorted)
        assertEquals(a.id, sorted[2].id)
        assertEquals(listOf(a, c, b), sortTracks(tracks, TrackSort.DURATION_DESC, { it }))
    }

    @Test fun savedMetadataAndPreferenceValidation() {
        data class Saved(val track: Track, val date: Long, val bytes: Long)
        val x = Saved(a, 3, 10)
        val y = Saved(b, 2, 30)
        val z = Saved(c, 1, 20)
        val items = listOf(x, y, z)
        assertEquals(listOf(z, y, x), sortTracks(items, TrackSort.SAVED_OLDEST, Saved::track, Saved::date))
        assertEquals(listOf(x, z, y), sortTracks(items, TrackSort.SIZE_ASC, Saved::track, sizeBytes = Saved::bytes))
        assertEquals(listOf(y, z, x), sortTracks(items, TrackSort.SIZE_DESC, Saved::track, sizeBytes = Saved::bytes))
        assertEquals(TrackSort.ORIGINAL, trackSort("SIZE_ASC", SEARCH_SORTS))
        assertEquals(TrackSort.SIZE_ASC, trackSort("SIZE_ASC", LIBRARY_SORTS))
        assertEquals(TrackSort.ORIGINAL, trackSort("unknown", LIBRARY_SORTS))
    }
}
