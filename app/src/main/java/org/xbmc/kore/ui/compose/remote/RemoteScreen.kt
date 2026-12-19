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
package org.xbmc.kore.ui.compose.remote

import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.stateDescription
import org.xbmc.kore.data.ConnectionState
import org.xbmc.kore.ui.compose.library.ContinueWatching
import org.xbmc.kore.ui.compose.library.rememberInProgress
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.annotation.StringRes
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.PreferenceManager
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.xbmc.kore.R
import org.xbmc.kore.Settings
import org.xbmc.kore.data.InputRequest
import org.xbmc.kore.data.KodiWindow
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.RemoteKey
import org.xbmc.kore.ui.compose.components.HostChip
import org.xbmc.kore.ui.compose.components.HostSwitcherSheet
import org.xbmc.kore.ui.compose.components.NowPlayingCard
import org.xbmc.kore.ui.compose.components.SendTextDialog

/**
 * The remote: what's playing, the D-pad and the keys, all on one screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteScreen(viewModel: PlayerViewModel, onOpenPlayer: () -> Unit, onOpenMovie: (Int) -> Unit = {},
                 onOpenEpisode: (Int, Int) -> Unit = { _, _ -> }) {
    // Only what the remote shows: the playing time ticks every second, and only the card needs it
    val state by remember(viewModel) {
        viewModel.state.map { RemoteShell(it.hostName, it.connection, it.isActive, it.fanartUrl, it.volume, it.muted) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(viewModel.state.value.let {
        RemoteShell(it.hostName, it.connection, it.isActive, it.fanartUrl, it.volume, it.muted)
    })
    var showHosts by remember { mutableStateOf(false) }
    var showOpenOnTv by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf<InputRequest?>(null) }
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var swipe by remember { mutableStateOf(prefs.getBoolean(KEY_PREF_SWIPE_PAD, false)) }

    LaunchedEffect(viewModel) {
        viewModel.inputRequests.collect { textInput = it }
    }

    // Opaque, so the tab it replaces never shows through while switching
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // The playing item's fanart, faintly behind everything
        if (state.isActive && state.fanartUrl != null) {
            AsyncImage(
                model = state.fanartUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.18f)
            )
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface))))
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            topBar = {
                TopAppBar(
                    title = {
                        HostChip(state.hostName, state.connection, onClick = { showHosts = true },
                                 onLongClick = { viewModel.switchToNextHost() })
                    },
                    actions = {
                        // Buttons or swipe pad
                        IconButton(onClick = {
                            swipe = !swipe
                            prefs.edit().putBoolean(KEY_PREF_SWIPE_PAD, swipe).apply()
                        }) {
                            AnimatedContent(swipe, label = "pad mode") { isSwipe ->
                                Icon(if (isSwipe) Icons.Rounded.Gamepad else Icons.Rounded.Swipe,
                                     stringResource(if (isSwipe) R.string.remote_buttons_mode else R.string.remote_swipe_mode))
                            }
                        }
                        IconButton(onClick = { showOpenOnTv = true }) {
                            Icon(Icons.Rounded.Apps, contentDescription = stringResource(R.string.open_on_tv))
                        }
                        IconButton(onClick = { textInput = InputRequest("", "") }) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = stringResource(R.string.keyboard))
                        }
                        PowerMenu(viewModel)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            val pad: @Composable (Modifier) -> Unit = { modifier ->
              Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(swipe, Modifier.weight(1f).fillMaxWidth(), label = "pad", transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.92f))
                }) { isSwipe ->
                    if (isSwipe) {
                        val haptics = rememberRemoteHaptics()
                        Touchpad(Modifier.fillMaxSize().padding(vertical = 12.dp)) { action ->
                            val handled = when (action) {
                                RemoteAction.LEFT -> { viewModel.press(RemoteKey.LEFT); true }
                                RemoteAction.RIGHT -> { viewModel.press(RemoteKey.RIGHT); true }
                                RemoteAction.UP -> { viewModel.press(RemoteKey.UP); true }
                                RemoteAction.DOWN -> { viewModel.press(RemoteKey.DOWN); true }
                                RemoteAction.SELECT -> { viewModel.press(RemoteKey.SELECT); true }
                                RemoteAction.CONTEXT -> { viewModel.press(RemoteKey.CONTEXT_MENU); true }
                                RemoteAction.SEEK_BACK -> viewModel.seekStep(false)
                                RemoteAction.SEEK_FORWARD -> viewModel.seekStep(true)
                            }
                            if (handled) haptics(action != RemoteAction.SELECT && action != RemoteAction.CONTEXT)
                            handled
                        }
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 12.dp),
                                           contentAlignment = Alignment.Center) {
                            DPad(size = minOf(maxWidth, maxHeight, 340.dp), onKey = viewModel::press)
                        }
                    }
                }
                VolumeBar(state.volume, state.muted, viewModel::setVolume, viewModel::toggleMute,
                          Modifier.fillMaxWidth().padding(bottom = 12.dp))
              }
            }
            val card: @Composable () -> Unit = {
                RemoteCard(viewModel, onOpen = onOpenPlayer, onSwitchHost = { showHosts = true })
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                if (maxWidth > maxHeight && maxWidth >= 600.dp) {
                    // Landscape and tablets: what's playing and the keys beside the pad
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween,
                               horizontalAlignment = Alignment.CenterHorizontally) {
                            card()
                            Box(Modifier.widthIn(max = 560.dp)) { KeyRow(onKey = viewModel::press) }
                        }
                        pad(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    // Everything fits on one screen: the pad takes the space left by the card and the keys
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        card()
                        // Nothing playing: something to start, right from the remote
                        if (!state.isActive && state.connection == ConnectionState.CONNECTED) {
                            val inProgress = rememberInProgress(viewModel)
                            Column(Modifier.layout { measurable, constraints ->
                                // Reach the screen's edges
                                val extra = 32.dp.roundToPx()
                                val placeable = measurable.measure(constraints.copy(
                                    minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
                                layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
                            }) {
                                ContinueWatching(inProgress, viewModel, onOpenMovie, onOpenEpisode, compact = true)
                            }
                        }
                        pad(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth())
                        Box(Modifier.widthIn(max = 560.dp)) { KeyRow(onKey = viewModel::press) }
                    }
                }
            }
        }
    }

    if (showHosts) {
        HostSwitcherSheet(onDismiss = { showHosts = false }, onSwitched = { viewModel.startObserving() },
                          status = viewModel::hostStatus)
    }
    if (showOpenOnTv) {
        OpenOnTvSheet(onDismiss = { showOpenOnTv = false }, onOpen = {
            viewModel.openOnTv(it)
            showOpenOnTv = false
        })
    }
    textInput?.let { request ->
        SendTextDialog(
            title = request.title.ifEmpty { stringResource(R.string.send_text) },
            initialValue = request.value,
            send = viewModel::sendTextConfirmed,
            onDismiss = { textInput = null },
        )
    }
}

/** What the remote's layout depends on, without the playing time */
private data class RemoteShell(val hostName: String, val connection: ConnectionState, val isActive: Boolean,
                               val fanartUrl: String?, val volume: Int, val muted: Boolean)

