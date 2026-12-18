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
package org.xbmc.kore.ui.compose

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.xbmc.kore.R
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.ui.compose.components.MiniPlayer
import org.xbmc.kore.ui.compose.components.PlayerSheet
import org.xbmc.kore.ui.compose.more.MoreScreen
import org.xbmc.kore.ui.compose.remote.RemoteScreen
import org.xbmc.kore.data.LibrarySection
import org.xbmc.kore.ui.compose.library.LibraryScreen

/** Top-level destinations, shown in the bottom navigation bar (or the rail, on wide screens) */
enum class TopDestination(
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    REMOTE(R.string.remote, Icons.Outlined.SettingsRemote, Icons.Rounded.SettingsRemote),
    MOVIES(R.string.movies, Icons.Outlined.Movie, Icons.Rounded.Movie),
    TV_SHOWS(R.string.tv_shows, Icons.Outlined.Tv, Icons.Rounded.Tv),
    MUSIC(R.string.music, Icons.Outlined.Headphones, Icons.Rounded.Headphones),
    MORE(R.string.nav_more, Icons.Rounded.Menu, Icons.Rounded.Menu),
}

fun Context.openLegacy(activity: Class<out Activity>) = startActivity(Intent(this, activity))

@Composable
fun KoreApp(playerViewModel: PlayerViewModel) {
    val context = LocalContext.current
    var current by rememberSaveable { mutableStateOf(TopDestination.REMOTE) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(playerViewModel) {
        playerViewModel.errors.collect { snackbarHostState.showSnackbar(it) }
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopDestination.entries.forEach { destination ->
                item(
                    selected = destination == current,
                    onClick = { current = destination },
                    icon = {
                        Icon(if (destination == current) destination.selectedIcon else destination.icon,
                             contentDescription = null)
                    },
                    label = { Text(stringResource(destination.label)) },
                )
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
          Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (current) {
                    TopDestination.REMOTE -> RemoteScreen(playerViewModel, onOpenPlayer = { showPlayer = true })
                    TopDestination.MOVIES ->
                        LibraryScreen(R.string.movies, listOf(LibrarySection.MOVIES), playerState.hostName)
                    TopDestination.TV_SHOWS ->
                        LibraryScreen(R.string.tv_shows, listOf(LibrarySection.TV_SHOWS), playerState.hostName)
                    TopDestination.MUSIC ->
                        LibraryScreen(R.string.music, listOf(LibrarySection.ALBUMS, LibrarySection.ARTISTS),
                                      playerState.hostName)
                    TopDestination.MORE -> MoreScreen()
                }
            }
            // The mini player sits above the navigation bar on every screen except the remote, which has
            // its own now playing card. Both open the player sheet
            if (current != TopDestination.REMOTE && playerState.isActive) {
                MiniPlayer(playerState, playerViewModel, onOpen = { showPlayer = true })
            }
          }
          SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
          VolumeOverlay(playerViewModel, Modifier.align(Alignment.TopCenter))
        }
    }

    if (showPlayer) PlayerSheet(playerViewModel, onDismiss = { showPlayer = false })
}

/** Shows the media center's volume briefly when the phone's volume keys change it */
@Composable
private fun VolumeOverlay(viewModel: PlayerViewModel, modifier: Modifier) {
    val visible by viewModel.volumeOverlay.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    AnimatedVisibility(visible, modifier.statusBarsPadding().padding(top = 8.dp),
                       enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically()) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (state.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                     contentDescription = stringResource(R.string.volume))
                LinearProgressIndicator(progress = { state.volume / 100f },
                                        modifier = Modifier.width(140.dp).padding(horizontal = 12.dp),
                                        color = MaterialTheme.colorScheme.inversePrimary)
                Text("${state.volume}", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
