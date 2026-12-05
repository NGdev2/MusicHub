package com.musichub.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AudioTransferTest {
    private val data = ByteArray(150_000) { (it % 251).toByte() }

    @Test fun exactTransfer() = runBlocking {
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        assertEquals(150_000L, copyAudio(ByteArrayInputStream(data), output, 150_000,
            onProgress = { progress += it }))
        assertContentEquals(data, output.toByteArray())
        assertEquals(listOf(65_536L, 131_072L, 150_000L), progress)
        assertEquals(150_000L, copyAudio(ByteArrayInputStream(data), ByteArrayOutputStream(), null))
    }

    @Test fun progress() {
        assertNull(transferPercent(1, null))
        assertEquals(0, transferPercent(-10, 100))
        assertEquals(50, transferPercent(50, 100))
        assertEquals(99, transferPercent(100, 100))
        assertEquals(99, transferPercent(200, 100))
    }

    @Test fun rejectsInvalidLengths() = runBlocking {
        for (expected in listOf(149_999L, 150_001L)) {
            assertFailsWith<IOException> {
                copyAudio(ByteArrayInputStream(data), ByteArrayOutputStream(), expected)
            }
        }
        assertFailsWith<IOException> {
            copyAudio(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), null)
        }
        Unit
    }

    @Test fun cancellation() = runBlocking {
        var reads = 0
        assertFailsWith<CancellationException> {
            copyAudio(ByteArrayInputStream(data), ByteArrayOutputStream(), null,
                checkCancellation = { if (++reads > 1) throw CancellationException() })
        }
        Unit
    }
}
