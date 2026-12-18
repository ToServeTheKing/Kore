/*
 * Copyright 2026 XBMC Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.xbmc.kore.R
import org.xbmc.kore.data.ConnectionState
import org.xbmc.kore.data.MediaStream
import org.xbmc.kore.data.PlaybackState
import org.xbmc.kore.data.PlayerState
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.jsonrpc.type.PlayerType

fun formatTime(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun Artwork(url: String?, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp)) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = shape,
            modifier = modifier) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop)
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * What's playing, compact, for the top of the remote: the item, its progress and the playback controls.
 * Tapping it opens the full player, with seeking, volume and the queue
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NowPlayingCard(state: PlayerState, viewModel: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val openLabel = stringResource(R.string.open_player)
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (!state.isActive) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(stringResource(R.string.nothing_playing), style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (state.connection) {
                            ConnectionState.CONNECTED -> stringResource(R.string.connected_to, state.hostName)
                            ConnectionState.CONNECTING -> stringResource(R.string.connecting)
                            ConnectionState.ERROR -> stringResource(R.string.not_connected)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Card
        }

        Column(Modifier.clickable(onClickLabel = openLabel, onClick = onOpen).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(state.artUrl, Modifier.size(64.dp), RoundedCornerShape(14.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1,
                         overflow = TextOverflow.Ellipsis)
                    if (state.subtitle.isNotEmpty()) {
                        Text(state.subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                             overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(8.dp))
                val playing = state.playback == PlaybackState.PLAYING
                FilledIconButton(onClick = viewModel::playPause, modifier = Modifier.size(56.dp),
                                 shapes = IconButtonDefaults.shapes()) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                         stringResource(if (playing) R.string.pause else R.string.play), Modifier.size(28.dp))
                }
            }
            if (state.totalSeconds > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTime(state.timeSeconds), style = MaterialTheme.typography.labelMedium,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearWavyProgressIndicator(
                        progress = { state.timeSeconds.toFloat() / state.totalSeconds },
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(formatTime(state.totalSeconds), style = MaterialTheme.typography.labelMedium,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = viewModel::previous) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous)) }
                IconButton(onClick = viewModel::rewind) { Icon(Icons.Rounded.FastRewind, stringResource(R.string.rewind)) }
                IconButton(onClick = viewModel::stop) { Icon(Icons.Rounded.Stop, stringResource(R.string.stop)) }
                IconButton(onClick = viewModel::fastForward) { Icon(Icons.Rounded.FastForward, stringResource(R.string.fast_forward)) }
                IconButton(onClick = viewModel::next) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next)) }
            }
        }
    }
}
/** Previous, rewind, play/pause (emphasized), fast forward and next */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransportControls(state: PlayerState, viewModel: PlayerViewModel, large: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = viewModel::previous) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous))
        }
        IconButton(onClick = viewModel::rewind) {
            Icon(Icons.Rounded.FastRewind, stringResource(R.string.rewind))
        }
        FilledIconButton(
            onClick = viewModel::playPause,
            modifier = if (large) Modifier.size(width = 96.dp, height = 80.dp) else Modifier.size(width = 80.dp, height = 64.dp),
            shapes = IconButtonDefaults.shapes(),
        ) {
            val playing = state.playback == PlaybackState.PLAYING
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                 stringResource(if (playing) R.string.pause else R.string.play),
                 modifier = Modifier.size(if (large) 40.dp else 32.dp))
        }
        IconButton(onClick = viewModel::fastForward) {
            Icon(Icons.Rounded.FastForward, stringResource(R.string.fast_forward))
        }
        IconButton(onClick = viewModel::next) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.next))
        }
    }

}

