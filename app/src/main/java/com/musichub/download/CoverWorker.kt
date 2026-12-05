package com.musichub.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.musichub.core.isTrackId
import com.musichub.musicHub

/** An artwork failure must not invalidate an already saved audio file. */
class CoverWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val trackId = inputData.getString("id")?.takeIf(::isTrackId) ?: return Result.failure()
        val app = applicationContext.musicHub
        if (app.artwork.ensureSavedCover(trackId)) return Result.success()
        app.diagnostics.log("artwork.backfill.failed", mapOf("attempt" to runAttemptCount.toLong()))
        return if (runAttemptCount < 2) Result.retry() else Result.failure()
    }
}
