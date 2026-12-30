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
package org.xbmc.kore.ui.compose.library

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import org.xbmc.kore.data.WatchedLibrary
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.xbmc.kore.data.rememberLibraryChanges
import org.xbmc.kore.data.rememberLoad
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.xbmc.kore.data.AlbumSummary
import org.xbmc.kore.data.ConnectionState
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xbmc.kore.R
import org.xbmc.kore.data.InProgressItem
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.Row
import org.xbmc.kore.data.currentHostId
import org.xbmc.kore.data.imageUrl
import org.xbmc.kore.data.rememberQuery
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.provider.MediaContract

/** On top of Movies: movies to continue, and the newest ones */
@Composable
fun MoviesHome(player: PlayerViewModel, onOpenMovie: (Int) -> Unit, onOpenEpisode: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val inProgress = rememberInProgress(player)
    val recent = rememberQuery(
        MediaContract.Movies.buildMoviesListUri(context.currentHostId()).buildUpon()
            .appendQueryParameter(MediaContract.LIMIT_QUERY, "15").build(),
        projection = arrayOf(MediaContract.Movies.MOVIEID, MediaContract.Movies.TITLE, MediaContract.Movies.POSTER,
                             MediaContract.Movies.YEAR, MediaContract.Movies.PLAYCOUNT),
        sortOrder = "${MediaContract.Movies.DATEADDED} DESC").value.orEmpty().take(15)

    Column(Modifier.animateContentSize().padding(bottom = 8.dp)) {
        ContinueWatching(inProgress, player, onOpenMovie, onOpenEpisode)
        if (recent.isNotEmpty()) {
            RowTitle(stringResource(R.string.recently_added))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent) { movie ->
                    SmallPoster(context.imageUrl(movie.stringOrNull(MediaContract.Movies.POSTER)),
                                movie.string(MediaContract.Movies.TITLE),
                                onClick = { onOpenMovie(movie.int(MediaContract.Movies.MOVIEID)) })
                }
            }
        }
        if (inProgress.isNotEmpty() || recent.isNotEmpty()) RowTitle(stringResource(R.string.movies))
    }
}

/** On top of Albums: albums played lately, and a random handful to rediscover */
@Composable
fun MusicHome(player: PlayerViewModel, onOpenAlbum: (Int) -> Unit) {
    val context = LocalContext.current
    val shell by player.state.map { Triple(it.hostName, it.isActive, it.connection) }.distinctUntilChanged()
        .collectAsStateWithLifecycle(Triple("", false, ConnectionState.CONNECTING))
    // Kodi keeps when albums were played; the local library doesn't
    val recent by rememberLoad("recentalbums:${context.currentHostId()}", emptyList<AlbumSummary>(), shell) {
        if (shell.third == ConnectionState.CONNECTED) player.recentlyPlayedAlbums() else null
    }
    // Shuffled once per visit, not on every library change
    val seed = rememberSaveable { (1..Int.MAX_VALUE).random() }
    val random = rememberQuery(
        MediaContract.Albums.buildAlbumsListUri(context.currentHostId()).buildUpon()
            .appendQueryParameter(MediaContract.LIMIT_QUERY, "15").build(),
        projection = arrayOf(MediaContract.Albums.ALBUMID, MediaContract.Albums.TITLE,
                             MediaContract.Albums.DISPLAYARTIST, MediaContract.Albums.THUMBNAIL),
        sortOrder = "(${MediaContract.Albums.ALBUMID} * $seed) % 1000003").value.orEmpty().take(15)

    Column(Modifier.animateContentSize().padding(bottom = 8.dp)) {
        if (recent.isNotEmpty()) {
            RowTitle(stringResource(R.string.recently_played))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent, key = { it.id }) { album ->
                    SmallPoster(album.thumbnailUrl, album.title, onClick = { onOpenAlbum(album.id) }, ratio = 1f,
                                subtitle = album.artist)
                }
            }
        }
        if (random.size > 4) {
            RowTitle(stringResource(R.string.random_albums))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(random) { album ->
                    SmallPoster(context.imageUrl(album.stringOrNull(MediaContract.Albums.THUMBNAIL)),
                                album.string(MediaContract.Albums.TITLE),
                                onClick = { onOpenAlbum(album.int(MediaContract.Albums.ALBUMID)) }, ratio = 1f,
                                subtitle = album.stringOrNull(MediaContract.Albums.DISPLAYARTIST))
                }
            }
        }
        if (recent.isNotEmpty() || random.size > 4) RowTitle(stringResource(R.string.albums))
    }
}

