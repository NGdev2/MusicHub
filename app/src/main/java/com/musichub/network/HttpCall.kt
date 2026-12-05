package com.musichub.network

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Response

/** Cancels the underlying socket even if a blocking body read is in progress. */
internal suspend fun <T> Call.consume(block: suspend (Response) -> T): T = coroutineScope {
    val cancellation = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            this@consume.cancel()
        }
    }
    try {
        execute().use { block(it) }
    } finally {
        cancellation.cancel()
    }
}
