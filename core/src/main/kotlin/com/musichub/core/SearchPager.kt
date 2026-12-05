package com.musichub.core

import java.io.IOException

const val DEFAULT_SEARCH_PAGE_SIZE = 20
val SEARCH_PAGE_SIZES = listOf(10, DEFAULT_SEARCH_PAGE_SIZE, 30, 50)

fun searchPageSize(value: Int?): Int = value?.takeIf { it in SEARCH_PAGE_SIZES } ?: DEFAULT_SEARCH_PAGE_SIZE

data class SearchBatch<C : Any>(val tracks: List<Track>, val next: C?)
data class SearchPage(val index: Int, val size: Int, val tracks: List<Track>, val hasNext: Boolean,
                      val lastIndex: Int? = null)

fun nearbyPageIndices(page: SearchPage): IntRange =
    maxOf(0, page.index - 2)..minOf(page.index + 2, page.lastIndex ?: if (page.hasNext) Int.MAX_VALUE else page.index)

/** A single search session. Retains metadata only; requests continuation pages on demand. */
class SearchPager<C : Any>(
    private val first: () -> SearchBatch<C>,
    private val next: (C) -> SearchBatch<C>,
    private val cursorKey: (C) -> String,
    private val maxRequests: Int = 12
) {
    private val tracks = ArrayList<Track>()
    private val ids = HashSet<String>()
    private val visited = HashSet<String>()
    private var initialized = false
    private var cursor: C? = null

    init { require(maxRequests > 0) }

    @Synchronized
    fun page(index: Int, size: Int, checkCancellation: () -> Unit = {}): SearchPage {
        require(size in SEARCH_PAGE_SIZES && index >= 0 && index < Int.MAX_VALUE / size)
        val end = (index + 1) * size
        var requests = 0
        while (!initialized || (tracks.size < end && cursor != null)) {
            checkCancellation()
            if (requests++ >= maxRequests) throw IOException("Search continuation limit reached; retry")
            val token = cursor
            val batch = if (!initialized) first() else next(checkNotNull(token))
            checkCancellation()
            if (token != null) visited.add(cursorKey(token))
            batch.tracks.forEach { if (ids.add(it.id)) tracks.add(it) }
            cursor = batch.next?.takeUnless { cursorKey(it) in visited }
            initialized = true
        }
        val actual = if (tracks.isEmpty()) 0 else minOf(index, (tracks.size - 1) / size)
        val start = actual * size
        val stop = minOf(start + size, tracks.size)
        val last = if (cursor == null) ((tracks.size - 1) / size).coerceAtLeast(0) else null
        return SearchPage(actual, size, tracks.subList(start, stop).toList(), stop < tracks.size || cursor != null, last)
    }
}