/** An episode to watch next: the first unwatched one of a show in progress */
private data class NextEpisode(val tvshowId: Int, val episodeId: Int, val showTitle: String, val title: String,
                               val code: String, val thumbnail: String?, val fanart: String?)

/** On top of TV Shows: episodes to continue, the next ones of shows in progress, and the newest shows */
@Composable
fun TvShowsHome(player: PlayerViewModel, onOpenShow: (Int) -> Unit, onOpenMovie: (Int) -> Unit,
                onOpenEpisode: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val inProgress = rememberInProgress(player)
    val started = rememberQuery(
        MediaContract.TVShows.buildTVShowsListUri(hostId),
        projection = arrayOf(MediaContract.TVShows.TVSHOWID, MediaContract.TVShows.TITLE, MediaContract.TVShows.FANART),
        selection = "${MediaContract.TVShows.WATCHEDEPISODES}>0 AND " +
                    "${MediaContract.TVShows.WATCHEDEPISODES}<${MediaContract.TVShows.EPISODE}",
        sortOrder = "${MediaContract.TVShows.LASTPLAYED} DESC").value?.take(10)
    // Episodes sync after their shows: recompute when they arrive, not only when the shows change
    val libraryChanges = rememberLibraryChanges()
    val nextUp by rememberLoad("nextup:$hostId", emptyList<NextEpisode>(), started, libraryChanges) {
        // Wait for the shows in progress before replacing what's shown
        started?.let { shows -> withContext(Dispatchers.IO) { shows.mapNotNull { context.nextEpisode(hostId, it) } } }
    }
    val inProgressIds = inProgress.map { it.episodeId }.toSet()
    val recent = rememberQuery(
        MediaContract.TVShows.buildTVShowsListUri(hostId).buildUpon()
            .appendQueryParameter(MediaContract.LIMIT_QUERY, "15").build(),
        projection = arrayOf(MediaContract.TVShows.TVSHOWID, MediaContract.TVShows.TITLE, MediaContract.TVShows.POSTER),
        sortOrder = "${MediaContract.TVShows.DATEADDED} DESC").value.orEmpty().take(15)

    Column(Modifier.animateContentSize().padding(bottom = 8.dp)) {
        ContinueWatching(inProgress, player, onOpenMovie, onOpenEpisode)
        val next = nextUp.filter { it.episodeId !in inProgressIds }
        if (next.isNotEmpty()) {
            RowTitle(stringResource(R.string.next_up))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(next) { episode ->
                    WideCard(context.imageUrl(episode.thumbnail ?: episode.fanart), episode.showTitle,
                             "${episode.code} · ${episode.title}", null,
                             onPlay = { player.play(PlaylistType.Item().apply { episodeid = episode.episodeId }) },
                             onOpen = { onOpenEpisode(episode.tvshowId, episode.episodeId) },
                             onWatched = { player.setEpisodeWatched(episode.tvshowId, episode.episodeId, true) })
                }
            }
        }
        if (recent.isNotEmpty()) {
            RowTitle(stringResource(R.string.recently_added))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent) { show ->
                    SmallPoster(context.imageUrl(show.stringOrNull(MediaContract.TVShows.POSTER)),
                                show.string(MediaContract.TVShows.TITLE),
                                onClick = { onOpenShow(show.int(MediaContract.TVShows.TVSHOWID)) })
                }
            }
        }
        if (inProgress.isNotEmpty() || next.isNotEmpty() || recent.isNotEmpty()) RowTitle(stringResource(R.string.tv_shows))
    }
}

/**
 * What's in progress, movies and episodes together. Re-read when playback starts or stops (that's when resume
 * points change) and when the media center changes; not on every tick of the playing time
 */
@Composable
fun rememberInProgress(player: PlayerViewModel): List<InProgressItem> = rememberInProgressOrNull(player).orEmpty()

