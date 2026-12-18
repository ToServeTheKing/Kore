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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import org.xbmc.kore.R
import org.xbmc.kore.data.PlayerState
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.QueueItem
import org.xbmc.kore.jsonrpc.type.PlayerType

private enum class PlayerPage { NOW_PLAYING, UP_NEXT }

/**
 * The full player: the playing item with all its controls, and the queue. Opened from the mini player and from
 * the now playing card on the remote
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(PlayerPage.NOW_PLAYING) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f), horizontalAlignment = Alignment.CenterHorizontally) {
            SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 24.dp).widthIn(max = 480.dp).fillMaxWidth()) {
                PlayerPage.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = page == entry,
                        onClick = { page = entry },
                        shape = SegmentedButtonDefaults.itemShape(index, PlayerPage.entries.size),
                        label = {
                            Text(when (entry) {
                                PlayerPage.NOW_PLAYING -> stringResource(R.string.now_playing)
                                PlayerPage.UP_NEXT -> stringResource(R.string.up_next) +
                                                      if (queue.size > 1) " · ${queue.size}" else ""
                            })
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            AnimatedContent(targetState = page, transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "player page", modifier = Modifier.weight(1f)) { shown ->
                when (shown) {
                    PlayerPage.NOW_PLAYING -> NowPlayingPage(state, viewModel)
                    PlayerPage.UP_NEXT -> QueuePage(state, queue, viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingPage(state: PlayerState, viewModel: PlayerViewModel) {
    // Kodi can stop briefly between items, so the sheet stays open and says so
    if (!state.isActive) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.nothing_playing), style = MaterialTheme.typography.titleMedium,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val isVideo = state.playerType == PlayerType.GetActivePlayersReturnType.VIDEO
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Video shows its wide fanart, music its square cover
            Artwork(
                url = if (isVideo) state.fanartUrl ?: state.artUrl else state.artUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(if (isVideo) 16f / 9f else 1f),
                shape = RoundedCornerShape(28.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(state.title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center,
                 maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (state.subtitle.isNotEmpty()) {
                Text(state.subtitle, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                     color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                     modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(16.dp))
            if (state.totalSeconds > 0) SeekBar(state, onSeek = viewModel::seekTo)
            Spacer(Modifier.height(8.dp))
            TransportControls(state, viewModel, large = true)
            Spacer(Modifier.height(16.dp))
            VolumeAndOptions(state, viewModel)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun QueuePage(state: PlayerState, queue: List<QueueItem>, viewModel: PlayerViewModel) {
    if (queue.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
               verticalArrangement = Arrangement.Center) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(48.dp),
                 tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.playlist_empty), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.playlist_empty_description), style = MaterialTheme.typography.bodyMedium,
                 color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }

    // Start with the playing item in view
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.queuePosition - 1).coerceAtLeast(0))
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        itemsIndexed(queue, key = { _, it -> "${it.position}:${it.title}" }) { index, item ->
            val playing = item.position == state.queuePosition
            QueueRow(
                item = item,
                playing = playing,
                // Items already played are dimmed
                played = state.queuePosition >= 0 && item.position < state.queuePosition,
                shape = groupItemShape(index, queue.size),
                onPlay = { viewModel.playQueueItem(item.position) },
                // Kodi can't remove the playing item
                onRemove = if (playing) null else ({ viewModel.removeQueueItem(item.position) }),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueRow(item: QueueItem, playing: Boolean, played: Boolean, shape: RoundedCornerShape,
                     onPlay: () -> Unit, onRemove: (() -> Unit)?) {
    val removeLabel = stringResource(R.string.remove)
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onRemove?.invoke()
    }
    val alpha by animateFloatAsState(if (played) 0.6f else 1f, label = "played")

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = onRemove != null,
        backgroundContent = {
            Box(Modifier.fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Rounded.Delete, contentDescription = null,
                     tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
        modifier = Modifier.semantics {
            if (onRemove != null) customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true })
        },
    ) {
        ListItem(
            headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (item.subtitle.isNotEmpty() || item.durationSeconds > 0) {
                {
                    Text(listOfNotNull(item.subtitle.takeIf { it.isNotEmpty() },
                                       item.durationSeconds.takeIf { it > 0 }?.let(::formatTime))
                             .joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else null,
            leadingContent = { Artwork(item.artUrl, Modifier.size(56.dp), RoundedCornerShape(12.dp)) },
            trailingContent = if (playing) {
                { Icon(Icons.Rounded.GraphicEq, stringResource(R.string.now_playing),
                       tint = MaterialTheme.colorScheme.primary) }
            } else null,
            colors = ListItemDefaults.colors(
                containerColor = if (playing) MaterialTheme.colorScheme.secondaryContainer
                                 else MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.clip(shape).clickable(onClick = onPlay).alpha(alpha),
        )
    }
}

/** Rounded ends for a group of rows, with small gaps between them (expressive list style) */
fun groupItemShape(index: Int, size: Int): RoundedCornerShape {
    val outer = 24.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == size - 1) outer else inner, bottomEnd = if (index == size - 1) outer else inner,
    )
}
