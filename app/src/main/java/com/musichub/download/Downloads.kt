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
import kotlinx.coroutines.flow.Flow

class Downloads(context: Context) {
    private val manager = WorkManager.getInstance(context)

    fun observe(id: String): Flow<List<WorkInfo>> = manager.getWorkInfosForUniqueWorkFlow(name(id))

    fun save(track: Track) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("id" to track.id, "title" to track.title,
                "channel" to track.channel, "duration" to track.durationMs))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniqueWork(name(track.id), ExistingWorkPolicy.KEEP, request)
    }

    private fun name(id: String) = "audio:" + id
}
