package com.musichub.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.musichub.core.artworkUrl
import com.musichub.diagnostics.Diagnostics
import com.musichub.extractor.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class ArtworkStore(private val library: Library, private val diagnostics: Diagnostics) {
    private val client = YouTube.httpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private val cache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    suspend fun load(id: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            mutex.withLock {
                val local = library.coverFile(id)
                var bytes = local.takeIf { it.isFile && it.length() in 1..MAX_BYTES.toLong() }
                    ?.let { runCatching { it.readBytes() }.getOrNull() } ?: cache.get(id)
                var bitmap = bytes?.let(::decode)
                if (bitmap == null) {
                    local.delete()
                    cache.remove(id)
                    bytes = download(id)
                    bitmap = decode(bytes) ?: throw IOException("Invalid artwork image")
                }
                ensureActive()
                val encoded = checkNotNull(bytes)
                cache.put(id, encoded)
                if (!local.isFile && library.localFile(id) != null) {
                    try {
                        library.saveCover(id, encoded)
                    } catch (error: IOException) {
                        diagnostics.log("artwork.persist.failed", error = error)
                    }
                }
                bitmap
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnostics.log("artwork.failed", error = error)
            null
        }
    }

    private fun download(id: String): ByteArray {
        val request = Request.Builder().url(artworkUrl(id)).header("User-Agent", YouTube.USER_AGENT).build()
        return client.newCall(request).execute().use { response ->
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
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = if (maxOf(bounds.outWidth, bounds.outHeight) > 1024) 2 else 1
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private companion object { const val MAX_BYTES = 512 * 1024 }
}
