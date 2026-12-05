package com.musichub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musichub.R
import com.musichub.core.Track
import com.musichub.core.formatBytes
import com.musichub.core.formatTime
import com.musichub.data.SavedTrack

@Composable
fun SearchScreen(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit,
                 state: SearchState, saved: Map<String, SavedTrack>, currentId: String?,
                 enabled: Boolean, onPlay: (List<Track>, Int) -> Unit) {
    val focus = LocalFocusManager.current
    val submit = { focus.clearFocus(); onSearch() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(query, onQuery, Modifier.weight(1f),
            placeholder = { Text("Трек или исполнитель") }, singleLine = true,
            shape = RoundedCornerShape(18.dp), leadingIcon = { HubIcon(R.drawable.ic_search, null) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { onQuery("") }) { HubIcon(R.drawable.ic_close, "Очистить") } }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }))
        FilledIconButton(onClick = submit, enabled = query.isNotBlank(), modifier = Modifier.size(52.dp)) {
            HubIcon(R.drawable.ic_search, "Найти")
        }
    }
    when (state) {
        SearchState.Initial -> EmptyState("Найдите музыку", "Введите название трека или исполнителя.", R.drawable.ic_search)
        SearchState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        SearchState.Offline -> EmptyState("Нет подключения", "Сохранённые треки доступны офлайн.", R.drawable.ic_download, onSearch)
        SearchState.Failed -> EmptyState("Ошибка поиска", "Проверьте соединение и повторите запрос.", R.drawable.ic_search, onSearch)
        is SearchState.Results -> if (state.tracks.isEmpty()) {
            EmptyState("Ничего не найдено", "Попробуйте другой запрос.", R.drawable.ic_search)
        } else TrackList(state.tracks, saved, currentId, enabled, false) { onPlay(state.tracks, it) }
    }
}

@Composable
fun SavedScreen(saved: List<SavedTrack>, currentId: String?, enabled: Boolean, onPlay: (Int) -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Сохранено офлайн", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelLarge)
                Text(saved.size.toString() + " треков", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(formatBytes(saved.sumOf { it.sizeBytes }, total = true),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
    if (saved.isEmpty()) EmptyState("Медиатека пуста", "Сохраните любимую музыку в плеере.", R.drawable.ic_download)
    else TrackList(saved.map { it.track() }, saved.associateBy { it.id }, currentId, enabled, true, onPlay)
}

@Composable
private fun TrackList(tracks: List<Track>, saved: Map<String, SavedTrack>, currentId: String?,
                      enabled: Boolean, showSize: Boolean, onPlay: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            val local = saved[track.id]
            val active = track.id == currentId
            val scheme = MaterialTheme.colorScheme
            val shape = RoundedCornerShape(16.dp)
            Row(Modifier.fillMaxWidth().clip(shape).clickable(enabled = enabled) { onPlay(index) }
                .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(13.dp),
                    color = if (active) scheme.primaryContainer else scheme.surfaceContainer) {
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        HubIcon(if (active) R.drawable.ic_wave else R.drawable.ic_music, null,
                            Modifier.size(24.dp), if (active) scheme.primary else scheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium,
                        color = if (active) scheme.primary else scheme.onSurface)
                    Text(track.channel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    if (!showSize && local != null) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HubIcon(R.drawable.ic_check, null, Modifier.size(14.dp), scheme.primary)
                        Text("Сохранено", color = scheme.primary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatTime(track.durationMs), color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                    if (showSize && local != null) Text(formatBytes(local.sizeBytes),
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