/** The same, null until it's known whether there is any */
@Composable
fun rememberInProgressOrNull(player: PlayerViewModel): List<InProgressItem>? {
    val key by remember(player) {
        player.state.map { Triple(it.hostName, it.isActive, it.connection) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(null)
    val hostId = LocalContext.current.currentHostId()
    // Also when something was marked, or the library was checked against the media center
    val version by WatchedLibrary.version.collectAsStateWithLifecycle()
    var known by remember(hostId) { mutableStateOf(false) }
    val items by rememberLoad<List<InProgressItem>?>("inprogress:$hostId", null, key, version) {
        // Only ask a connected media center: an unreachable one would wipe the row
        if (key?.third != ConnectionState.CONNECTED) null
        else (player.inProgress() ?: if (known) null else emptyList()).also { known = true }
    }
    return items
}

@Composable
fun ContinueWatching(items: List<InProgressItem>, player: PlayerViewModel, onOpenMovie: (Int) -> Unit,
                     onOpenEpisode: (Int, Int) -> Unit, compact: Boolean = false) {
    if (items.isEmpty()) return
    RowTitle(stringResource(R.string.continue_watching), compact)
    val listState = rememberLazyListState()
    // The list would stay at the card it showed, hiding a newer one put before it
    LaunchedEffect(items.first().movieId, items.first().episodeId) { listState.scrollToItem(0) }
    LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items, key = { "${it.movieId}:${it.episodeId}" }) { item ->
            WideCard(item.artUrl, item.title, item.subtitle, item.progress,
                     onPlay = { player.play(item.item, resume = true) },
                     onOpen = {
                         if (item.movieId >= 0) onOpenMovie(item.movieId) else onOpenEpisode(item.tvshowId, item.episodeId)
                     }, onWatched = {
                         if (item.movieId >= 0) player.setMovieWatched(item.movieId, true)
                         else player.setEpisodeWatched(item.tvshowId, item.episodeId, true)
                     }, width = if (compact) 176.dp else 240.dp)
        }
    }
}

private fun android.content.Context.nextEpisode(hostId: Long, show: Row): NextEpisode? {
    val tvshowId = show.int(MediaContract.TVShows.TVSHOWID)
    return contentResolver.query(
        MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, tvshowId.toLong()),
        arrayOf(MediaContract.Episodes.EPISODEID, MediaContract.Episodes.TITLE, MediaContract.Episodes.SEASON,
                MediaContract.Episodes.EPISODE, MediaContract.Episodes.THUMBNAIL),
        "${MediaContract.Episodes.PLAYCOUNT}=0 AND ${MediaContract.Episodes.SEASON}>0", null,
        "${MediaContract.Episodes.SEASON} ASC, ${MediaContract.Episodes.EPISODE} ASC")?.use { c ->
        if (!c.moveToFirst()) return null
        NextEpisode(tvshowId, c.getInt(0), show.string(MediaContract.TVShows.TITLE), c.getString(1).orEmpty(),
                    "S%02d E%02d".format(c.getInt(2), c.getInt(3)), c.getString(4),
                    show.stringOrNull(MediaContract.TVShows.FANART))
    }
}

@Composable
private fun RowTitle(text: String, compact: Boolean = false) {
    Text(text, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
         modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (compact) 8.dp else 16.dp,
                                     bottom = if (compact) 6.dp else 8.dp))
}

/** A wide card for something to play: tap plays it, a long press offers its details and marking it watched */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(artUrl: String?, title: String, subtitle: String, progress: Float?, onPlay: () -> Unit,
                     onOpen: () -> Unit, onWatched: () -> Unit, width: androidx.compose.ui.unit.Dp = 240.dp) {
    val view = LocalView.current
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.width(width).clip(RoundedCornerShape(20.dp))
               .combinedClickable(onClick = onPlay, onLongClick = {
                   view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                   menu = true
               })) {
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.details)) },
                             leadingIcon = { Icon(Icons.Rounded.Info, null) },
                             onClick = { menu = false; onOpen() })
            DropdownMenuItem(text = { Text(stringResource(R.string.mark_watched_action)) },
                             leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                             onClick = { menu = false; onWatched() })
        }
        Box {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                if (artUrl != null) AsyncImage(model = artUrl, contentDescription = null, contentScale = ContentScale.Crop)
            }
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f), contentColor = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play)) }
            }
            if (progress != null && progress > 0f) {
                LinearProgressIndicator(progress = { progress }, gapSize = 0.dp, drawStopIndicator = {},
                                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                 color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun SmallPoster(url: String?, title: String, onClick: () -> Unit, ratio: Float = 2f / 3f,
                        subtitle: String? = null) {
    Column(Modifier.width(if (ratio >= 1f) 128.dp else 104.dp).clip(RoundedCornerShape(16.dp))
               .clickable(onClick = onClick)) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().aspectRatio(ratio)) {
            if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop)
        }
        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = if (subtitle != null) 1 else 2,
             overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                 color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
}
