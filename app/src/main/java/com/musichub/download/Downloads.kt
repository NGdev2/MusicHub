package com.musichub.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.musichub.core.Track
import com.musichub.musicHub
import kotlinx.coroutines.flow.Flow

class Downloads(private val context: Context) {
    private val manager = WorkManager.getInstance(context)

    fun observe(id: String): Flow<List<WorkInfo>> = manager.getWorkInfosForUniqueWorkFlow(name(id))

    fun save(track: Track, automatic: Boolean = false) {
        context.musicHub.diagnostics.log("download.queued",
            mapOf("automatic" to if (automatic) 1L else 0L))
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("id" to track.id, "title" to track.title.take(512),
                "channel" to track.channel.take(512), "duration" to track.durationMs))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniqueWork(name(track.id), ExistingWorkPolicy.KEEP, request)
    }

    private fun name(id: String) = "audio:" + id
}
