package com.musichub.ui

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.work.WorkInfo
import com.musichub.core.Track
import com.musichub.core.formatBytes
import com.musichub.core.formatTime
import com.musichub.data.SavedTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private enum class Tab(val title: String, val symbol: String) {
    SEARCH("Поиск", "⌕"), PLAYER("Плеер", "♫"), SAVED("Сохранённые", "↓")
}

@Composable
fun MusicHubScreen(controller: MediaController?, connectionFailed: Boolean, model: MusicViewModel) {
    val saved by model.saved.collectAsStateWithLifecycle(initialValue = emptyList())
    val search by model.search.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(Tab.SEARCH) }
    var query by rememberSaveable { mutableStateOf("") }
    var playback by remember(controller) { mutableStateOf(PlaybackUi()) }
    val savedById = remember(saved) { saved.associateBy { it.id } }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(controller, lifecycleOwner) {
        if (controller == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    playback = controller.snapshot()
                }
            }
            controller.addListener(listener)
            try {
                playback = controller.snapshot()
                while (isActive) {
                    if (controller.isPlaying) playback = controller.snapshot()
                    delay(250)
                }
            } finally {
                controller.removeListener(listener)
            }
        }
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            model.clearMessage()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    if (tab != Tab.PLAYER && playback.track != null && controller != null) {
                        MiniPlayer(playback, { tab = Tab.PLAYER }, controller::togglePlayback) {
                            controller.seekToNextMediaItem()
                        }
                    }
                    NavigationBar {
                        Tab.entries.forEach { entry ->
                            NavigationBarItem(
                                selected = tab == entry, onClick = { tab = entry },
                                icon = { Text(entry.symbol) }, label = { Text(entry.title) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (connectionFailed) Text("Ошибка подключения к плееру", Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error)
                when (tab) {
                    Tab.SEARCH -> SearchScreen(query, { query = it }, { model.search(query) }, search,
                        savedById, controller != null) { queue, index ->
                        controller?.playQueue(queue, index)
                    }
                    Tab.PLAYER -> PlayerScreen(playback, controller, savedById, model)
                    Tab.SAVED -> SavedScreen(saved, controller != null) { index ->
                        controller?.playQueue(saved.map { it.track() }, index)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(
    query: String, onQuery: (String) -> Unit, onSearch: () -> Unit, state: SearchState,
    saved: Map<String, SavedTrack>, enabled: Boolean, onPlay: (List<Track>, Int) -> Unit
) {
    val focus = LocalFocusManager.current
    val submit = { focus.clearFocus(); onSearch() }
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = query, onValueChange = onQuery, modifier = Modifier.weight(1f),
            label = { Text("Поиск на YouTube") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }))
        Spacer(Modifier.width(8.dp))
        Button(onClick = submit, enabled = query.isNotBlank()) { Text("Найти") }
    }
    when (state) {
        SearchState.Initial -> Empty("Введите название трека")
        SearchState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        SearchState.Offline -> Empty("Нет сети", onSearch)
        SearchState.Failed -> Empty("Ошибка поиска", onSearch)
        is SearchState.Results -> if (state.tracks.isEmpty()) Empty("Ничего не найдено") else {
            TrackList(state.tracks, saved, enabled, false) { onPlay(state.tracks, it) }
        }
    }
}

@Composable
private fun SavedScreen(saved: List<SavedTrack>, enabled: Boolean, onPlay: (Int) -> Unit) {
    Text(
        "Треков: " + saved.size + "  ·  " + formatBytes(saved.sumOf { it.sizeBytes }, total = true),
        Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium
    )
    if (saved.isEmpty()) Empty("Нет сохранённых треков")
    else TrackList(saved.map { it.track() }, saved.associateBy { it.id }, enabled, true, onPlay)
}

@Composable
private fun TrackList(
    tracks: List<Track>, saved: Map<String, SavedTrack>, enabled: Boolean,
    showSize: Boolean, onPlay: (Int) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            val local = saved[track.id]
            ListItem(
                headlineContent = { Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(track.channel + if (!showSize && local != null) " · сохранено" else "",
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingContent = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatTime(track.durationMs))
                        if (showSize && local != null) Text(formatBytes(local.sizeBytes),
                            style = MaterialTheme.typography.bodySmall)
                    }
                },
                modifier = Modifier.clickable(enabled = enabled) { onPlay(index) }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun MiniPlayer(state: PlaybackUi, open: () -> Unit, toggle: () -> Unit, next: () -> Unit) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(state.track?.title.orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = toggle) { Text(if (state.playing) "Пауза" else "Play") }
        TextButton(onClick = next, enabled = state.next) { Text("Далее") }
    }
}

@Composable
private fun PlayerScreen(
    state: PlaybackUi, controller: MediaController?, saved: Map<String, SavedTrack>, model: MusicViewModel
) {
    val track = state.track
    if (track == null || controller == null) {
        Empty("Выберите трек")
        return
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(track.title, style = MaterialTheme.typography.headlineSmall, maxLines = 4,
            overflow = TextOverflow.Ellipsis)
        Text(track.channel, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        var dragging by remember(track.id) { mutableStateOf<Float?>(null) }
        val fraction = dragging ?: if (state.duration > 0) state.position.toFloat() / state.duration else 0f
        Slider(value = fraction.coerceIn(0f, 1f), enabled = state.duration > 0,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { controller.seekTo((it * state.duration).toLong()) }
                dragging = null
            })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(dragging?.let { (it * state.duration).toLong() } ?: state.position))
            Text(formatTime(state.duration))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { controller.seekToPreviousMediaItem() }, enabled = state.previous) { Text("Пред.") }
            Button(onClick = controller::togglePlayback) { Text(if (state.playing) "Пауза" else "Play") }
            TextButton(onClick = { controller.seekToNextMediaItem() }, enabled = state.next) { Text("След.") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { controller.repeatMode = (state.repeat + 1) % 3 }) {
                Text("Повтор: " + when (state.repeat) {
                    Player.REPEAT_MODE_ONE -> "один"
                    Player.REPEAT_MODE_ALL -> "все"
                    else -> "выкл"
                })
            }
            TextButton(onClick = { controller.shuffleModeEnabled = !state.shuffle }) {
                Text(if (state.shuffle) "Микс: вкл" else "Микс: выкл")
            }
        }
        if (state.buffering) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.error) Text("Не удалось воспроизвести трек. Нажмите Play для повтора.",
            color = MaterialTheme.colorScheme.error)
        SaveButton(track, saved[track.id], model)
    }
}