/** Mute, volume, subtitles and audio stream pickers, and repeat, shuffle and stop */
@Composable
fun VolumeAndOptions(state: PlayerState, viewModel: PlayerViewModel) {
    // Volume and the item's options
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = viewModel::toggleMute) {
            Icon(if (state.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                 stringResource(R.string.volume_mute))
        }
        VolumeSlider(state.volume, viewModel::setVolume, Modifier.weight(1f))
        if (state.subtitles.isNotEmpty()) {
            StreamMenu(Icons.Rounded.Subtitles, stringResource(R.string.subtitles), state.subtitles,
                       current = if (state.subtitlesEnabled) state.currentSubtitle else null,
                       allowOff = true, onSelect = viewModel::setSubtitle)
        }
        if (state.audioStreams.size > 1) {
            StreamMenu(Icons.Rounded.Audiotrack, stringResource(R.string.audiostreams), state.audioStreams,
                       current = state.currentAudioStream, allowOff = false,
                       onSelect = { it?.let(viewModel::setAudioStream) })
        }
        MoreOptionsMenu(state, viewModel)
    }
}

@Composable
fun SeekBar(state: PlayerState, onSeek: (Int) -> Unit) {
    // While dragging, show the dragged position instead of the playing one
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val position = if (dragging) dragValue else state.timeSeconds.toFloat()
    Column {
        Slider(
            value = position.coerceIn(0f, state.totalSeconds.toFloat()),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = { dragging = false; onSeek(dragValue.toInt()) },
            valueRange = 0f..state.totalSeconds.toFloat(),
            enabled = state.canSeek,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position.toInt()), style = MaterialTheme.typography.labelMedium,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatTime(state.totalSeconds), style = MaterialTheme.typography.labelMedium,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VolumeSlider(volume: Int, onVolume: (Int) -> Unit, modifier: Modifier) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    Slider(
        value = if (dragging) dragValue else volume.toFloat(),
        onValueChange = { dragging = true; dragValue = it },
        onValueChangeFinished = { dragging = false; onVolume(dragValue.toInt()) },
        valueRange = 0f..100f,
        modifier = modifier,
    )
}

@Composable
private fun StreamMenu(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
                       streams: List<MediaStream>, current: Int?, allowOff: Boolean, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(icon, label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowOff) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.subtitles_off)) },
                    leadingIcon = { RadioButton(selected = current == null, onClick = null) },
                    onClick = { expanded = false; onSelect(null) },
                )
            }
            streams.forEach { stream ->
                DropdownMenuItem(
                    text = { Text(stream.name) },
                    leadingIcon = { RadioButton(selected = current == stream.index, onClick = null) },
                    onClick = { expanded = false; onSelect(stream.index) },
                )
            }
        }
    }
}

@Composable
private fun MoreOptionsMenu(state: PlayerState, viewModel: PlayerViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.nav_more)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.repeat)) },
                leadingIcon = {
                    Icon(if (state.repeat == PlayerType.Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                         null, tint = if (state.repeat == PlayerType.Repeat.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                                      else MaterialTheme.colorScheme.primary)
                },
                onClick = { viewModel.cycleRepeat() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shuffle)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Shuffle, null,
                         tint = if (state.shuffled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                },
                onClick = { viewModel.toggleShuffle() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.stop)) },
                leadingIcon = { Icon(Icons.Rounded.Stop, null) },
                onClick = { expanded = false; viewModel.stop() },
            )
        }
    }
}

/** Compact player shown above the navigation bar while something plays. Tapping it opens the remote */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MiniPlayer(state: PlayerState, viewModel: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen),
    ) {
        Column {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(state.artUrl, Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                         overflow = TextOverflow.Ellipsis)
                    if (state.subtitle.isNotEmpty()) {
                        Text(state.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                             overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val playing = state.playback == PlaybackState.PLAYING
                FilledIconButton(onClick = viewModel::playPause, shapes = IconButtonDefaults.shapes()) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                         stringResource(if (playing) R.string.pause else R.string.play))
                }
                IconButton(onClick = viewModel::next) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next)) }
            }
            if (state.totalSeconds > 0) {
                LinearWavyProgressIndicator(
                    progress = { state.timeSeconds.toFloat() / state.totalSeconds },
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
        }
    }
}
