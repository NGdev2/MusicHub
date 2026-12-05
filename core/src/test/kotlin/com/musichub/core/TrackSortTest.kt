package com.musichub.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class TrackSortTest {
    private val a = Track("aaaaaaaaaaa", "Beta", "A", 300)
    private val b = Track("bbbbbbbbbbb", "Alpha", "Z", 100)
    private val c = Track("ccccccccccc", "alpha", "A", 200)
    private val tracks = listOf(a, b, c)

    @Test fun relevanceAndDurationOrder() {
        assertSame(tracks, sortTracks(tracks, TrackSort.ORIGINAL, { it }))
        val sorted = sortTracks(tracks, TrackSort.DURATION_ASC, { it })
        assertEquals(listOf(b, c, a), sorted)
        assertEquals(a.id, sorted[2].id)
        assertEquals(listOf(a, c, b), sortTracks(tracks, TrackSort.DURATION_DESC, { it }))
        assertEquals(listOf(a, b, c), tracks)
    }

    @Test fun equalDurationsKeepSourceOrder() {
        val items = listOf(a.copy(durationMs = 100), b, c)
        assertEquals(items, sortTracks(items, TrackSort.DURATION_ASC, { it }))
        assertEquals(listOf(items[2], items[0], items[1]), sortTracks(items, TrackSort.DURATION_DESC, { it }))
        assertEquals(emptyList(), sortTracks(emptyList<Track>(), TrackSort.DURATION_ASC, { it }))
    }

    @Test fun savedNewestAndOldest() {
        data class Saved(val track: Track, val date: Long)
        val x = Saved(a, 3)
        val y = Saved(b, 2)
        val z = Saved(c, 1)
        val items = listOf(x, y, z)
        assertSame(items, sortTracks(items, TrackSort.ORIGINAL, Saved::track, Saved::date))
        assertEquals(listOf(z, y, x), sortTracks(items, TrackSort.SAVED_OLDEST, Saved::track, Saved::date))
        assertEquals(listOf(y, z, x), sortTracks(items, TrackSort.DURATION_ASC, Saved::track, Saved::date))
    }

    @Test fun removedPreferencesReturnToDefault() {
        assertEquals(listOf(TrackSort.ORIGINAL, TrackSort.DURATION_ASC, TrackSort.DURATION_DESC), SEARCH_SORTS)
        assertEquals(listOf(TrackSort.ORIGINAL, TrackSort.SAVED_OLDEST,
            TrackSort.DURATION_ASC, TrackSort.DURATION_DESC), LIBRARY_SORTS)
        for (value in listOf("TITLE_ASC", "TITLE_DESC", "CHANNEL", "SIZE_ASC", "SIZE_DESC", "unknown", null)) {
            assertEquals(TrackSort.ORIGINAL, trackSort(value, SEARCH_SORTS))
            assertEquals(TrackSort.ORIGINAL, trackSort(value, LIBRARY_SORTS))
        }
        assertEquals(TrackSort.ORIGINAL, trackSort("SAVED_OLDEST", SEARCH_SORTS))
        assertEquals(TrackSort.SAVED_OLDEST, trackSort("SAVED_OLDEST", LIBRARY_SORTS))
        assertEquals(TrackSort.DURATION_DESC, trackSort("DURATION_DESC", SEARCH_SORTS))
    }
}
