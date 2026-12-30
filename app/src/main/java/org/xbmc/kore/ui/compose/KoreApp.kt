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

import org.xbmc.kore.ui.compose.components.IdleActions
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleOut
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavGraphBuilder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import org.xbmc.kore.data.ConnectionState
import org.xbmc.kore.data.LibraryItem
import org.xbmc.kore.data.currentHostId
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.provider.MediaContract
import org.xbmc.kore.ui.compose.components.HostSwitcherSheet
import org.xbmc.kore.ui.compose.components.LocalNavAnimatedScope
import org.xbmc.kore.ui.compose.components.LocalSharedTransitionScope
import org.xbmc.kore.ui.compose.components.OfflineBanner
import org.xbmc.kore.ui.compose.library.LibraryActions
import org.xbmc.kore.ui.compose.library.MoviesHome
import org.xbmc.kore.ui.compose.library.MusicHome
import org.xbmc.kore.ui.compose.library.TvShowsHome
import org.xbmc.kore.ui.compose.search.SearchScreen
import org.xbmc.kore.ui.compose.search.SearchTarget
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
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
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.preference.PreferenceManager
import kotlinx.serialization.Serializable
import org.xbmc.kore.Settings
import org.xbmc.kore.ui.compose.details.AlbumDetailScreen
import org.xbmc.kore.ui.compose.details.ArtistDetailScreen
import org.xbmc.kore.ui.compose.details.EpisodeDetailScreen
import org.xbmc.kore.ui.compose.details.MovieDetailScreen
import org.xbmc.kore.ui.compose.details.SeasonScreen
import org.xbmc.kore.ui.compose.details.TvShowDetailScreen
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.ui.compose.components.MiniPlayer
import org.xbmc.kore.ui.compose.components.PlayerSheet
import org.xbmc.kore.ui.compose.more.MoreScreen
import org.xbmc.kore.ui.compose.remote.RemoteScreen
import org.xbmc.kore.data.LibrarySection
import org.xbmc.kore.ui.compose.library.LibraryScreen

@Serializable object RemoteRoute
@Serializable object MoviesRoute
@Serializable object TvShowsRoute
@Serializable object MusicRoute
@Serializable object MoreRoute
@Serializable data class MovieRoute(val movieId: Int)
@Serializable data class TvShowRoute(val tvshowId: Int)
@Serializable data class SeasonRoute(val tvshowId: Int, val season: Int)
@Serializable data class EpisodeRoute(val tvshowId: Int, val episodeId: Int)
@Serializable data class AlbumRoute(val albumId: Int)
@Serializable data class ArtistRoute(val artistId: Int)
@Serializable object SearchRoute

/** Top-level destinations, shown in the bottom navigation bar (or the rail, on wide screens) */
enum class TopDestination(
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val route: Any,
) {
    REMOTE(R.string.remote, Icons.Outlined.SettingsRemote, Icons.Rounded.SettingsRemote, RemoteRoute),
    MOVIES(R.string.movies, Icons.Outlined.Movie, Icons.Rounded.Movie, MoviesRoute),
    TV_SHOWS(R.string.tv_shows, Icons.Outlined.Tv, Icons.Rounded.Tv, TvShowsRoute),
    MUSIC(R.string.music, Icons.Outlined.Headphones, Icons.Rounded.Headphones, MusicRoute),
    MORE(R.string.nav_more, Icons.Rounded.Menu, Icons.Rounded.Menu, MoreRoute),
}

fun Context.openLegacy(activity: Class<out Activity>) = startActivity(Intent(this, activity))

