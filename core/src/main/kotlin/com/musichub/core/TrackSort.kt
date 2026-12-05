package com.musichub.core

enum class TrackSort { ORIGINAL, DURATION_ASC, DURATION_DESC, SAVED_OLDEST }

val SEARCH_SORTS = listOf(TrackSort.ORIGINAL, TrackSort.DURATION_ASC, TrackSort.DURATION_DESC)
val LIBRARY_SORTS = listOf(TrackSort.ORIGINAL, TrackSort.SAVED_OLDEST,
    TrackSort.DURATION_ASC, TrackSort.DURATION_DESC)

fun trackSort(value: String?, allowed: List<TrackSort>): TrackSort =
    allowed.firstOrNull { it.name == value } ?: TrackSort.ORIGINAL

/** ORIGINAL retains relevance in search and newest-first order in the library. */
fun <T> sortTracks(items: List<T>, order: TrackSort, track: (T) -> Track,
                   savedAt: (T) -> Long = { 0L }): List<T> = when (order) {
    TrackSort.ORIGINAL -> items
    TrackSort.DURATION_ASC -> items.sortedBy { track(it).durationMs }
    TrackSort.DURATION_DESC -> items.sortedByDescending { track(it).durationMs }
    TrackSort.SAVED_OLDEST -> items.sortedBy(savedAt)
}
