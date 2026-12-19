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

import androidx.compose.foundation.shape.CircleShape
import android.os.SystemClock
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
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

/** Play or pause, morphing between the two */
@Composable
fun PlayPauseIcon(playing: Boolean, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            (scaleIn(spring(dampingRatio = 0.55f, stiffness = 600f), initialScale = 0.4f) + fadeIn()) togetherWith
                (scaleOut(targetScale = 0.4f) + fadeOut())
        },
        label = "play pause",
    ) { isPlaying ->
        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
             stringResource(if (isPlaying) R.string.pause else R.string.play), modifier)
    }
}

/**
 * With a sleep timer set, a ring around [content] (the play button) counting down to when playback stops: the
 * time left, or what's left of the playing item
 */
@Composable
fun SleepRing(state: PlayerState, viewModel: PlayerViewModel, shape: androidx.compose.ui.graphics.Shape,
              content: @Composable () -> Unit) {
    val timer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val now by produceState(SystemClock.elapsedRealtime(), timer) {
        while (timer != null) {
            value = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val current = timer
    val remaining = when {
        current == null -> 0f
        current.endOfItem -> if (state.totalSeconds > 0) 1f - state.timeSeconds.toFloat() / state.totalSeconds else 1f
        else -> ((current.endsAt - now).toFloat() / current.totalMillis).coerceIn(0f, 1f)
    }
    val shown by animateFloatAsState(remaining, tween(900), label = "sleep ring")
    val color = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(contentAlignment = Alignment.Center, modifier = Modifier.drawWithContent {
        drawContent()
        if (current != null) {
            val stroke = 3.dp.toPx()
            val inset = -5.dp.toPx()
            val outline = shape.createOutline(size.copy(width = size.width - 2 * inset, height = size.height - 2 * inset),
                                              layoutDirection, this)
            translate(inset, inset) {
                drawOutline(outline, track, style = Stroke(stroke))
                // The remaining part, as a sweep clipped from the outline
                clipPath(Path().apply { addOutline(outline) }.let { path ->
                    val sweep = Path()
                    val w = size.width - 2 * inset
                    val h = size.height - 2 * inset
                    sweep.moveTo(w / 2, h / 2)
                    sweep.arcTo(androidx.compose.ui.geometry.Rect(-w, -h, 2 * w, 2 * h), -90f, 360f * shown, false)
                    sweep.close()
                    sweep
                }) {
                    drawOutline(outline, color, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
    }) { content() }
}

/** The playing item's progress: wavy while playing, calming to a flat line when paused */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerProgress(state: PlayerState, modifier: Modifier = Modifier) {
    val amplitude by animateFloatAsState(if (state.playback == PlaybackState.PLAYING) 1f else 0f,
                                         animationSpec = tween(600), label = "wave")
    LinearWavyProgressIndicator(
        progress = { if (state.totalSeconds > 0) state.timeSeconds.toFloat() / state.totalSeconds else 0f },
        amplitude = { amplitude },
        modifier = modifier,
    )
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
fun NowPlayingCard(state: PlayerState, viewModel: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier,
                   onSwitchHost: () -> Unit = {}) {
    if (state.connection == ConnectionState.ERROR) {
        OfflineBanner(state.hostName, viewModel.canWakeUp, onReconnect = viewModel::startObserving,
                      onWakeUp = viewModel::wakeUp, onSwitch = onSwitchHost, modifier = modifier)
        return
    }
    val openLabel = stringResource(R.string.open_player)
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        // Nothing playing: one slim line, leaving the room to the pad
        if (!state.isActive) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                     modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.nothing_playing) + " · " + when (state.connection) {
                        ConnectionState.CONNECTED -> stringResource(R.string.connected_to, state.hostName)
                        else -> stringResource(R.string.connecting)
                    },
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                SleepRing(state, viewModel, CircleShape) {
                    FilledIconButton(onClick = viewModel::playPause, modifier = Modifier.size(56.dp),
                                     shapes = IconButtonDefaults.shapes()) {
                        PlayPauseIcon(state.playback == PlaybackState.PLAYING, Modifier.size(28.dp))
                    }
                }
            }
            if (state.totalSeconds > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTime(state.timeSeconds), style = MaterialTheme.typography.labelMedium,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PlayerProgress(state, Modifier.weight(1f).padding(horizontal = 12.dp))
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
        SleepRing(state, viewModel, RoundedCornerShape(if (large) 40.dp else 32.dp)) {
            FilledIconButton(
                onClick = viewModel::playPause,
                modifier = if (large) Modifier.size(width = 96.dp, height = 80.dp) else Modifier.size(width = 80.dp, height = 64.dp),
                shapes = IconButtonDefaults.shapes(),
            ) {
                PlayPauseIcon(state.playback == PlaybackState.PLAYING, Modifier.size(if (large) 40.dp else 32.dp))
            }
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

/** Seeking: while dragging, a bubble shows the time to seek to, with a light tick every tenth of the way */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(state: PlayerState, onSeek: (Int) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var lastTenth by remember { mutableStateOf(-1) }
    val view = LocalView.current
    val total = state.totalSeconds.toFloat().coerceAtLeast(1f)
    val position = if (dragging) dragValue else state.timeSeconds.toFloat()
    val interaction = remember { MutableInteractionSource() }
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fraction = (position / total).coerceIn(0f, 1f)
            Slider(
                value = position.coerceIn(0f, total),
                onValueChange = {
                    val tenth = (it / total * 10).toInt()
                    if (dragging && tenth != lastTenth) {
                        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
                                                   else HapticFeedbackConstants.CLOCK_TICK)
                    }
                    lastTenth = tenth
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = { dragging = false; onSeek(dragValue.toInt()) },
                valueRange = 0f..total,
                enabled = state.canSeek,
                interactionSource = interaction,
                modifier = Modifier.padding(top = 36.dp),
            )
            // The time bubble, over the thumb
            androidx.compose.animation.AnimatedVisibility(
                visible = dragging,
                enter = fadeIn() + scaleIn(transformOrigin = TransformOrigin(0.5f, 1f)),
                exit = fadeOut() + scaleOut(transformOrigin = TransformOrigin(0.5f, 1f)),
                modifier = Modifier.offset {
                    val bubbleWidth = 72.dp.roundToPx()
                    val x = (fraction * (maxWidth.toPx() - 20.dp.toPx()) + 10.dp.toPx() - bubbleWidth / 2f)
                        .toInt().coerceIn(0, maxWidth.roundToPx() - bubbleWidth)
                    IntOffset(x, 0)
                },
            ) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.inverseSurface,
                        modifier = Modifier.width(72.dp)) {
                    Text(formatTime(position.toInt()), style = MaterialTheme.typography.labelLarge,
                         textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 6.dp))
                }
            }
        }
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
    var sleepMenu by remember { mutableStateOf(false) }
    val timer by viewModel.sleepTimer.collectAsStateWithLifecycle()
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
                text = { Text(stringResource(R.string.sleep_timer)) },
                leadingIcon = { Icon(Icons.Rounded.Bedtime, null,
                                     tint = if (timer != null) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = { expanded = false; sleepMenu = true },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.stop)) },
                leadingIcon = { Icon(Icons.Rounded.Stop, null) },
                onClick = { expanded = false; viewModel.stop() },
            )
        }
        DropdownMenu(expanded = sleepMenu, onDismissRequest = { sleepMenu = false }) {
            Text(stringResource(R.string.sleep_timer), style = MaterialTheme.typography.titleSmall,
                 modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                DropdownMenuItem(text = { Text(stringResource(R.string.sleep_timer_minutes, minutes)) },
                                 onClick = { sleepMenu = false; viewModel.setSleepTimer(minutes) })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.sleep_timer_end_of_item)) },
                             onClick = { sleepMenu = false; viewModel.setSleepTimer(0) })
            if (timer != null) {
                DropdownMenuItem(text = { Text(stringResource(R.string.sleep_timer_off)) },
                                 onClick = { sleepMenu = false; viewModel.setSleepTimer(null) })
            }
        }
    }
}