/** A screen of the navigation graph, which can take part in shared transitions */
inline fun <reified T : Any> NavGraphBuilder.screen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalNavAnimatedScope provides this) { content(entry) }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun KoreApp(playerViewModel: PlayerViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    // Details screens belong to the tab they were opened from
    var lastTab by rememberSaveable { mutableStateOf(TopDestination.REMOTE) }
    val current = TopDestination.entries.firstOrNull { top ->
        currentDestination?.hierarchy?.any { it.hasRoute(top.route::class) } == true
    }?.also { lastTab = it } ?: lastTab
    val onRemote = currentDestination?.hasRoute(RemoteRoute::class) != false
    // Whether the remote is still on screen, including while it gives way to another tab, so the mini player
    // never squeezes it on the way out
    val visibleEntries by navController.visibleEntries.collectAsStateWithLifecycle()
    val remoteShown = onRemote || visibleEntries.any { it.destination.hasRoute(RemoteRoute::class) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val openPlayer by playerViewModel.openPlayer.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayer) {
        if (openPlayer) {
            showPlayer = true
            playerViewModel.openPlayerHandled()
        }
    }
    var showHosts by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    // Only what the shell needs, so the playing time ticking doesn't recompose every screen
    val shell by remember(playerViewModel) {
        playerViewModel.state.map { ShellState(it.hostName, it.isActive, it.connection) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(ShellState())
    // Tapping the current tab, when already at its top, scrolls it up
    val reselected = remember { MutableSharedFlow<TopDestination>(extraBufferCapacity = 1) }
    val scrollMovies = remember { reselected.filter { it == TopDestination.MOVIES }.map { } }
    val scrollTvShows = remember { reselected.filter { it == TopDestination.TV_SHOWS }.map { } }
    val scrollMusic = remember { reselected.filter { it == TopDestination.MUSIC }.map { } }

    fun openTab(destination: TopDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val back: () -> Unit = { navController.popBackStack() }

    LaunchedEffect(playerViewModel) {
        playerViewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(message.text, actionLabel = message.actionLabel,
                                                        duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) message.action?.invoke()
        }
    }
    // Playback started from the app: show the remote, if so set in Settings
    LaunchedEffect(playerViewModel) {
        playerViewModel.playStarted.collect {
            val switch = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(Settings.KEY_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START,
                            Settings.DEFAULT_PREF_SWITCH_TO_REMOTE_AFTER_MEDIA_START)
            if (switch) openTab(TopDestination.REMOTE)
        }
    }

    val actions = remember(playerViewModel) {
        LibraryActions(
            play = { section, item ->
                when (section) {
                    LibrarySection.MOVIES -> playerViewModel.play(PlaylistType.Item().apply { movieid = item.id }, resume = true)
                    LibrarySection.TV_SHOWS -> context.nextEpisodeId(item.id)?.let {
                        playerViewModel.play(PlaylistType.Item().apply { episodeid = it }, resume = true)
                    }
                    LibrarySection.ALBUMS -> playerViewModel.play(PlaylistType.Item().apply { albumid = item.id })
                    LibrarySection.ARTISTS -> playerViewModel.play(PlaylistType.Item().apply { artistid = item.id })
                }
            },
            queue = { section, item ->
                when (section) {
                    LibrarySection.MOVIES -> playerViewModel.queue(PlaylistType.Item().apply { movieid = item.id },
                                                                   PlaylistType.GetPlaylistsReturnType.VIDEO)
                    LibrarySection.ALBUMS -> playerViewModel.queue(PlaylistType.Item().apply { albumid = item.id },
                                                                   PlaylistType.GetPlaylistsReturnType.AUDIO)
                    LibrarySection.ARTISTS -> playerViewModel.queue(PlaylistType.Item().apply { artistid = item.id },
                                                                    PlaylistType.GetPlaylistsReturnType.AUDIO)
                    LibrarySection.TV_SHOWS -> {}
                }
            },
            setWatched = { section, item, watched ->
                when (section) {
                    LibrarySection.MOVIES -> playerViewModel.setMovieWatched(item.id, watched)
                    LibrarySection.TV_SHOWS -> playerViewModel.setShowWatched(item.id, watched)
                    else -> {}
                }
            },
        )
    }
    val openItem: (LibrarySection, LibraryItem) -> Unit = { section, item ->
        navController.navigate(when (section) {
            LibrarySection.MOVIES -> MovieRoute(item.id)
            LibrarySection.TV_SHOWS -> TvShowRoute(item.id)
            LibrarySection.ALBUMS -> AlbumRoute(item.id)
            LibrarySection.ARTISTS -> ArtistRoute(item.id)
        })
    }
    // On wide screens, the details beside the list. Going further (a season, an artist) leaves the list
    val detailPane: @Composable (LibrarySection, LibraryItem, () -> Unit) -> Unit = { section, item, close ->
        when (section) {
            LibrarySection.MOVIES -> MovieDetailScreen(item.id, playerViewModel, onBack = close)
            LibrarySection.TV_SHOWS -> TvShowDetailScreen(
                item.id, playerViewModel, onBack = close,
                onEpisode = { navController.navigate(EpisodeRoute(item.id, it)) })
            LibrarySection.ALBUMS -> AlbumDetailScreen(item.id, playerViewModel, onBack = close,
                                                       onArtist = { navController.navigate(ArtistRoute(it)) })
            LibrarySection.ARTISTS -> ArtistDetailScreen(item.id, playerViewModel, onBack = close,
                                                         onAlbum = { navController.navigate(AlbumRoute(it)) })
        }
    }
    val idleActions = IdleActions(
        open = {
            showPlayer = false
            navController.navigate(if (it.movieId >= 0) MovieRoute(it.movieId) else EpisodeRoute(it.tvshowId, it.episodeId))
        },
        browse = {
            showPlayer = false
            openTab(when (it) {
                LibrarySection.MOVIES -> TopDestination.MOVIES
                LibrarySection.TV_SHOWS -> TopDestination.TV_SHOWS
                else -> TopDestination.MUSIC
            })
        },
    )
    val openSearch = { navController.navigate(SearchRoute) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopDestination.entries.forEach { destination ->
                item(
                    selected = destination == current,
                    onClick = {
                        when {
                            destination != current -> openTab(destination)
                            // In a details screen: back to the tab's list
                            currentDestination?.hasRoute(destination.route::class) != true ->
                                navController.popBackStack(destination.route, inclusive = false)
                            else -> reselected.tryEmit(destination)
                        }
                    },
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
            // The remote shows its own offline card
            AnimatedVisibility(!onRemote && shell.connection == ConnectionState.ERROR) {
                OfflineBanner(shell.hostName, playerViewModel.canWakeUp,
                              onReconnect = playerViewModel::startObserving, onWakeUp = playerViewModel::wakeUp,
                              onSwitch = { showHosts = true },
                              modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp))
            }
            SharedTransitionLayout(Modifier.weight(1f)) {
              CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                // Switching tabs: the old tab goes at once, so only the new one is drawn while it fades in.
                // Opening and closing details: a crossfade, for the shared poster
                NavHost(navController, startDestination = RemoteRoute, modifier = Modifier.fillMaxSize(),
                        enterTransition = { fadeIn(tween(if (targetState.destination.isTab()) 150 else 250)) },
                        exitTransition = {
                            if (targetState.destination.isTab()) ExitTransition.None else fadeOut(tween(200))
                        },
                        popEnterTransition = { fadeIn(tween(250)) },
                        popExitTransition = { fadeOut(tween(200)) + scaleOut(targetScale = 0.92f) }) {
                    screen<RemoteRoute> {
                        RemoteScreen(playerViewModel, onOpenPlayer = { showPlayer = true },
                                     onOpenMovie = { navController.navigate(MovieRoute(it)) },
                                     onOpenEpisode = { show, episode -> navController.navigate(EpisodeRoute(show, episode)) },
                                     idleActions = idleActions)
                    }
                    screen<MoviesRoute> {
                        LibraryScreen(R.string.movies, listOf(LibrarySection.MOVIES), shell.hostName,
                                      onOpen = openItem, onSearch = openSearch, actions = actions,
                                      scrollToTop = scrollMovies, detailPane = detailPane,
                                      header = {
                                          MoviesHome(playerViewModel,
                                                     onOpenMovie = { navController.navigate(MovieRoute(it)) },
                                                     onOpenEpisode = { show, episode ->
                                                         navController.navigate(EpisodeRoute(show, episode))
                                                     })
                                      })
                    }
                    screen<TvShowsRoute> {
                        LibraryScreen(R.string.tv_shows, listOf(LibrarySection.TV_SHOWS), shell.hostName,
                                      onOpen = openItem, onSearch = openSearch, actions = actions,
                                      scrollToTop = scrollTvShows, detailPane = detailPane,
                                      header = {
                                          TvShowsHome(playerViewModel,
                                                      onOpenShow = { navController.navigate(TvShowRoute(it)) },
                                                      onOpenMovie = { navController.navigate(MovieRoute(it)) },
                                                      onOpenEpisode = { show, episode ->
                                                          navController.navigate(EpisodeRoute(show, episode))
                                                      })
                                      })
                    }
                    screen<MusicRoute> {
                        LibraryScreen(R.string.music, listOf(LibrarySection.ALBUMS, LibrarySection.ARTISTS),
                                      shell.hostName, onOpen = openItem, onSearch = openSearch, actions = actions,
                                      scrollToTop = scrollMusic, detailPane = detailPane,
                                      header = { section ->
                                          if (section == LibrarySection.ALBUMS) {
                                              MusicHome(playerViewModel, onOpenAlbum = { navController.navigate(AlbumRoute(it)) })
                                          }
                                      })
                    }
                    screen<MoreRoute> { MoreScreen() }
                    screen<SearchRoute> {
                        SearchScreen(onBack = back, onOpen = { target ->
                            navController.navigate(when (target) {
                                is SearchTarget.Movie -> MovieRoute(target.id)
                                is SearchTarget.TvShow -> TvShowRoute(target.id)
                                is SearchTarget.Episode -> EpisodeRoute(target.tvshowId, target.id)
                                is SearchTarget.Album -> AlbumRoute(target.id)
                                is SearchTarget.Artist -> ArtistRoute(target.id)
                            })
                        })
                    }
                    screen<MovieRoute> {
                        MovieDetailScreen(it.toRoute<MovieRoute>().movieId, playerViewModel, onBack = back)
                    }
                    screen<TvShowRoute> {
                        val route = it.toRoute<TvShowRoute>()
                        TvShowDetailScreen(route.tvshowId, playerViewModel, onBack = back,
                                           onEpisode = { id -> navController.navigate(EpisodeRoute(route.tvshowId, id)) })
                    }
                    screen<SeasonRoute> {
                        val route = it.toRoute<SeasonRoute>()
                        SeasonScreen(route.tvshowId, route.season, playerViewModel, onBack = back,
                                     onEpisode = { id -> navController.navigate(EpisodeRoute(route.tvshowId, id)) })
                    }
                    screen<AlbumRoute> {
                        AlbumDetailScreen(it.toRoute<AlbumRoute>().albumId, playerViewModel, onBack = back,
                                          onArtist = { id -> navController.navigate(ArtistRoute(id)) })
                    }
                    screen<ArtistRoute> {
                        ArtistDetailScreen(it.toRoute<ArtistRoute>().artistId, playerViewModel, onBack = back,
                                           onAlbum = { id -> navController.navigate(AlbumRoute(id)) })
                    }
                    screen<EpisodeRoute> {
                        val route = it.toRoute<EpisodeRoute>()
                        EpisodeDetailScreen(route.tvshowId, route.episodeId, playerViewModel, onBack = back)
                    }
                }
              }
            }
            // The mini player is docked above the navigation bar on every screen except the remote, which has
            // its own now playing card. Both open the player sheet. Changing tabs, it's there or not straight
            // away, as each screen is drawn at its own size; only playback starting or stopping animates it, the
            // screen above growing or shrinking smoothly with it
            if (!remoteShown) {
                AnimatedVisibility(shell.isActive,
                                   enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                                   exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()) {
                    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
                    // On the navigation bar's colour, so the card sits on the bar as one docked piece rather than
                    // in a pale frame of the screen's background
                    Surface(color = NavigationBarDefaults.containerColor) {
                        MiniPlayer(playerState, playerViewModel, onOpen = { showPlayer = true })
                    }
                }
            }
          }
          SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
          VolumeOverlay(playerViewModel, Modifier.align(Alignment.TopCenter))
        }
    }

    if (showPlayer) PlayerSheet(playerViewModel, onDismiss = { showPlayer = false }, idleActions = idleActions,
                                snackbarHostState = snackbarHostState)
    if (showHosts) HostSwitcherSheet(onDismiss = { showHosts = false }, onSwitched = { playerViewModel.startObserving() },
                                     status = playerViewModel::hostStatus)
}

private fun NavDestination.isTab() = TopDestination.entries.any { top -> hasRoute(top.route::class) }

private data class ShellState(val hostName: String = "", val isActive: Boolean = false,
                              val connection: ConnectionState = ConnectionState.CONNECTING)

/** The first unwatched episode of a show, to play it from the library */
private fun Context.nextEpisodeId(tvshowId: Int): Int? =
    contentResolver.query(MediaContract.Episodes.buildTVShowEpisodesListUri(currentHostId(), tvshowId.toLong()),
                          arrayOf(MediaContract.Episodes.EPISODEID),
                          "${MediaContract.Episodes.PLAYCOUNT}=0 AND ${MediaContract.Episodes.SEASON}>0", null,
                          "${MediaContract.Episodes.SEASON} ASC, ${MediaContract.Episodes.EPISODE} ASC")
        ?.use { if (it.moveToFirst()) it.getInt(0) else null }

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
