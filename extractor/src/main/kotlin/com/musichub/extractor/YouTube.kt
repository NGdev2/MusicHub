package com.musichub.extractor

import com.musichub.core.AudioSource
import com.musichub.core.Track
import com.musichub.core.isTrackId
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object YouTube {
    const val USER_AGENT = "Mozilla/5.0"
    private const val CACHE_NS = 180_000_000_000L
    private data class Cached(val source: AudioSource, val at: Long)
    private val sources = ConcurrentHashMap<String, Cached>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    init { NewPipe.init(HttpDownloader(client)) }

    fun search(query: String): List<Track> {
        if (query.isBlank()) return emptyList()
        val extractor = ServiceList.YouTube.getSearchExtractor(query.trim(), listOf("videos"), "")
        val items = try {
            SearchInfo.getInfo(extractor).relatedItems
        } catch (_: SearchExtractor.NothingFoundException) {
            return emptyList()
        }
        return items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
            val id = runCatching { ServiceList.YouTube.streamLHFactory.getId(item.url) }.getOrNull()
            if (id == null || !isTrackId(id) || item.duration <= 0) null
            else Track(id, item.name.orEmpty(), item.uploaderName.orEmpty(), item.duration * 1000)
        }.distinctBy { it.id }
    }

    fun audio(id: String): AudioSource {
        require(isTrackId(id))
        if (sources.size > 64) sources.clear()
        return requireNotNull(sources.compute(id) { _, previous ->
            previous?.takeIf { System.nanoTime() - it.at < CACHE_NS }
                ?: Cached(resolve(id), System.nanoTime())
        }).source
    }

    fun invalidate(id: String) { sources.remove(id) }

    private fun resolve(id: String): AudioSource {
        val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=" + id)
        extractor.fetchPage()
        val stream = extractor.audioStreams.asSequence()
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.startsWith("https://") }
            .maxByOrNull { it.averageBitrate }
            ?: throw IOException("No direct audio stream available")
        val size = stream.content.substringAfter('?', "").split('&')
            .firstOrNull { it.startsWith("clen=") }?.substringAfter('=')?.toLongOrNull()
        return AudioSource(stream.content, size, stream.averageBitrate)
    }

    private class HttpDownloader(private val client: OkHttpClient) : Downloader() {
        override fun execute(request: Request): Response {
            val method = request.httpMethod()
            val body = if (method == "GET" || method == "HEAD") null else
                request.dataToSend()?.toRequestBody()
                    ?: if (method in setOf("POST", "PUT", "PATCH")) ByteArray(0).toRequestBody() else null
            val builder = okhttp3.Request.Builder().url(request.url()).method(method, body)
                .header("User-Agent", USER_AGENT)
            request.headers().forEach { (name, values) ->
                builder.removeHeader(name)
                values.forEach { builder.addHeader(name, it) }
            }
            return client.newCall(builder.build()).execute().use {
                Response(it.code, it.message, it.headers.toMultimap(),
                    it.body?.string().orEmpty(), it.request.url.toString())
            }
        }
    }
}