/**
 * Compact player shown above the navigation bar while something plays. Tap or swipe up to open the player,
 * swipe sideways to skip
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MiniPlayer(state: PlayerState, viewModel: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val offset = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    // A little bump when something is added to the queue
    val queueSize by viewModel.queue.collectAsStateWithLifecycle()
    val bump = remember { Animatable(1f) }
    var lastSize by remember { mutableStateOf(-1) }
    LaunchedEffect(queueSize.size) {
        if (lastSize >= 0 && queueSize.size > lastSize) {
            bump.snapTo(1.06f)
            bump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 400f))
        }
        lastSize = queueSize.size
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen)
            .pointerInput(Unit) {
                var vertical = 0f
                detectDragGestures(
                    onDragStart = { vertical = 0f },
                    onDragEnd = {
                        scope.launch {
                            val x = offset.value
                            when {
                                vertical < -threshold -> onOpen()
                                x > threshold -> { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM); viewModel.previous() }
                                x < -threshold -> { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM); viewModel.next() }
                            }
                            offset.animateTo(0f, spring(dampingRatio = 0.6f))
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    vertical += drag.y
                    scope.launch { offset.snapTo(offset.value + drag.x * 0.6f) }
                }
            },
    ) {
        Column(Modifier.graphicsLayer {
            scaleX = bump.value
            scaleY = bump.value
            translationX = offset.value
            alpha = 1f - (kotlin.math.abs(offset.value) / (threshold * 3)).coerceIn(0f, 0.5f)
        }) {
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
                FilledIconButton(onClick = viewModel::playPause, shapes = IconButtonDefaults.shapes()) {
                    PlayPauseIcon(state.playback == PlaybackState.PLAYING)
                }
                IconButton(onClick = viewModel::next) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next)) }
            }
            if (state.totalSeconds > 0) {
                PlayerProgress(state, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
        }
    }
}
