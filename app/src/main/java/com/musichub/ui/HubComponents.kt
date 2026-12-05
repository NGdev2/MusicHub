package com.musichub.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.musichub.R
import com.musichub.core.Track
import com.musichub.musicHub

@Composable
fun HubIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier,
            tint: Color = LocalContentColor.current) {
    Icon(painterResource(icon), description, modifier, tint)
}

@Composable
fun Artwork(track: Track, saved: Boolean, modifier: Modifier = Modifier,
            corner: androidx.compose.ui.unit.Dp = 22.dp, large: Boolean = true) {
    val store = LocalContext.current.musicHub.artwork
    val bitmap by produceState<Bitmap?>(null, track.id, saved) {
        value = null
        value = store.load(track.id)
    }
    val scheme = MaterialTheme.colorScheme
    val image = bitmap
    Box(modifier.clip(RoundedCornerShape(corner)).background(
        Brush.linearGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerHigh))),
        contentAlignment = Alignment.Center) {
        if (image != null) Image(image.asImageBitmap(), "Обложка трека", Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
        else HubIcon(R.drawable.ic_wave, null, Modifier.size(if (large) 64.dp else 24.dp),
            tint = scheme.onPrimaryContainer)
    }
}

@Composable
fun EmptyState(title: String, description: String, @DrawableRes icon: Int,
               retry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                    HubIcon(icon, null, Modifier.size(36.dp), MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            retry?.let { OutlinedButton(onClick = it) { Text("Повторить") } }
        }
    }
}

@Composable
fun rememberNotificationPermission(): () -> Unit {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
