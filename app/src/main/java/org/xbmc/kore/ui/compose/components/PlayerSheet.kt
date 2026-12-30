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

import org.xbmc.kore.ui.compose.library.rememberInProgress
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.zIndex
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
fun PlayerSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit, idleActions: IdleActions,
                snackbarHostState: androidx.compose.material3.SnackbarHostState? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(PlayerPage.NOW_PLAYING) }

    // Colors from the artwork: a tinted background, and its color for the controls
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val art = rememberArtColor(state.artUrl)
    val container by animateColorAsState(art?.let { lerp(scheme.surfaceContainerLow, it, if (dark) 0.22f else 0.14f) }
                                             ?: scheme.surfaceContainerLow, tween(700), label = "sheet color")
    val accent by animateColorAsState(art?.let { lerp(it, if (dark) Color.White else Color.Black, if (dark) 0.35f else 0.3f) }
                                          ?: scheme.primary, tween(700), label = "accent")
    val tinted = scheme.copy(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.5f) Color.Black else Color.White,
        secondaryContainer = if (art != null) lerp(scheme.secondaryContainer, accent, 0.25f) else scheme.secondaryContainer,
        surfaceContainer = if (art != null) lerp(scheme.surfaceContainer, accent, 0.08f) else scheme.surfaceContainer,
    )

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // How far the sheet is pulled down from where it rests, 0 to 1, to shrink the artwork as it goes
    val restingOffset = remember { floatArrayOf(Float.MAX_VALUE) }
    val windowHeight = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    val pull: () -> Float = {
        val offset = runCatching { sheetState.requireOffset() }.getOrDefault(0f)
        if (sheetState.targetValue == SheetValue.Expanded && !sheetState.isAnimationRunning) {
            restingOffset[0] = minOf(restingOffset[0], offset)
        }
        if (restingOffset[0] == Float.MAX_VALUE) 0f
        else ((offset - restingOffset[0]) / (windowHeight * 0.5f)).coerceIn(0f, 1f)
    }

    MaterialTheme(colorScheme = tinted) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = container,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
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
                    PlayerPage.NOW_PLAYING -> NowPlayingPage(state, viewModel, idleActions, pull)
                    PlayerPage.UP_NEXT -> QueuePage(state, queue, viewModel)
                }
            }
        }
        // The sheet covers the app's own messages: show them here too, Undo included
        if (snackbarHostState != null) {
            androidx.compose.material3.SnackbarHost(snackbarHostState,
                                                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                                                        .padding(bottom = 8.dp))
        }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingPage(state: PlayerState, viewModel: PlayerViewModel, idleActions: IdleActions, pull: () -> Float) {
    // Kodi stops briefly between items: only say nothing plays once that's settled
    if (!state.isActive) {
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(1200)
            settled = true
        }
        val inProgress = rememberInProgress(viewModel)
        if (settled) IdlePage(inProgress.firstOrNull(), viewModel, idleActions)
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
                modifier = Modifier.fillMaxWidth().aspectRatio(if (isVideo) 16f / 9f else 1f).graphicsLayer {
                    // Shrinks toward the mini player as the sheet is pulled down
                    val f = pull()
                    scaleX = 1f - 0.4f * f
                    scaleY = 1f - 0.4f * f
                    transformOrigin = TransformOrigin(0f, 1f)
                    alpha = 1f - 0.4f * f
                },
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
            if (isVideo) {
                Spacer(Modifier.height(16.dp))
                SpeedPicker(state, viewModel)
            }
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
    val view = LocalView.current
    fun keyOf(item: QueueItem) = "${item.position}:${item.title}"
    // While dragging, the order shown is local; dropping sends the move to the media center
    var items by remember(queue) { mutableStateOf(queue) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragStart by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    fun endDrag() {
        val to = items.indexOfFirst { keyOf(it) == dragKey }
        if (dragStart >= 0 && to >= 0 && to != dragStart) viewModel.moveQueueItem(dragStart, to)
        dragKey = null
        dragOffset = 0f
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        itemsIndexed(items, key = { _, it -> keyOf(it) }) { index, item ->
            val key = keyOf(item)
            val dragging = key == dragKey
            val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "lift")
            val playing = item.position == state.queuePosition
            val handle = Modifier.pointerInput(key) {
                detectDragGestures(
                    onDragStart = {
                        dragKey = key
                        dragStart = items.indexOfFirst { keyOf(it) == key }
                        dragOffset = 0f
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    },
                    onDragEnd = { endDrag() },
                    onDragCancel = { endDrag() },
                ) { change, amount ->
                    change.consume()
                    dragOffset += amount.y
                    val visible = listState.layoutInfo.visibleItemsInfo
                    val current = visible.firstOrNull { it.key == dragKey } ?: return@detectDragGestures
                    val center = current.offset + current.size / 2 + dragOffset
                    val target = visible.firstOrNull {
                        it.key != dragKey && center.toInt() in it.offset..(it.offset + it.size)
                    } ?: return@detectDragGestures
                    val from = items.indexOfFirst { keyOf(it) == dragKey }
                    val to = items.indexOfFirst { keyOf(it) == target.key }
                    if (from < 0 || to < 0) return@detectDragGestures
                    items = items.toMutableList().apply { add(to, removeAt(from)) }
                    dragOffset += current.offset - target.offset
                    view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
                                               else HapticFeedbackConstants.CLOCK_TICK)
                }
            }
            Box(Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .then(if (dragging) Modifier else Modifier.animateItem())
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        scaleX = 1f + 0.03f * lift
                        scaleY = 1f + 0.03f * lift
                        shadowElevation = 12.dp.toPx() * lift
                        shape = groupItemShape(index, items.size)
                        clip = lift > 0f
                    }) {
                QueueRow(
                    item = item,
                    playing = playing,
                    // Items already played are dimmed
                    played = state.queuePosition >= 0 && item.position < state.queuePosition,
                    shape = groupItemShape(index, items.size),
                    onPlay = { viewModel.playQueueItem(item.position) },
                    // Kodi can't remove the playing item
                    onRemove = if (playing) null else ({ viewModel.removeQueueItem(item.position) }),
                    dragHandle = handle,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueRow(item: QueueItem, playing: Boolean, played: Boolean, shape: RoundedCornerShape,
                     onPlay: () -> Unit, onRemove: (() -> Unit)?, dragHandle: Modifier = Modifier) {
    val removeLabel = stringResource(R.string.remove)
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onRemove?.invoke()
            // The list keeps this row's state under its key: if Undo brings the item back, it must not come back
            // swiped away, which would remove it again
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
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
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (playing) Icon(Icons.Rounded.GraphicEq, stringResource(R.string.now_playing),
                                      tint = MaterialTheme.colorScheme.primary)
                    Box(dragHandle.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.DragHandle, stringResource(R.string.reorder),
                             tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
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
