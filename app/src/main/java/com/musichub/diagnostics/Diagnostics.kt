package com.musichub.diagnostics

import android.content.Context
import android.net.Uri
import android.os.Build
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
            } catch (_: SecurityException) {
                android.util.Log.w("MusicHub", "Cannot access diagnostics")
            }
        }
    }

    suspend fun export(uri: Uri) = withContext(dispatcher) {
        val snapshot = store.snapshot()
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open export")
        @Suppress("DEPRECATION")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        val device = (Build.MANUFACTURER + " " + Build.MODEL).replace('\n', ' ').replace('\r', ' ').take(160)
        val header = "MusicHub " + version + " | Android " + Build.VERSION.SDK_INT + " | " + device + "\n\n"
        output.use {
            it.write(header.toByteArray(Charsets.UTF_8))
            it.write(snapshot)
        }
    }

    suspend fun clear() = withContext(dispatcher) { store.clear() }
}
