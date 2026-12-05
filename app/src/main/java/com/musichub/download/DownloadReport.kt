package com.musichub.download

import android.os.SystemClock
import androidx.work.Data
import androidx.work.workDataOf
import com.musichub.core.transferPercent

enum class DownloadPhase { QUEUED, RESOLVING, CONNECTING, TRANSFERRING, SAVING, ARTWORK, DONE }

data class DownloadReport(
    val phase: DownloadPhase = DownloadPhase.QUEUED,
    val phaseAt: Long = 0,
    val resolveMs: Long = 0,
    val connectMs: Long = 0,
    val downloadMs: Long = 0,
    val bytes: Long = 0,
    val total: Long = -1,
    val speed: Long = 0,
    val etaMs: Long = -1,
    val httpStatus: Int = -1,
    val finishedAt: Long = 0,
    val sampledAt: Long = 0,
    val accessStatus: String = "",
    val accessReason: String = "",
    val strategy: String = "",
    val streams: Int = 1,
    val reusedBytes: Long = 0,
    val networkBytes: Long = 0
) {
    val percent: Int get() = if (phase == DownloadPhase.DONE) 100 else transferPercent(bytes, total) ?: -1

    fun at(now: Long): DownloadReport {
        val elapsed = (now - phaseAt).coerceAtLeast(0)
        return when (phase) {
            DownloadPhase.RESOLVING -> copy(resolveMs = resolveMs + elapsed)
            DownloadPhase.CONNECTING -> copy(connectMs = connectMs + elapsed)
            DownloadPhase.TRANSFERRING -> copy(downloadMs = downloadMs + elapsed)
            else -> this
        }
    }

    fun data(): Data = workDataOf("phase" to phase.name, "phaseAt" to phaseAt, "resolveMs" to resolveMs,
        "connectMs" to connectMs, "downloadMs" to downloadMs, "bytes" to bytes, "total" to total,
        "speed" to speed, "etaMs" to etaMs, "httpStatus" to httpStatus, "finishedAt" to finishedAt,
        "sampledAt" to SystemClock.elapsedRealtime(), "percent" to percent,
        "accessStatus" to accessStatus, "accessReason" to accessReason, "strategy" to strategy,
        "streams" to streams, "reusedBytes" to reusedBytes, "networkBytes" to networkBytes)

    fun numbers(): Map<String, Long> = mapOf("resolveMs" to resolveMs, "connectMs" to connectMs,
        "downloadMs" to downloadMs, "bytes" to bytes, "total" to total,
        "bytesPerSecond" to speed, "httpStatus" to httpStatus.toLong(),
        "streams" to streams.toLong(), "reusedBytes" to reusedBytes, "networkBytes" to networkBytes)

    companion object {
        fun from(data: Data) = DownloadReport(
            phase = DownloadPhase.entries.firstOrNull { it.name == data.getString("phase") } ?: DownloadPhase.QUEUED,
            phaseAt = data.getLong("phaseAt", 0), resolveMs = data.getLong("resolveMs", 0),
            connectMs = data.getLong("connectMs", 0), downloadMs = data.getLong("downloadMs", 0),
            bytes = data.getLong("bytes", 0), total = data.getLong("total", -1),
            speed = data.getLong("speed", 0), etaMs = data.getLong("etaMs", -1),
            httpStatus = data.getInt("httpStatus", -1), finishedAt = data.getLong("finishedAt", 0),
            sampledAt = data.getLong("sampledAt", 0),
            accessStatus = data.getString("accessStatus").orEmpty(),
            accessReason = data.getString("accessReason").orEmpty(),
            strategy = data.getString("strategy").orEmpty(), streams = data.getInt("streams", 1),
            reusedBytes = data.getLong("reusedBytes", 0), networkBytes = data.getLong("networkBytes", 0)
        )
    }
}