/** The now playing card, the one part of the remote that follows the playing time */
@Composable
private fun RemoteCard(viewModel: PlayerViewModel, onOpen: () -> Unit, onSwitchHost: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NowPlayingCard(state, viewModel, onOpen = onOpen, onSwitchHost = onSwitchHost,
                   modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth())
}

@Composable
private fun PowerMenu(viewModel: PlayerViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = stringResource(R.string.power))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(
                R.string.quit to PlayerViewModel.PowerAction.QUIT,
                R.string.suspend to PlayerViewModel.PowerAction.SUSPEND,
                R.string.reboot to PlayerViewModel.PowerAction.REBOOT,
                R.string.shutdown to PlayerViewModel.PowerAction.SHUTDOWN,
            ).forEach { (label, action) ->
                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                    expanded = false
                    viewModel.power(action)
                })
            }
        }
    }
}

/** Calls [onKey] on tap, and repeatedly while held, with a light haptic tick if enabled in Settings */
@Composable
private fun Modifier.remoteKey(key: RemoteKey, label: String, onKey: (RemoteKey) -> Unit,
                               onPressed: (Boolean) -> Unit = {}): Modifier {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val vibrate = remember {
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(Settings.KEY_PREF_VIBRATE_REMOTE_BUTTONS, Settings.DEFAULT_PREF_VIBRATE_REMOTE_BUTTONS)
    }
    val currentOnKey by rememberUpdatedState(onKey)
    val currentOnPressed by rememberUpdatedState(onPressed)
    val scope = rememberCoroutineScope()
    return this
        .semantics {
            role = Role.Button
            contentDescription = label
            onClick { currentOnKey(key); true }
        }
        .pointerInput(key) {
            detectTapGestures(onPress = {
                if (vibrate) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnPressed(true)
                currentOnKey(key)
                var repeat: Job? = null
                // Arrow keys repeat while held, to scroll through long lists
                if (key in listOf(RemoteKey.UP, RemoteKey.DOWN, RemoteKey.LEFT, RemoteKey.RIGHT)) {
                    // Faster the longer it's held, with a tick for each step
                    repeat = scope.launch {
                        delay(400)
                        var interval = 140L
                        while (true) {
                            currentOnKey(key)
                            if (vibrate) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            delay(interval)
                            interval = maxOf(40L, (interval * 0.88f).toLong())
                        }
                    }
                }
                tryAwaitRelease()
                repeat?.cancel()
                currentOnPressed(false)
            })
        }
}

