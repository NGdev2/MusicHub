package com.musichub.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import com.musichub.core.artworkUrl
import com.musichub.diagnostics.Diagnostics
import com.musichub.extractor.YouTube
import com.musichub.network.AudioPriority
import com.musichub.network.consume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ArtworkStore(context: Context, private val library: Library, private val diagnostics: Diagnostics,
                   private val audioPriority: AudioPriority) {
    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val client = YouTube.httpClient.newBuilder()
        .cache(Cache(File(context.cacheDir, "artwork-http"), 24L * 1024 * 1024))
        .callTimeout(8, TimeUnit.SECONDS)
        .build()
    private val locks = Array(64) { Mutex() }
    private val downloads = Semaphore(4)
    private val cache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    private data class ImageResult(val bitmap: Bitmap, val persisted: Boolean)

    suspend fun load(id: String, targetPx: Int = 768, persist: Boolean = false): Bitmap? =
        loadResult(id, targetPx, persist)?.bitmap

    suspend fun ensureSavedCover(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (library.localFile(id) == null) return@withContext true
            val saved = withTimeoutOrNull(12_000) { loadResult(id, 192, true)?.persisted } == true
            saved || library.localFile(id) == null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnostics.log("artwork.ensure.failed", error = error)
            false
        }
    }

    private suspend fun loadResult(id: String, targetPx: Int, persist: Boolean): ImageResult? =
        withContext(Dispatchers.IO) {
            try {
                locks[(id.hashCode() and Int.MAX_VALUE) % locks.size].withLock {
                    val local = library.coverFile(id)
                    var bytes = local.takeIf { it.isFile && it.length() in 1..MAX_BYTES.toLong() }
                        ?.let { runCatching { it.readBytes() }.getOrNull() }
                    val diskBitmap = bytes?.let { decode(it, targetPx) }
                    var bitmap = diskBitmap
                    if (bitmap == null) {
                        bytes = cache.get(id)
                        bitmap = bytes?.let { decode(it, targetPx) }
                    }
                    if (bitmap == null) {
                        cache.remove(id)
                        bytes = download(id) ?: return@withLock null
                        bitmap = decode(bytes, targetPx) ?: throw IOException("Invalid artwork image")
                    }
                    ensureActive()
                    val encoded = checkNotNull(bytes)
                    cache.put(id, encoded)
                    var persisted = diskBitmap != null
                    if (persist && !persisted) {
                        try {
                            persisted = library.saveCover(id, encoded, replaceInvalid = local.exists())
                        } catch (error: IOException) {
                            diagnostics.log("artwork.persist.failed", error = error)
                        }
                    }
                    ImageResult(checkNotNull(bitmap), persisted)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                diagnostics.log("artwork.failed", error = error)
                null
            }
        }

    private suspend fun download(id: String): ByteArray? = downloads.withPermit {
        val online = connectivity?.let {
            it.getNetworkCapabilities(it.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } == true
        val request = Request.Builder().url(artworkUrl(id)).header("User-Agent", YouTube.USER_AGENT).build()
        if (!online || audioPriority.busy) {
            val cached = request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build()
            val bytes = fetch(cached, cacheOnly = true)
            if (bytes != null || !online) return@withPermit bytes
        }
        audioPriority.awaitArtwork()
        fetch(request, cacheOnly = false)
    }

    private suspend fun fetch(request: Request, cacheOnly: Boolean): ByteArray? =
        client.newCall(request).consume { response ->
            if (cacheOnly && response.code == 504) return@consume null
            val body = response.body
            if (!response.isSuccessful || body == null || body.contentLength() > MAX_BYTES ||
                body.contentType()?.type != "image") throw IOException("Invalid artwork response")
            body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BYTES) throw IOException("Artwork too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        }

    private fun decode(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
        val target = targetPx.coerceIn(128, 1024)
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= target) inSampleSize *= 2
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private companion object { const val MAX_BYTES = 512 * 1024 }
}
