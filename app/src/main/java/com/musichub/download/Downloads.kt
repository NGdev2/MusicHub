package com.musichub.download

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.musichub.core.Track
import com.musichub.core.isTrackId
import com.musichub.musicHub
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

class Downloads(private val context: Context) {
    private val manager = WorkManager.getInstance(context)

    fun observe(id: String): Flow<List<WorkInfo>> = manager.getWorkInfosForUniqueWorkFlow(name(id))

    fun save(track: Track, automatic: Boolean = false) {
        val queuedAt = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("id" to track.id, "title" to track.title.take(512),
                "channel" to track.channel.take(512), "duration" to track.durationMs, "queuedAt" to queuedAt))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        val job = mapOf("job" to request.id.toString().take(8))
        context.musicHub.diagnostics.log("download.queued", mapOf("automatic" to if (automatic) 1L else 0L), job)
        val result = manager.enqueueUniqueWork(name(track.id), ExistingWorkPolicy.KEEP, request).result
        result.addListener({
            try {
                result.get()
            } catch (error: Exception) {
                context.musicHub.diagnostics.log("download.enqueue.failed", labels = job, error = error)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun ensureCover(id: String) {
        require(isTrackId(id))
        val request = OneTimeWorkRequestBuilder<CoverWorker>()
            .setInputData(workDataOf("id" to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        manager.enqueueUniqueWork("cover:" + id, ExistingWorkPolicy.KEEP, request)
    }

    private fun name(id: String) = "audio:" + id
}
