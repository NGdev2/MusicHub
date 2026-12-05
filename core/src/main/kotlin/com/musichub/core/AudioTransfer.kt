package com.musichub.core

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

fun transferPercent(copied: Long, expected: Long?): Int? = expected
    ?.takeIf { it > 0 }
    ?.let { (copied.coerceAtLeast(0).toDouble() / it * 100).toInt().coerceIn(0, 99) }

suspend fun copyAudio(
    input: InputStream,
    output: OutputStream,
    expectedBytes: Long?,
    checkCancellation: () -> Unit = {},
    onProgress: suspend (Long) -> Unit = {}
): Long {
    val expected = expectedBytes?.takeIf { it > 0 }
    val buffer = ByteArray(64 * 1024)
    var copied = 0L
    while (true) {
        checkCancellation()
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        copied += count
        if (expected != null && copied > expected) throw IOException("Unexpected audio length")
        output.write(buffer, 0, count)
        onProgress(copied)
    }
    if (copied == 0L || (expected != null && copied != expected)) throw IOException("Incomplete audio")
    return copied
}
