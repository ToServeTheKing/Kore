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
fun RemoteScreen(viewModel: PlayerViewModel, onOpenPlayer: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showHosts by remember { mutableStateOf(false) }
    var showOpenOnTv by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf<InputRequest?>(null) }
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var swipe by remember { mutableStateOf(prefs.getBoolean(KEY_PREF_SWIPE_PAD, false)) }

    LaunchedEffect(viewModel) {
        viewModel.inputRequests.collect { textInput = it }
    }

    Box(Modifier.fillMaxSize()) {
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
                        HostChip(state.hostName, state.connection, onClick = { showHosts = true })
                    },
                    actions = {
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
            // Everything fits on one screen: the D-pad takes the space left by the card and the keys
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NowPlayingCard(state, viewModel, onOpen = onOpenPlayer,
                               modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth())
                PadModeSwitch(swipe, onSwipe = {
                    swipe = it
                    prefs.edit().putBoolean(KEY_PREF_SWIPE_PAD, it).apply()
                }, modifier = Modifier.padding(top = 12.dp))
                if (swipe) {
                    val haptics = rememberRemoteHaptics()
                    Touchpad(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 12.dp)) { action ->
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
                    }
                } else {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                                       contentAlignment = Alignment.Center) {
                        DPad(size = minOf(maxWidth, maxHeight, 340.dp), onKey = viewModel::press)
                    }
                }
                Box(Modifier.widthIn(max = 560.dp)) { KeyRow(onKey = viewModel::press) }
            }
        }
    }

    if (showHosts) {
        HostSwitcherSheet(onDismiss = { showHosts = false }, onSwitched = { viewModel.startObserving() })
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
            onSend = { text, done -> viewModel.sendText(text, done); if (done) textInput = null },
            onDismiss = { textInput = null },
        )
    }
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
private fun Modifier.remoteKey(key: RemoteKey, label: String, onKey: (RemoteKey) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val vibrate = remember {
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(Settings.KEY_PREF_VIBRATE_REMOTE_BUTTONS, Settings.DEFAULT_PREF_VIBRATE_REMOTE_BUTTONS)
    }
    val currentOnKey by rememberUpdatedState(onKey)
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
                currentOnKey(key)
                var repeat: Job? = null
                // Arrow keys repeat while held, to scroll through long lists
                if (key in listOf(RemoteKey.UP, RemoteKey.DOWN, RemoteKey.LEFT, RemoteKey.RIGHT)) {
                    repeat = scope.launch {
                        delay(400)
                        while (true) {
                            currentOnKey(key)
                            delay(110)
                        }
                    }
                }
                tryAwaitRelease()
                repeat?.cancel()
            })
        }
}

/** A large circular D-pad with the select button in the middle */
@Composable
private fun DPad(size: Dp, onKey: (RemoteKey) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(size),
    ) {
        Box(Modifier.fillMaxSize()) {
            DPadArrow(Icons.Rounded.KeyboardArrowUp, RemoteKey.UP, R.string.up, Alignment.TopCenter, onKey)
            DPadArrow(Icons.Rounded.KeyboardArrowDown, RemoteKey.DOWN, R.string.down, Alignment.BottomCenter, onKey)
            DPadArrow(Icons.Rounded.KeyboardArrowLeft, RemoteKey.LEFT, R.string.left, Alignment.CenterStart, onKey)
            DPadArrow(Icons.Rounded.KeyboardArrowRight, RemoteKey.RIGHT, R.string.right, Alignment.CenterEnd, onKey)
            val label = stringResource(R.string.select)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize(0.4f)
                    .remoteKey(RemoteKey.SELECT, label, onKey),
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
    icon: ImageVector, key: RemoteKey, @StringRes label: Int, alignment: Alignment, onKey: (RemoteKey) -> Unit
) {
    val description = stringResource(label)
    Box(
        modifier = Modifier
            .align(alignment)
            .fillMaxSize(0.3f)
            .remoteKey(key, description, onKey),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp),
             tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** Chooses between the D-pad and the swipe touchpad */
@Composable
private fun PadModeSwitch(swipe: Boolean, onSwipe: (Boolean) -> Unit, modifier: Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        listOf(false to R.string.remote_buttons_mode, true to R.string.remote_swipe_mode).forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = swipe == mode,
                onClick = { onSwipe(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, 2),
                icon = {
                    SegmentedButtonDefaults.Icon(swipe == mode) {
                        Icon(if (mode) Icons.Rounded.Swipe else Icons.Rounded.Gamepad, null,
                             Modifier.size(SegmentedButtonDefaults.IconSize))
                    }
                },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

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
