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

import org.xbmc.kore.ui.compose.components.IdleActions
import org.xbmc.kore.data.InProgressItem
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
import org.xbmc.kore.ui.compose.library.rememberInProgressOrNull
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ripple
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.sqrt
import androidx.compose.ui.platform.LocalDensity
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
                 onOpenEpisode: (Int, Int) -> Unit = { _, _ -> }, idleActions: IdleActions) {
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
                        PowerMenu(viewModel, state.connection, state.hostName)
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
                        DPad(Modifier.fillMaxSize().padding(vertical = 12.dp), onKey = viewModel::press)
                    }
                }
                VolumeBar(state.volume, state.muted, viewModel::setVolume, viewModel::toggleMute,
                          Modifier.fillMaxWidth().padding(bottom = 12.dp))
              }
            }
            // Nothing playing: something to start, right from the remote. The last one goes on the card
            val idle = !state.isActive && state.connection == ConnectionState.CONNECTED
            val loaded = if (idle) rememberInProgressOrNull(viewModel) else null
            val inProgress = loaded.orEmpty()
            val card: @Composable () -> Unit = {
                RemoteCard(viewModel, onOpen = onOpenPlayer, onSwitchHost = { showHosts = true },
                           resumable = inProgress.firstOrNull(), looking = idle && loaded == null,
                           idleActions = idleActions)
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
                        if (inProgress.size > 1) {
                            Column(Modifier.layout { measurable, constraints ->
                                // Reach the screen's edges
                                val extra = 32.dp.roundToPx()
                                val placeable = measurable.measure(constraints.copy(
                                    minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
                                layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
                            }) {
                                ContinueWatching(inProgress.drop(1), viewModel, onOpenMovie, onOpenEpisode, compact = true)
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
private fun RemoteCard(viewModel: PlayerViewModel, onOpen: () -> Unit, onSwitchHost: () -> Unit,
                       resumable: InProgressItem?, looking: Boolean, idleActions: IdleActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NowPlayingCard(state, viewModel, onOpen = onOpen, onSwitchHost = onSwitchHost,
                   resumable = resumable, looking = looking, idleActions = idleActions,
                   modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth())
}

@Composable
private fun PowerMenu(viewModel: PlayerViewModel, connection: ConnectionState, hostName: String) {
    var expanded by remember { mutableStateOf(false) }
    // Asked once connected rather than when the menu opens, so nothing moves under the finger
    var actions by remember(hostName) { mutableStateOf(PlayerViewModel.PowerAction.entries.toList()) }
    LaunchedEffect(connection, hostName) {
        if (connection == ConnectionState.CONNECTED) actions = viewModel.powerActions()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = stringResource(R.string.power))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                val label = when (action) {
                    PlayerViewModel.PowerAction.QUIT -> R.string.quit
                    PlayerViewModel.PowerAction.SUSPEND -> R.string.suspend
                    PlayerViewModel.PowerAction.REBOOT -> R.string.reboot
                    PlayerViewModel.PowerAction.SHUTDOWN -> R.string.shutdown
                }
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
 * The D-pad, the same rounded rectangle as the swipe pad. The whole surface responds: it's split corner to corner
 * into four directions around OK, so there are no dead spots. Arrows repeat while held, faster the longer it's
 * held, and sliding the thumb to another side turns without lifting. OK selects on release; holding it fills a
 * ring and opens the context menu
 */
@Composable
private fun DPad(modifier: Modifier, onKey: (RemoteKey) -> Unit) {
    val haptics = rememberRemoteHaptics()
    val currentOnKey by rememberUpdatedState(onKey)
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var pressed by remember { mutableStateOf<RemoteKey?>(null) }
    // The lit side fades out after release, so remember the last direction
    var lit by remember { mutableStateOf(RemoteKey.UP) }
    val glow by animateFloatAsState(if (pressed != null && pressed != RemoteKey.SELECT) 1f else 0f,
                                    if (pressed != null) tween(50) else tween(300), label = "glow")
    val hold = remember { Animatable(0f) }
    val shape = RoundedCornerShape(36.dp)
    val padColor = colors.surfaceContainer
    val outline = colors.outline
    val primary = colors.primary
    val selectLabel = stringResource(R.string.select)
    val contextLabel = stringResource(R.string.remote_context)
    val actions = listOf(R.string.up to RemoteKey.UP, R.string.down to RemoteKey.DOWN,
                         R.string.left to RemoteKey.LEFT, R.string.right to RemoteKey.RIGHT)
        .map { (label, key) -> CustomAccessibilityAction(stringResource(label)) { onKey(key); true } }

    BoxWithConstraints(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(padColor, primary, .07f), padColor)))
            .border(1.dp, outline.copy(alpha = .28f), shape)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = selectLabel
                onClick(selectLabel) { onKey(RemoteKey.SELECT); true }
                onLongClick(contextLabel) { onKey(RemoteKey.CONTEXT_MENU); true }
                customActions = actions
            }
            .pointerInput(Unit) {
                val okRadius = { minOf(size.width, size.height) * OK_FRACTION / 2 + 8.dp.toPx() }
                fun keyAt(position: Offset): RemoteKey {
                    val dx = position.x - size.width / 2f
                    val dy = position.y - size.height / 2f
                    if (dx * dx + dy * dy <= okRadius().let { it * it }) return RemoteKey.SELECT
                    // Corner to corner: compare against the diagonals of the pad, not 45°
                    return if (abs(dx) / size.width >= abs(dy) / size.height) {
                        if (dx > 0) RemoteKey.RIGHT else RemoteKey.LEFT
                    } else {
                        if (dy > 0) RemoteKey.DOWN else RemoteKey.UP
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var repeat: Job? = null
                    fun press(key: RemoteKey, turned: Boolean) {
                        pressed = key
                        lit = key
                        haptics(turned)
                        currentOnKey(key)
                        repeat?.cancel()
                        repeat = scope.launch {
                            delay(400)
                            var interval = 140L
                            while (true) {
                                currentOnKey(key)
                                haptics(true)
                                delay(interval)
                                interval = maxOf(40L, (interval * 0.88f).toLong())
                            }
                        }
                    }
                    val first = keyAt(down.position)
                    if (first == RemoteKey.SELECT) {
                        pressed = RemoteKey.SELECT
                        haptics(false)
                        var longPressed = false
                        var cancelled = false
                        val holding = scope.launch {
                            hold.snapTo(0f)
                            delay(120)
                            hold.animateTo(1f, tween(380, easing = LinearEasing))
                            longPressed = true
                            haptics(false)
                            currentOnKey(RemoteKey.CONTEXT_MENU)
                        }
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            // Sliding off OK cancels it, like lifting off a button
                            if (!cancelled && !longPressed && keyAt(change.position) != RemoteKey.SELECT) {
                                cancelled = true
                                holding.cancel()
                                pressed = null
                            }
                        }
                        holding.cancel()
                        scope.launch { hold.animateTo(0f, tween(200)) }
                        if (!longPressed && !cancelled) currentOnKey(RemoteKey.SELECT)
                        pressed = null
                    } else {
                        var current = first
                        press(first, turned = false)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val key = keyAt(change.position)
                            if (key != RemoteKey.SELECT && key != current) {
                                current = key
                                press(key, turned = true)
                            }
                        }
                        repeat?.cancel()
                        pressed = null
                    }
                }
            }
            .drawBehind {
                val c = center
                val corners = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width, size.height),
                                     Offset(0f, size.height))
                // The lit side: a triangle from the middle out to its edge, brightest at the edge
                if (glow > 0f) {
                    val (a, b, edge) = when (lit) {
                        RemoteKey.RIGHT -> Triple(corners[1], corners[2], Offset(size.width, c.y))
                        RemoteKey.DOWN -> Triple(corners[2], corners[3], Offset(c.x, size.height))
                        RemoteKey.LEFT -> Triple(corners[3], corners[0], Offset(0f, c.y))
                        else -> Triple(corners[0], corners[1], Offset(c.x, 0f))
                    }
                    drawPath(Path().apply { moveTo(c.x, c.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() },
                             Brush.linearGradient(listOf(primary.copy(alpha = 0f), primary.copy(alpha = .26f * glow)),
                                                  start = c, end = edge))
                }
                // Faint lines along the diagonals, from OK out towards the corners, show where the sides meet
                val ok = minOf(size.width, size.height) * OK_FRACTION / 2 + 14.dp.toPx()
                val inset = 30.dp.toPx()
                corners.forEach { corner ->
                    val dx = corner.x - c.x
                    val dy = corner.y - c.y
                    val length = sqrt(dx * dx + dy * dy)
                    val from = Offset(c.x + dx / length * ok, c.y + dy / length * ok)
                    val to = Offset(corner.x - dx / length * inset, corner.y - dy / length * inset)
                    drawLine(Brush.linearGradient(listOf(outline.copy(alpha = .22f), outline.copy(alpha = 0f)),
                                                  start = from, end = to),
                             from, to, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                }
            },
    ) {
        val okSize = minOf(maxWidth, maxHeight) * OK_FRACTION
        DPadArrow(Icons.Rounded.KeyboardArrowUp, RemoteKey.UP, Alignment.TopCenter, pressed == RemoteKey.UP)
        DPadArrow(Icons.Rounded.KeyboardArrowDown, RemoteKey.DOWN, Alignment.BottomCenter, pressed == RemoteKey.DOWN)
        DPadArrow(Icons.Rounded.KeyboardArrowLeft, RemoteKey.LEFT, Alignment.CenterStart, pressed == RemoteKey.LEFT)
        DPadArrow(Icons.Rounded.KeyboardArrowRight, RemoteKey.RIGHT, Alignment.CenterEnd, pressed == RemoteKey.RIGHT)

        val selectPressed = pressed == RemoteKey.SELECT
        val scale by animateFloatAsState(if (selectPressed) 0.92f else 1f,
                                         spring(dampingRatio = 0.5f, stiffness = 800f), label = "select scale")
        val selectColor by animateColorAsState(if (selectPressed) colors.primary else colors.primaryContainer,
                                               label = "select color")
        val ringWidth = with(density) { 3.dp.toPx() }
        Box(
            Modifier
                .align(Alignment.Center)
                .size(okSize + 16.dp)
                .drawBehind {
                    // Holding OK fills this ring; when it closes, the context menu opens
                    if (hold.value > 0f) {
                        drawArc(primary.copy(alpha = .25f), 0f, 360f, false,
                                topLeft = Offset(ringWidth / 2, ringWidth / 2),
                                size = Size(size.width - ringWidth, size.height - ringWidth),
                                style = Stroke(ringWidth))
                        drawArc(primary, -90f, 360f * hold.value, false,
                                topLeft = Offset(ringWidth / 2, ringWidth / 2),
                                size = Size(size.width - ringWidth, size.height - ringWidth),
                                style = Stroke(ringWidth, cap = StrokeCap.Round))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = selectColor,
                contentColor = if (selectPressed) colors.onPrimary else colors.onPrimaryContainer,
                modifier = Modifier.size(okSize).graphicsLayer { scaleX = scale; scaleY = scale },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("OK", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** OK's diameter, as a share of the pad's shorter side */
private const val OK_FRACTION = 0.36f

/** An arrow near the middle of one edge, lighting up and nudging outwards while its side is pressed */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DPadArrow(
    icon: ImageVector, key: RemoteKey, alignment: Alignment, pressed: Boolean,
) {
    val tint by animateColorAsState(if (pressed) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant, label = "arrow tint")
    val nudge by animateDpAsState(if (pressed) 6.dp else 0.dp, spring(dampingRatio = 0.5f), label = "arrow nudge")
    val scale by animateFloatAsState(if (pressed) 1.15f else 1f, spring(dampingRatio = 0.5f), label = "arrow scale")
    Icon(icon, contentDescription = null, tint = tint,
         modifier = Modifier
             .align(alignment)
             .padding(20.dp)
             .size(44.dp)
             .offset(x = when (key) { RemoteKey.LEFT -> -nudge; RemoteKey.RIGHT -> nudge; else -> 0.dp },
                     y = when (key) { RemoteKey.UP -> -nudge; RemoteKey.DOWN -> nudge; else -> 0.dp })
             .graphicsLayer { scaleX = scale; scaleY = scale })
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

/**
 * The secondary keys as one connected group, matching the volume bar above it. Back, the one used most, stands out.
 * A pressed key grows and rounds out while the others make room. Holding Info shows codec details
 */
@Composable
private fun KeyRow(onKey: (RemoteKey) -> Unit) {
    val haptics = rememberRemoteHaptics()
    val keys = listOf(
        Triple(Icons.AutoMirrored.Rounded.ArrowBack, RemoteKey.BACK, R.string.back),
        Triple(Icons.Rounded.Home, RemoteKey.HOME, R.string.home),
        Triple(Icons.Rounded.Menu, RemoteKey.OSD, R.string.osd),
        Triple(Icons.Rounded.Info, RemoteKey.INFO, R.string.info),
        Triple(Icons.AutoMirrored.Rounded.ListAlt, RemoteKey.CONTEXT_MENU, R.string.context),
    )
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEachIndexed { index, (icon, key, label) ->
            GroupKey(icon, stringResource(label), first = index == 0, last = index == keys.lastIndex,
                     accent = key == RemoteKey.BACK,
                     onClick = { haptics(false); onKey(key) },
                     onLongClick = if (key == RemoteKey.INFO) ({ haptics(false); onKey(RemoteKey.CODEC_INFO) }) else null,
                     longClickLabel = if (key == RemoteKey.INFO) stringResource(R.string.codec_info) else null)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.GroupKey(icon: ImageVector, label: String, first: Boolean, last: Boolean, accent: Boolean,
                              onClick: () -> Unit, onLongClick: (() -> Unit)?, longClickLabel: String?) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val colors = MaterialTheme.colorScheme
    val bounce = spring<Float>(dampingRatio = 0.55f, stiffness = 900f)
    val rest = if (accent) 1.35f else 1f
    val weight by animateFloatAsState(if (pressed) rest + 0.3f else rest, bounce, label = "key width")
    // The ends of the group are fully round, the joins between keys are tighter, and a pressed key rounds out
    val inner by animateDpAsState(if (pressed) 32.dp else 10.dp, spring(dampingRatio = 0.6f, stiffness = 900f),
                                  label = "key corners")
    val outer = 32.dp
    val container by animateColorAsState(when {
        pressed -> colors.primary
        accent -> colors.secondaryContainer
        else -> colors.surfaceContainerHigh
    }, if (pressed) tween(60) else tween(250), label = "key color")
    val content by animateColorAsState(when {
        pressed -> colors.onPrimary
        accent -> colors.onSecondaryContainer
        else -> colors.onSurfaceVariant
    }, if (pressed) tween(60) else tween(250), label = "key content")
    val shape = RoundedCornerShape(topStart = if (first) outer else inner, bottomStart = if (first) outer else inner,
                                   topEnd = if (last) outer else inner, bottomEnd = if (last) outer else inner)
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .clip(shape)
            .background(container)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(color = content),
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                hapticFeedbackEnabled = false,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1,
                 softWrap = false, overflow = TextOverflow.Clip, modifier = Modifier.padding(top = 2.dp))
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
