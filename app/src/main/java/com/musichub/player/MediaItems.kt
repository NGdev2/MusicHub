package com.musichub.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musichub.core.Track
import com.musichub.core.isTrackId

private const val DURATION = "durationMs"

fun Track.mediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(Uri.Builder().scheme("musichub").authority("audio").appendPath(id).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(channel)
        .setExtras(Bundle().apply { putLong(DURATION, durationMs) }).build())
    .build()

fun MediaItem.track(): Track? = mediaId.takeIf(::isTrackId)?.let {
    Track(it, mediaMetadata.title?.toString().orEmpty(),
        mediaMetadata.artist?.toString().orEmpty(),
        (mediaMetadata.extras?.getLong(DURATION) ?: 0).coerceAtLeast(0))
}
