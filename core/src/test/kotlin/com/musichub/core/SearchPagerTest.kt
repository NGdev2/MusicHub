package com.musichub.core

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SearchPagerTest {
    private fun tracks(range: IntRange) = range.map { Track("v" + it.toString().padStart(10, '0'), "Track $it", "Channel", 1000) }

    @Test fun lazyPagesDeduplicateAndReuse() {
        var calls = 0
        val pager = SearchPager(first = { calls++; SearchBatch(tracks(1..25), "a") },
            next = { calls++; SearchBatch(tracks(24..43), null) }, cursorKey = { it })
        assertEquals(SearchPage(0, 20, tracks(1..20), true), pager.page(0, 20))
        assertEquals(1, calls)
        assertEquals(SearchPage(1, 20, tracks(21..40), true, 2), pager.page(1, 20))
        assertEquals(2, calls)
        assertEquals(SearchPage(2, 20, tracks(41..43), false, 2), pager.page(2, 20))
        assertEquals(SearchPage(0, 20, tracks(1..20), true, 2), pager.page(0, 20))
        assertEquals(SearchPage(0, 50, tracks(1..43), false, 0), pager.page(0, 50))
        assertEquals(2, calls)
    }

    @Test fun fillsPageAcrossEmptyBatches() {
        val pager = SearchPager(first = { SearchBatch(tracks(1..7), 1) }, next = { cursor ->
            when (cursor) {
                1 -> SearchBatch(emptyList(), 2)
                2 -> SearchBatch(tracks(6..15), 3)
                else -> SearchBatch(tracks(16..21), null)
            }
        }, cursorKey = { it.toString() })
        assertEquals(SearchPage(0, 20, tracks(1..20), true, 1), pager.page(0, 20))
        assertEquals(SearchPage(1, 20, tracks(21..21), false, 1), pager.page(1, 20))
    }

    @Test fun emptyContinuationClampsToLastPage() {
        val pager = SearchPager(first = { SearchBatch(tracks(1..20), "next") },
            next = { SearchBatch(tracks(1..20), "next") }, cursorKey = { it })
        assertTrue(pager.page(0, 20).hasNext)
        assertEquals(SearchPage(0, 20, tracks(1..20), false, 0), pager.page(1, 20))
    }

    @Test fun failedContinuationCanBeRetried() {
        var attempts = 0
        val pager = SearchPager(first = { SearchBatch(tracks(1..20), "next") }, next = {
            if (++attempts == 1) throw IOException("network")
            SearchBatch(tracks(21..40), null)
        }, cursorKey = { it })
        assertFailsWith<IOException> { pager.page(1, 20) }
        assertEquals(SearchPage(0, 20, tracks(1..20), true), pager.page(0, 20))
        assertEquals(SearchPage(1, 20, tracks(21..40), false, 1), pager.page(1, 20))
        assertEquals(2, attempts)
    }

    @Test fun emptySearchAndSizeValidation() {
        val pager = SearchPager<String>(first = { SearchBatch(emptyList(), null) },
            next = { error("No continuation") }, cursorKey = { it })
        assertEquals(SearchPage(0, 20, emptyList(), false, 0), pager.page(0, 20))
        assertEquals(20, searchPageSize(null))
        assertEquals(20, searchPageSize(-1))
        assertEquals(50, searchPageSize(50))
        assertFailsWith<IllegalArgumentException> { pager.page(-1, 20) }
        assertFailsWith<IllegalArgumentException> { pager.page(0, 0) }
    }

    @Test fun capsRequestsAndPreservesProgressForRetry() {
        var calls = 0
        val pager = SearchPager(first = { calls++; SearchBatch(tracks(1..3), 1) }, next = {
            calls++
            SearchBatch(tracks((it * 3 + 1)..(it * 3 + 3)), it + 1)
        }, cursorKey = { it.toString() }, maxRequests = 2)
        repeat(3) { assertFailsWith<IOException> { pager.page(0, 20) }.also { assertFalse(it.message.isNullOrEmpty()) } }
        assertEquals(SearchPage(0, 20, tracks(1..20), true), pager.page(0, 20))
        assertEquals(7, calls)
    }

    @Test fun nearbyPagesAndDirectJump() {
        val pager = SearchPager(first = { SearchBatch(tracks(1..20), 1) }, next = { cursor ->
            SearchBatch(tracks((cursor * 20 + 1)..minOf(93, (cursor + 1) * 20)), (cursor + 1).takeIf { it < 5 })
        }, cursorKey = { it.toString() })
        assertEquals(listOf(0, 1, 2), nearbyPageIndices(pager.page(0, 20)).toList())
        val third = pager.page(2, 20)
        assertEquals(tracks(41..60), third.tracks)
        assertEquals(listOf(0, 1, 2, 3, 4), nearbyPageIndices(third).toList())
        val fifth = pager.page(4, 20)
        assertEquals(tracks(81..93), fifth.tracks)
        assertEquals(listOf(2, 3, 4), nearbyPageIndices(fifth).toList())
        assertEquals(listOf(1, 2, 3, 4), nearbyPageIndices(pager.page(3, 20)).toList())
        assertEquals(4, pager.page(6, 20).index)
    }

    @Test fun cancelledFetchDoesNotCommitCursor() {
        var calls = 0
        var checks = 0
        val pager = SearchPager(first = { calls++; SearchBatch(tracks(1..20), "next") },
            next = { SearchBatch(tracks(21..40), null) }, cursorKey = { it })
        assertFailsWith<java.util.concurrent.CancellationException> {
            pager.page(0, 20) { if (++checks == 2) throw java.util.concurrent.CancellationException() }
        }
        assertEquals(SearchPage(0, 20, tracks(1..20), true), pager.page(0, 20))
        assertEquals(2, calls)
    }
}