/**
 * A large circular D-pad with the select button in the middle. The pressed direction lights up, and the select
 * button squishes into a rounder square while held
 */
@Composable
private fun DPad(size: Dp, onKey: (RemoteKey) -> Unit) {
    var pressed by remember { mutableStateOf<RemoteKey?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    // The lit wedge fades out after release, so remember the last direction
    var lit by remember { mutableStateOf(RemoteKey.UP) }
    val glow by animateFloatAsState(if (pressed != null && pressed != RemoteKey.SELECT) 1f else 0f,
                                    animationSpec = if (pressed != null) tween(60) else tween(300), label = "glow")
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(size),
    ) {
        Box(Modifier.fillMaxSize().drawBehind {
            val start = when (lit) {
                RemoteKey.RIGHT -> -45f
                RemoteKey.DOWN -> 45f
                RemoteKey.LEFT -> 135f
                else -> 225f
            }
            drawArc(Brush.radialGradient(listOf(primary.copy(alpha = 0f), primary.copy(alpha = 0.28f * glow)),
                                         center = center, radius = this.size.minDimension / 2),
                    startAngle = start, sweepAngle = 90f, useCenter = true)
        }) {
            val onPressed = { key: RemoteKey -> { down: Boolean ->
                if (down) { pressed = key; if (key != RemoteKey.SELECT) lit = key } else if (pressed == key) pressed = null
            } }
            DPadArrow(Icons.Rounded.KeyboardArrowUp, RemoteKey.UP, R.string.up, Alignment.TopCenter, onKey,
                      pressed == RemoteKey.UP, onPressed(RemoteKey.UP))
            DPadArrow(Icons.Rounded.KeyboardArrowDown, RemoteKey.DOWN, R.string.down, Alignment.BottomCenter, onKey,
                      pressed == RemoteKey.DOWN, onPressed(RemoteKey.DOWN))
            DPadArrow(Icons.Rounded.KeyboardArrowLeft, RemoteKey.LEFT, R.string.left, Alignment.CenterStart, onKey,
                      pressed == RemoteKey.LEFT, onPressed(RemoteKey.LEFT))
            DPadArrow(Icons.Rounded.KeyboardArrowRight, RemoteKey.RIGHT, R.string.right, Alignment.CenterEnd, onKey,
                      pressed == RemoteKey.RIGHT, onPressed(RemoteKey.RIGHT))
            val label = stringResource(R.string.select)
            val selectPressed = pressed == RemoteKey.SELECT
            val scale by animateFloatAsState(if (selectPressed) 0.9f else 1f,
                                             spring(dampingRatio = 0.5f, stiffness = 800f), label = "select scale")
            val corner by animateIntAsState(if (selectPressed) 32 else 50, spring(dampingRatio = 0.6f), label = "select shape")
            val selectColor by animateColorAsState(
                if (selectPressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                label = "select color")
            Surface(
                shape = RoundedCornerShape(percent = corner),
                color = selectColor,
                contentColor = if (selectPressed) MaterialTheme.colorScheme.onPrimary
                               else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize(0.4f)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .remoteKey(RemoteKey.SELECT, label, onKey, onPressed(RemoteKey.SELECT)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("OK", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.DPadArrow(
    icon: ImageVector, key: RemoteKey, @StringRes label: Int, alignment: Alignment, onKey: (RemoteKey) -> Unit,
    pressed: Boolean, onPressed: (Boolean) -> Unit,
) {
    val description = stringResource(label)
    val tint by animateColorAsState(if (pressed) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant, label = "arrow tint")
    val nudge by animateDpAsState(if (pressed) 6.dp else 0.dp, spring(dampingRatio = 0.5f), label = "arrow nudge")
    Box(
        modifier = Modifier
            .align(alignment)
            .fillMaxSize(0.3f)
            .remoteKey(key, description, onKey, onPressed),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint,
             modifier = Modifier.size(48.dp).offset(
                 x = when (key) { RemoteKey.LEFT -> -nudge; RemoteKey.RIGHT -> nudge; else -> 0.dp },
                 y = when (key) { RemoteKey.UP -> -nudge; RemoteKey.DOWN -> nudge; else -> 0.dp }))
    }
}

/**
 * The media center's volume, as a bar under the pad: drag along it, or tap − and +. The fill shows the level
 * live, with a tick every 5%. Tapping the level mutes
 */
@Composable
private fun VolumeBar(volume: Int, muted: Boolean, onVolume: (Int) -> Unit, onMute: () -> Unit, modifier: Modifier) {
    val view = LocalView.current
    var dragging by remember { mutableStateOf(false) }
    var dragVolume by remember { mutableFloatStateOf(0f) }
    var lastSent by remember { mutableStateOf(-1) }
    val shown = if (dragging) dragVolume else volume.toFloat()
    val fill by animateFloatAsState(shown / 100f, if (dragging) snap() else spring(), label = "volume fill")
    val currentVolume by rememberUpdatedState(volume)
    val label = stringResource(R.string.volume)
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier.height(56.dp)) {
        Box(Modifier.fillMaxSize()
                .semantics { contentDescription = label; stateDescription = "$volume%" }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true; dragVolume = currentVolume.toFloat(); lastSent = currentVolume },
                        onDragEnd = { dragging = false; onVolume(dragVolume.toInt()) },
                        onDragCancel = { dragging = false },
                    ) { change, dx ->
                        change.consume()
                        dragVolume = (dragVolume + dx / size.width * 100f).coerceIn(0f, 100f)
                        val step = dragVolume.toInt() / 5 * 5
                        if (step != lastSent) {
                            lastSent = step
                            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
                                                       else HapticFeedbackConstants.CLOCK_TICK)
                            onVolume(step)
                        }
                    }
                }) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(fill)
                    .background(if (muted) MaterialTheme.colorScheme.surfaceContainerHighest
                                else MaterialTheme.colorScheme.primaryContainer))
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = { onVolume((volume - 5).coerceAtLeast(0)) }) {
                    Icon(Icons.Rounded.Remove, stringResource(R.string.volume_minus))
                }
                Row(Modifier.clip(CircleShape).clickable(onClick = onMute).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                         stringResource(R.string.volume_mute), Modifier.size(20.dp))
                    if (!muted) {
                        Spacer(Modifier.width(8.dp))
                        Text("${shown.toInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                }
                IconButton(onClick = { onVolume((volume + 5).coerceAtMost(100)) }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.volume_plus))
                }
            }
        }
    }
}

