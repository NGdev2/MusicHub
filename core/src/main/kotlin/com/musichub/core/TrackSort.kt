package com.musichub.core

import java.text.Collator
import java.util.Locale

enum class TrackSort {
    ORIGINAL, TITLE_ASC, TITLE_DESC, CHANNEL, DURATION_ASC, DURATION_DESC,
    SAVED_OLDEST, SIZE_ASC, SIZE_DESC
}

val SEARCH_SORTS = TrackSort.entries.filter { it.ordinal <= TrackSort.DURATION_DESC.ordinal }
val LIBRARY_SORTS = TrackSort.entries.toList()

fun trackSort(value: String?, allowed: List<TrackSort>): TrackSort =
    allowed.firstOrNull { it.name == value } ?: TrackSort.ORIGINAL

/** ORIGINAL retains the source order (relevance or most recently saved). */
fun <T> sortTracks(items: List<T>, order: TrackSort, track: (T) -> Track,
                   savedAt: (T) -> Long = { 0L }, sizeBytes: (T) -> Long = { 0L }): List<T> {
    if (order == TrackSort.ORIGINAL) return items
    val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
    val titles = Comparator<T> { a, b -> collator.compare(track(a).title, track(b).title) }
    val channels = Comparator<T> { a, b -> collator.compare(track(a).channel, track(b).channel) }
    val comparator = when (order) {
        TrackSort.ORIGINAL -> return items
        TrackSort.TITLE_ASC -> titles
        TrackSort.TITLE_DESC -> titles.reversed()
        TrackSort.CHANNEL -> channels.then(titles)
        TrackSort.DURATION_ASC -> compareBy { track(it).durationMs }
        TrackSort.DURATION_DESC -> compareByDescending { track(it).durationMs }
        TrackSort.SAVED_OLDEST -> compareBy(savedAt)
        TrackSort.SIZE_ASC -> compareBy(sizeBytes)
        TrackSort.SIZE_DESC -> compareByDescending(sizeBytes)
    }
    return items.sortedWith(comparator)
}
