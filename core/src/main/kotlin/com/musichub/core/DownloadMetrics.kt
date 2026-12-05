package com.musichub.core

import kotlin.math.ceil

data class TransferSample(
    val bytes: Long,
    val total: Long?,
    val elapsedMs: Long,
    val bytesPerSecond: Long,
    val etaMs: Long?
)

class TransferMeter(private val startedMs: Long, expectedBytes: Long?, private val intervalMs: Long = 1_000) {
    private val total = expectedBytes?.takeIf { it > 0 }
    private var lastTime = startedMs
    private var lastBytes = 0L

    init { require(intervalMs > 0) }

    fun sample(bytes: Long, nowMs: Long, final: Boolean = false): TransferSample? {
        require(bytes >= lastBytes && nowMs >= lastTime)
        val interval = nowMs - lastTime
        if (!final && interval < intervalMs) return null
        val elapsed = nowMs - startedMs
        val speed = if (final) rate(bytes, elapsed) else rate(bytes - lastBytes, interval)
        lastTime = nowMs
        lastBytes = bytes
        val eta = total?.let { size ->
            when {
                bytes >= size -> 0L
                speed <= 0 -> null
                else -> ceil((size - bytes).toDouble() / speed * 1_000).toLong()
            }
        }
        return TransferSample(bytes, total, elapsed, speed, eta)
    }

    private fun rate(bytes: Long, ms: Long): Long =
        if (ms > 0) (bytes.toDouble() * 1_000 / ms).toLong() else 0
}

fun artworkUrl(id: String): String {
    require(isTrackId(id))
    return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
}

class AutoSaveGate {
    private var currentId: String? = null
    private var requested = false

    fun shouldSave(id: String?, playing: Boolean, enabled: Boolean): Boolean {
        if (currentId != id || !enabled) requested = false
        currentId = id
        if (id == null || !playing || !enabled || requested) return false
        requested = true
        return true
    }
}
