package com.musichub.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.musichub.R
import com.musichub.core.Track
import com.musichub.core.audioAccessFailure
import com.musichub.core.TransferMeter
import com.musichub.core.copyAudio
import com.musichub.extractor.YouTube
import com.musichub.musicHub
import com.musichub.network.consume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val app get() = applicationContext.musicHub
    private val manager get() = applicationContext.getSystemService(NotificationManager::class.java)
    private val notificationId get() = (id.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
    private val jobLabel get() = id.toString().take(8)
    private var report = DownloadReport()
    private var copied = 0L

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        var temporary: File? = null
        try {
            val track = Track(inputData.getString("id") ?: error("Missing track ID"),
                inputData.getString("title").orEmpty(), inputData.getString("channel").orEmpty(),
                inputData.getLong("duration", 0))
            if (app.library.localFile(track.id) != null) return@withContext Result.success()

            report = DownloadReport(phase = DownloadPhase.RESOLVING, phaseAt = now())
            val queuedAt = inputData.getLong("queuedAt", System.currentTimeMillis())
            log("download.started", extra = mapOf(
                "queueMs" to (System.currentTimeMillis() - queuedAt).coerceAtLeast(0),
                "attempt" to runAttemptCount.toLong()))
            manager.createNotificationChannel(NotificationChannel("downloads", "Загрузки", NotificationManager.IMPORTANCE_LOW))
            setForeground(foreground(track.title))
            var attempt = 0
            while (true) {
                setProgress(snapshot().data())
                log("download.resolving")
                val cached = YouTube.cachedAudio(track.id) != null
                val source = YouTube.audio(track.id)
                transition(DownloadPhase.CONNECTING)
                report = report.copy(total = source.sizeBytes ?: -1)
                log("download.resolved", extra = mapOf("cached" to if (cached) 1L else 0L))
                val request = Request.Builder().url(source.url)
                    .header("User-Agent", YouTube.USER_AGENT).header("Accept-Encoding", "identity").build()
                val retry = YouTube.httpClient.newCall(request).consume { response ->
                    report = report.copy(httpStatus = response.code)
                    log("download.headers")
                    if (response.code in setOf(403, 404, 410) && cached && attempt == 0) {
                        true
                    } else {
                        if (response.code != 200) throw IOException("Unexpected HTTP status")
                        val body = response.body ?: throw IOException("Missing response body")
                        val type = body.contentType()?.toString().orEmpty().lowercase(Locale.ROOT)
                        if (type.startsWith("text/") || type.startsWith("video/") || type.contains("json")) {
                            log("download.invalidContent")
                            throw IOException("Unexpected response type")
                        }
                        val reported = body.contentLength().takeIf { it > 0 }
                        val expected = source.sizeBytes
                        if (reported != null && expected != null && reported != expected) {
                            log("download.lengthMismatch", extra = mapOf("reported" to reported, "expected" to expected))
                            throw IOException("Audio length does not match stream metadata")
                        }
                        val length = expected ?: reported
                        report = report.copy(total = length ?: -1)
                        transition(DownloadPhase.TRANSFERRING)
                        val meter = TransferMeter(report.phaseAt, length)
                        var lastNotification = report.phaseAt
                        val part = app.library.temporaryFile(track.id)
                        temporary = part
                        body.byteStream().use { input ->
                            FileOutputStream(part).use { output ->
                                copied = copyAudio(input, output, length, checkCancellation = { ensureActive() }) { bytes ->
                                    copied = bytes
                                    val timestamp = now()
                                    meter.sample(bytes, timestamp)?.let { sample ->
                                        report = report.copy(speed = sample.bytesPerSecond, etaMs = sample.etaMs ?: -1)
                                        setProgress(snapshot().data())
                                        if (timestamp - lastNotification >= 2_000) {
                                            runCatching { manager.notify(notificationId, notification(track.title)) }
                                            lastNotification = timestamp
                                        }
                                    }
                                }
                                val final = checkNotNull(meter.sample(copied, now(), final = true))
                                report = report.copy(speed = final.bytesPerSecond, etaMs = 0)
                                transition(DownloadPhase.SAVING)
                                output.fd.sync()
                            }
                        }
                        ensureActive()
                        app.library.publish(track, part)
                        log("download.audioSaved")
                        false
                    }
                }
                if (!retry) break
                log("download.refreshUrl")
                YouTube.invalidate(track.id)
                attempt++
                transition(DownloadPhase.RESOLVING)
            }
            transition(DownloadPhase.ARTWORK)
            if (!app.artwork.ensureSavedCover(track.id)) {
                log("download.artworkDeferred")
                try {
                    app.downloads.ensureCover(track.id)
                } catch (error: Exception) {
                    log("download.artworkEnqueueFailed", error)
                }
            }
            transition(DownloadPhase.DONE, publish = false)
            report = report.copy(total = copied, finishedAt = System.currentTimeMillis())
            log("download.completed")
            Result.success(snapshot().data())
        } catch (error: CancellationException) {
            log("download.cancelled")
            throw error
        } catch (error: Exception) {
            ensureActive()
            inputData.getString("id")?.let(YouTube::invalidate)
            val failure = error.audioAccessFailure()
            log("download.failed", error)
            Result.failure(snapshot().copy(finishedAt = System.currentTimeMillis(),
                accessStatus = failure?.status?.name.orEmpty(),
                accessReason = failure?.reason?.name.orEmpty()).data())
        } finally {
            temporary?.delete()
        }
    }

    private fun now() = SystemClock.elapsedRealtime()
    private fun snapshot() = report.at(now()).copy(bytes = copied)

    private suspend fun transition(phase: DownloadPhase, publish: Boolean = true) {
        report = snapshot().copy(phase = phase, phaseAt = now())
        if (publish) setProgress(report.data())
    }

    private fun log(event: String, error: Throwable? = null, extra: Map<String, Long> = emptyMap()) {
        val state = snapshot()
        app.diagnostics.log(event, state.numbers() + extra,
            mapOf("job" to jobLabel, "phase" to state.phase.name) +
                (error?.audioAccessFailure()?.labels().orEmpty()) +
                (inputData.getString("id")?.let { mapOf("trackKey" to it.hashCode().toUInt().toString(16)) }.orEmpty()), error)
    }

    private fun notification(title: String) = NotificationCompat.Builder(applicationContext, "downloads")
        .setSmallIcon(R.drawable.ic_music).setContentTitle(title)
        .setContentText("Сохранение аудио").setOngoing(true).setOnlyAlertOnce(true)
        .setProgress(100, snapshot().percent.coerceAtLeast(0), snapshot().percent < 0).build()

    private fun foreground(title: String): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= 29)
            ForegroundInfo(notificationId, notification(title), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification(title))
}
