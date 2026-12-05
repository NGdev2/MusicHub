package com.musichub.extractor

import org.schabi.newpipe.extractor.services.youtube.ItagItem
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AudioSelectionTest {
    private fun stream(
        url: String, bitrate: Int, delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
        isUrl: Boolean = true, size: Long = -1
    ): AudioStream = AudioStream.Builder()
        .setId(bitrate.toString())
        .setContent(url, isUrl)
        .setMediaFormat(org.schabi.newpipe.extractor.MediaFormat.M4A)
        .setDeliveryMethod(delivery)
        .setAverageBitrate(bitrate)
        .setItagItem(ItagItem.getItag(140).apply { contentLength = size })
        .build()

    @Test fun choosesHighestDirectAudioBitrate() {
        val chosen = selectDirectAudio(listOf(
            stream("https://audio.example.test/low", 64),
            stream("https://audio.example.test/high?clen=999", 128, size = 42),
            stream("https://audio.example.test/dash", 320, DeliveryMethod.DASH),
            stream("https://audio.example.test/manifest", 320, isUrl = false),
            stream("http://audio.example.test/cleartext", 320)
        ))
        assertEquals("https://audio.example.test/high?clen=999", chosen?.url)
        assertEquals(42L, chosen?.sizeBytes)
        assertEquals(128, chosen?.bitrateKbps)
    }

    @Test fun noDirectAudioReturnsNull() {
        assertNull(selectDirectAudio(emptyList()))
        assertNull(selectDirectAudio(listOf(stream("https://audio.example.test/dash", 128, DeliveryMethod.DASH))))
    }
}
