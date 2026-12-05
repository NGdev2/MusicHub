package com.musichub

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.musichub.player.PlaybackService
import com.musichub.ui.MusicHubScreen

class MainActivity : ComponentActivity() {
    private lateinit var future: ListenableFuture<MediaController>
    private var controller by mutableStateOf<MediaController?>(null)
    private var connectionFailed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            try {
                controller = future.get()
            } catch (error: Exception) {
                connectionFailed = true
            }
        }, ContextCompat.getMainExecutor(this))
        setContent {
            MusicHubScreen(controller, connectionFailed, viewModel())
        }
    }

    override fun onDestroy() {
        MediaController.releaseFuture(future)
        super.onDestroy()
    }
}