/** The secondary keys, with labels so it's clear what each does. Holding Info shows codec details */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyRow(onKey: (RemoteKey) -> Unit) {
    val haptics = rememberRemoteHaptics()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(
            Triple(Icons.AutoMirrored.Rounded.ArrowBack, RemoteKey.BACK, R.string.back),
            Triple(Icons.Rounded.Home, RemoteKey.HOME, R.string.home),
            Triple(Icons.Rounded.Menu, RemoteKey.OSD, R.string.osd),
            Triple(Icons.Rounded.Info, RemoteKey.INFO, R.string.info),
            Triple(Icons.AutoMirrored.Rounded.ListAlt, RemoteKey.CONTEXT_MENU, R.string.context),
        ).forEach { (icon, key, label) ->
            val codecInfo = stringResource(R.string.codec_info)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { haptics(false); onKey(key) },
                            onLongClick = if (key == RemoteKey.INFO) ({ haptics(false); onKey(RemoteKey.CODEC_INFO) })
                                          else null,
                            onLongClickLabel = if (key == RemoteKey.INFO) codecInfo else null,
                            hapticFeedbackEnabled = false,
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null) }
                }
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                     color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                     modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private const val KEY_PREF_SWIPE_PAD = "compose_remote_swipe_pad"

/** A light haptic tick (or a click) for remote keys, if enabled in Settings */
@Composable
private fun rememberRemoteHaptics(): (tick: Boolean) -> Unit {
    val view = LocalView.current
    val context = LocalContext.current
    val enabled = remember {
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(Settings.KEY_PREF_VIBRATE_REMOTE_BUTTONS, Settings.DEFAULT_PREF_VIBRATE_REMOTE_BUTTONS)
    }
    return remember(view, enabled) {
        { tick ->
            if (enabled) view.performHapticFeedback(when {
                !tick -> HapticFeedbackConstants.VIRTUAL_KEY
                Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.SEGMENT_TICK
                else -> HapticFeedbackConstants.CLOCK_TICK
            })
        }
    }
}

