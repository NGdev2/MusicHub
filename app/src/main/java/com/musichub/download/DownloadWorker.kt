package com.musichub.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.musichub.R
import com.musichub.core.Track
import com.musichub.extractor.YouTube
import com.musichub.musicHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        var temporary: File? = null
        try {
            val track = Track(
                inputData.getString("id") ?: error("Missing track ID"),
                inputData.getString("title").orEmpty(),
                inputData.getString("channel").orEmpty(),
                inputData.getLong("duration", 0)
            )
            val library = applicationContext.musicHub.library
            if (library.localFile(track.id) != null) return@withContext Result.success()
            setForeground(notification(track.title, -1))
            val source = YouTube.audio(track.id)
            val part = library.temporaryFile(track.id)
            temporary = part
            val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", YouTube.USER_AGENT)
                setRequestProperty("Accept-Encoding", "identity")
                instanceFollowRedirects = true
            }
            try {
                if (connection.responseCode != 200) throw IOException("HTTP " + connection.responseCode)
                val type = connection.contentType.orEmpty()
                if (type.startsWith("text/") || type.startsWith("video/") || type.contains("json"))
                    throw IOException("Unexpected response type")
                val length = connection.contentLengthLong.takeIf { it > 0 } ?: source.sizeBytes ?: -1
                var copied = 0L
                var lastUpdate = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastUpdate >= 500) {
                                val percent = if (length > 0) (copied.toDouble() / length * 100).toInt().coerceIn(0, 99) else -1
                                setProgress(workDataOf("percent" to percent))
                                setForeground(notification(track.title, percent))
                                lastUpdate = now
                            }
                        }
                        output.fd.sync()
                    }
                }
                ensureActive()
                if (copied == 0L || (length > 0 && copied != length)) throw IOException("Incomplete audio")
                library.publish(track, part)
                setProgress(workDataOf("percent" to 100))
                Result.success()
            } finally {
                connection.disconnect()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.w("DownloadWorker", "Audio download failed", error)
            Result.failure(workDataOf("error" to "Не удалось сохранить трек"))
        } finally {
            temporary?.delete()
        }
    }

    private fun notification(title: String, percent: Int): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("downloads", "Загрузки", NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, "downloads")
            .setSmallIcon(R.drawable.ic_music).setContentTitle(title)
            .setContentText("Сохранение аудио").setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0).build()
        val notificationId = (id.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
        return if (Build.VERSION.SDK_INT >= 29)
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification)
    }
}