@Composable
private fun SaveButton(track: Track, saved: SavedTrack?, model: MusicViewModel) {
    val work by remember(track.id) { model.observeDownload(track.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val active = work.firstOrNull { !it.state.isFinished }
    val failed = work.any { it.state == WorkInfo.State.FAILED } && active == null && saved == null
    var estimate by remember(track.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(track.id, saved == null) {
        if (saved == null) estimate = model.estimatedBytes(track)
    }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val save: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        model.save(track)
    }
    when {
        saved != null -> Button(onClick = { model.remove(track.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("Удалить · " + formatBytes(saved.sizeBytes))
        }
        active != null -> {
            val percent = active.progress.getInt("percent", -1)
            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text(if (percent >= 0) "Сохранение · " + percent + "%" else "Ожидание / загрузка…")
            }
            if (percent >= 0) LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        failed -> {
            Text("Не удалось сохранить трек", color = MaterialTheme.colorScheme.error)
            Button(onClick = save, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
        }
        else -> Button(onClick = save, modifier = Modifier.fillMaxWidth()) {
            Text(estimate?.let { "Сохранить · ~" + formatBytes(it) } ?: "Сохранить")
        }
    }
}

@Composable
private fun Empty(message: String, retry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message)
            retry?.let { TextButton(onClick = it) { Text("Повторить") } }
        }
    }
}