/** Kodi's own screens, opened on the TV. Kept apart from the app navigation, so it's clear these act on the TV */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenOnTvSheet(onDismiss: () -> Unit, onOpen: (KodiWindow) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.open_on_tv), style = MaterialTheme.typography.titleLarge,
             modifier = Modifier.padding(horizontal = 24.dp))
        Text(stringResource(R.string.open_on_tv_description), style = MaterialTheme.typography.bodyMedium,
             color = MaterialTheme.colorScheme.onSurfaceVariant,
             modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(96.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(KodiWindow.entries) { window ->
                val (icon, label) = window.display()
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FilledIconButton(
                        onClick = { onOpen(window) },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(),
                    ) { Icon(icon, contentDescription = null) }
                    Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                         textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun KodiWindow.display(): Pair<ImageVector, Int> = when (this) {
    KodiWindow.HOME -> Icons.Rounded.Home to R.string.home
    KodiWindow.MOVIES -> Icons.Rounded.Movie to R.string.movies
    KodiWindow.TV_SHOWS -> Icons.Rounded.Tv to R.string.tv_shows
    KodiWindow.MUSIC -> Icons.Rounded.MusicNote to R.string.music
    KodiWindow.TV_CHANNELS -> Icons.Rounded.LiveTv to R.string.pvr
    KodiWindow.PICTURES -> Icons.Rounded.Photo to R.string.pictures
    KodiWindow.VIDEOS -> Icons.Rounded.VideoLibrary to R.string.videos
    KodiWindow.ADDONS -> Icons.Rounded.Extension to R.string.addons
    KodiWindow.WEATHER -> Icons.Rounded.WbSunny to R.string.weather
    KodiWindow.SETTINGS -> Icons.Rounded.Settings to R.string.system
}
