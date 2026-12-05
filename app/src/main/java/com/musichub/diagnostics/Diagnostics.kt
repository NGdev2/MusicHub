package com.musichub.diagnostics

import android.content.Context
import android.net.Uri
import com.musichub.core.RollingLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class Diagnostics(private val context: Context) {
    private val store = RollingLog(File(context.filesDir, "diagnostics"))
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    fun log(event: String, numbers: Map<String, Long> = emptyMap(),
            labels: Map<String, String> = emptyMap(), error: Throwable? = null) {
        scope.launch {
            try {
                store.append(event, numbers, labels, error)
            } catch (_: IOException) {
                android.util.Log.w("MusicHub", "Cannot write diagnostics")
            }
        }
    }

    suspend fun export(uri: Uri) = withContext(dispatcher) {
        val snapshot = store.snapshot()
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open export")
        output.use { it.write(snapshot) }
    }

    suspend fun clear() = withContext(dispatcher) { store.clear() }
}
