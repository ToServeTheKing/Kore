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
package org.xbmc.kore.ui.compose.details

import androidx.compose.foundation.lazy.rememberLazyListState
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.xbmc.kore.R
import org.xbmc.kore.ui.compose.components.posterKey
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.Row
import org.xbmc.kore.data.currentHostId
import org.xbmc.kore.data.imageUrl
import org.xbmc.kore.data.rememberQuery
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.provider.MediaContract
import org.xbmc.kore.ui.compose.components.groupItemShape

private fun episodeCode(season: Int, episode: Int) = "S%02d E%02d".format(season, episode)

private fun Row.episodeItem() = PlaylistType.Item().apply { episodeid = int(MediaContract.Episodes.EPISODEID) }

@Composable
fun TvShowDetailScreen(tvshowId: Int, player: PlayerViewModel, onBack: () -> Unit, onEpisode: (Int) -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val rows = rememberQuery(MediaContract.TVShows.buildTVShowUri(hostId, tvshowId.toLong())).value
    val seasons = rememberQuery(MediaContract.Seasons.buildTVShowSeasonsListUri(hostId, tvshowId.toLong()),
                                sortOrder = "${MediaContract.Seasons.SEASON} ASC").value
    val cast = rememberQuery(MediaContract.TVShowCast.buildTVShowCastListUri(hostId, tvshowId.toLong()),
                             sortOrder = "${MediaContract.TVShowCast.ORDER} ASC").value
    // The first unwatched episode, to continue the show
    val next = rememberQuery(MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, tvshowId.toLong()),
                             selection = "${MediaContract.Episodes.PLAYCOUNT}=0 AND ${MediaContract.Episodes.SEASON}>0",
                             sortOrder = "${MediaContract.Episodes.SEASON} ASC, ${MediaContract.Episodes.EPISODE} ASC")
        .value?.firstOrNull()
    // The season shown inline: the one picked, else the one of the next episode, else the first
    var picked by rememberSaveable(tvshowId) { mutableStateOf<Int?>(null) }
    // The season the page opened on stays while the show reloads (after marking an episode, it syncs again)
    var opened by rememberSaveable(tvshowId) { mutableStateOf<Int?>(null) }
    val fallback = next?.int(MediaContract.Episodes.SEASON) ?: seasons?.firstOrNull()?.int(MediaContract.Seasons.SEASON)
    if (opened == null && fallback != null && (next != null || seasons?.isNotEmpty() == true)) opened = fallback
    val selectedSeason = picked ?: opened ?: fallback ?: -1
    val seasonEpisodes = rememberQuery(
        MediaContract.Episodes.buildTVShowSeasonEpisodesListUri(hostId, tvshowId.toLong(), selectedSeason.toLong()),
        sortOrder = "${MediaContract.Episodes.EPISODE} ASC").value.orEmpty()
    val show = rows?.firstOrNull()
    if (show == null) {
        LoadingOrGone(rows == null)
        return
    }

    val episodes = show.int(MediaContract.TVShows.EPISODE)
    val watchedEpisodes = show.int(MediaContract.TVShows.WATCHEDEPISODES)
    val detailListState = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = detailListState, contentPadding = PaddingValues(bottom = 24.dp),
               verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ArtHeader(
                fanartUrl = context.imageUrl(show.stringOrNull(MediaContract.TVShows.FANART)),
                posterUrl = context.imageUrl(show.stringOrNull(MediaContract.TVShows.POSTER)),
                title = show.string(MediaContract.TVShows.TITLE),
                lines = listOf(
                    listOfNotNull(show.stringOrNull(MediaContract.TVShows.PREMIERED)?.take(4),
                                  show.stringOrNull(MediaContract.TVShows.STUDIO),
                                  show.stringOrNull(MediaContract.TVShows.MPAA)).joinToString(" · "),
                    RatingLine(show.double(MediaContract.TVShows.RATING), show.stringOrNull(MediaContract.TVShows.VOTES)),
                ),
                onBack = onBack,
                sharedKey = posterKey("tvshow", tvshowId),
            )
        }
        if (episodes > 0) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    val allWatched = watchedEpisodes >= episodes
                    WatchedLine(stringResource(R.string.episodes_watched_progress, watchedEpisodes, episodes),
                                stringResource(if (allWatched) R.string.mark_show_unwatched else R.string.mark_show_watched),
                                onClick = { player.setShowWatched(tvshowId, !allWatched) })
                    LinearProgressIndicator(progress = { watchedEpisodes.toFloat() / episodes },
                                            modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (next != null) {
            item {
                val code = episodeCode(next.int(MediaContract.Episodes.SEASON), next.int(MediaContract.Episodes.EPISODE))
                val nextResume = rememberResumePoint(player, episodeId = next.int(MediaContract.Episodes.EPISODEID))
                DetailActions(stringResource(R.string.play_next_episode, code), player, next.episodeItem(),
                              PlaylistType.GetPlaylistsReturnType.VIDEO, watched = null, onWatched = {},
                              resumeSeconds = nextResume)
                Text(next.string(MediaContract.Episodes.TITLE), style = MaterialTheme.typography.bodyMedium,
                     color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                     modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                         .clickable { onEpisode(next.int(MediaContract.Episodes.EPISODEID)) })
            }
        }
        show.stringOrNull(MediaContract.TVShows.PLOT)?.let {
            item { ExpandableText(it, Modifier.padding(horizontal = 16.dp)) }
        }
        item { GenreChips(show.string(MediaContract.TVShows.GENRES)) }
        if (!seasons.isNullOrEmpty()) {
            item(key = "seasons") {
                SectionTitle(stringResource(R.string.seasons))
                // Pick a season; its episodes are listed right below
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons) { season ->
                        val number = season.int(MediaContract.Seasons.SEASON)
                        val count = season.int(MediaContract.Seasons.EPISODE)
                        val watched = season.int(MediaContract.Seasons.WATCHEDEPISODES)
                        FilterChip(
                            selected = number == selectedSeason,
                            onClick = { picked = number },
                            label = {
                                Text(season.stringOrNull(MediaContract.Seasons.LABEL)
                                         ?: stringResource(R.string.season_number, number))
                            },
                            leadingIcon = if (count > 0 && watched >= count) {
                                { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else null,
                        )
                    }
                }
                seasons.firstOrNull { it.int(MediaContract.Seasons.SEASON) == selectedSeason }?.let { season ->
                    SeasonWatchedLine(season, tvshowId, player, Modifier.padding(horizontal = 16.dp))
                }
            }
            itemsIndexed(seasonEpisodes, key = { _, it -> "episode-" + it.int(MediaContract.Episodes.EPISODEID) }) { index, episode ->
                EpisodeRow(episode, groupItemShape(index, seasonEpisodes.size),
                           onClick = { onEpisode(episode.int(MediaContract.Episodes.EPISODEID)) },
                           onPlay = { player.play(episode.episodeItem()) },
                           onWatched = { player.setEpisodeWatched(tvshowId, episode.int(MediaContract.Episodes.EPISODEID), it) },
                           onQueue = { player.queue(episode.episodeItem(), PlaylistType.GetPlaylistsReturnType.VIDEO) },
                           modifier = Modifier.padding(horizontal = 16.dp).animateItem())
            }
        }
        item {
            CastRow(cast.orEmpty().map {
                CastMember(it.string(MediaContract.TVShowCast.NAME), it.string(MediaContract.TVShowCast.ROLE),
                           context.imageUrl(it.stringOrNull(MediaContract.TVShowCast.THUMBNAIL)))
            })
        }
    }
    StatusBarScrim(detailListState)
}

/** A season's episodes */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeasonScreen(tvshowId: Int, season: Int, player: PlayerViewModel, onBack: () -> Unit, onEpisode: (Int) -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val seasonRow = rememberQuery(MediaContract.Seasons.buildTVShowSeasonUri(hostId, tvshowId.toLong(), season.toLong()))
        .value?.firstOrNull()
    val episodes = rememberQuery(
        MediaContract.Episodes.buildTVShowSeasonEpisodesListUri(hostId, tvshowId.toLong(), season.toLong()),
        sortOrder = "${MediaContract.Episodes.EPISODE} ASC").value

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(seasonRow?.stringOrNull(MediaContract.Seasons.LABEL)
                                 ?: stringResource(R.string.season_number, season), maxLines = 1)
                        seasonRow?.stringOrNull(MediaContract.Seasons.SHOWTITLE)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium,
                                 color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        if (episodes == null) {
            LoadingOrGone(true)
            return@Scaffold
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(),
                                                  bottom = 24.dp),
                   verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (seasonRow != null) item { SeasonWatchedLine(seasonRow, tvshowId, player) }
            itemsIndexed(episodes) { index, episode ->
                EpisodeRow(episode, groupItemShape(index, episodes.size),
                           onClick = { onEpisode(episode.int(MediaContract.Episodes.EPISODEID)) },
                           onPlay = { player.play(episode.episodeItem()) },
                           onWatched = { player.setEpisodeWatched(tvshowId, episode.int(MediaContract.Episodes.EPISODEID), it) },
                           onQueue = { player.queue(episode.episodeItem(), PlaylistType.GetPlaylistsReturnType.VIDEO) })
            }
        }
    }
}

/** How many episodes were watched, and a button to mark all of them, or none */
@Composable
private fun WatchedLine(text: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
             modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun SeasonWatchedLine(season: Row, tvshowId: Int, player: PlayerViewModel, modifier: Modifier = Modifier) {
    val count = season.int(MediaContract.Seasons.EPISODE)
    val watched = season.int(MediaContract.Seasons.WATCHEDEPISODES)
    if (count == 0) return
    WatchedLine(stringResource(R.string.episodes_watched_progress, watched, count),
                stringResource(if (watched >= count) R.string.mark_season_unwatched else R.string.mark_season_watched),
                onClick = {
                    player.setShowWatched(tvshowId, watched < count, season = season.int(MediaContract.Seasons.SEASON))
                }, modifier = modifier)
}

/** An episode: tap opens it, swipe right to mark it watched (or not), swipe left to queue it */
@Composable
private fun EpisodeRow(episode: Row, shape: RoundedCornerShape, onClick: () -> Unit, onPlay: () -> Unit,
                       onWatched: (Boolean) -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val watched = episode.int(MediaContract.Episodes.PLAYCOUNT) > 0
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        onDismiss = { value ->
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            if (value == SwipeToDismissBoxValue.StartToEnd) onWatched(!watched) else onQueue()
            // The row stays: the swipe is an action, not a removal
            scope.launch { dismissState.reset() }
        },
        backgroundContent = {
            val toEnd = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(Modifier.fillMaxSize().clip(shape)
                    .background(if (toEnd) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                Icon(if (toEnd) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.PlaylistAdd,
                     stringResource(when {
                         !toEnd -> R.string.queue_action
                         watched -> R.string.mark_unwatched_action
                         else -> R.string.mark_watched_action
                     }))
            }
        },
        modifier = modifier,
    ) {
        EpisodeRowContent(episode, shape, watched, onClick, onPlay)
    }
}

@Composable
private fun EpisodeRowContent(episode: Row, shape: RoundedCornerShape, watched: Boolean, onClick: () -> Unit,
                              onPlay: () -> Unit) {
    val context = LocalContext.current
    val minutes = episode.int(MediaContract.Episodes.RUNTIME) / 60
    ListItem(
        headlineContent = {
            Text("${episode.int(MediaContract.Episodes.EPISODE)}. ${episode.string(MediaContract.Episodes.TITLE)}",
                 maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Text(listOfNotNull(episode.stringOrNull(MediaContract.Episodes.FIRSTAIRED),
                               minutes.takeIf { it > 0 }?.let { stringResource(R.string.minutes_abbrev, it.toString()) })
                     .joinToString(" · "))
        },
        leadingContent = {
            Box {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.width(112.dp).aspectRatio(16f / 9f)) {
                    context.imageUrl(episode.stringOrNull(MediaContract.Episodes.THUMBNAIL))?.let {
                        AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop)
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    watched, Modifier.align(Alignment.TopEnd).padding(4.dp),
                    enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn(), exit = scaleOut() + fadeOut(),
                ) {
                    Icon(Icons.Rounded.CheckCircle, stringResource(R.string.watched_status),
                         tint = MaterialTheme.colorScheme.primary,
                         // A backing disc, so it shows on dark artwork too
                         modifier = Modifier.size(20.dp).background(MaterialTheme.colorScheme.surface, CircleShape))
                }
            }
        },
        trailingContent = {
            IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play)) }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clip(shape).clickable(onClick = onClick),
    )
}

@Composable
fun EpisodeDetailScreen(tvshowId: Int, episodeId: Int, player: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val rows = rememberQuery(MediaContract.Episodes.buildTVShowEpisodeUri(hostId, tvshowId.toLong(), episodeId.toLong())).value
    val episode = rows?.firstOrNull()
    if (episode == null) {
        LoadingOrGone(rows == null)
        return
    }
    val item = episode.episodeItem()
    val resume = rememberResumePoint(player, episodeId = episodeId,
                                     playcount = episode.int(MediaContract.Episodes.PLAYCOUNT))
    val minutes = episode.int(MediaContract.Episodes.RUNTIME) / 60
    val detailListState = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = detailListState, contentPadding = PaddingValues(bottom = 24.dp),
               verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ArtHeader(
                fanartUrl = context.imageUrl(episode.stringOrNull(MediaContract.Episodes.THUMBNAIL)
                                                 ?: episode.stringOrNull(MediaContract.Episodes.FANART)),
                posterUrl = null,
                title = episode.string(MediaContract.Episodes.TITLE),
                lines = listOf(
                    listOfNotNull(episode.stringOrNull(MediaContract.Episodes.SHOWTITLE),
                                  episodeCode(episode.int(MediaContract.Episodes.SEASON),
                                              episode.int(MediaContract.Episodes.EPISODE))).joinToString(" · "),
                    listOfNotNull(episode.stringOrNull(MediaContract.Episodes.FIRSTAIRED),
                                  minutes.takeIf { it > 0 }?.let { stringResource(R.string.minutes_abbrev, it.toString()) })
                        .joinToString(" · "),
                    RatingLine(episode.double(MediaContract.Episodes.RATING), episode.stringOrNull(MediaContract.Episodes.VOTES)),
                ),
                onBack = onBack,
            )
        }
        item {
            DetailActions(stringResource(R.string.play), player, item, PlaylistType.GetPlaylistsReturnType.VIDEO,
                          watched = episode.int(MediaContract.Episodes.PLAYCOUNT) > 0,
                          onWatched = { player.setEpisodeWatched(tvshowId, episodeId, it) },
                          resumeSeconds = resume)
        }
        episode.stringOrNull(MediaContract.Episodes.PLOT)?.let {
            item { ExpandableText(it, Modifier.padding(horizontal = 16.dp), collapsedLines = 6) }
        }
        item {
            Facts(listOf(
                stringResource(R.string.director) to episode.string(MediaContract.Episodes.DIRECTOR),
                stringResource(R.string.writers) to episode.string(MediaContract.Episodes.WRITER),
                stringResource(R.string.video) to videoInfo(episode, MediaContract.Episodes.VIDEO_WIDTH,
                                                            MediaContract.Episodes.VIDEO_HEIGHT,
                                                            MediaContract.Episodes.VIDEO_CODEC),
                stringResource(R.string.audio) to audioInfo(episode, MediaContract.Episodes.AUDIO_CODEC,
                                                            MediaContract.Episodes.AUDIO_CHANNELS,
                                                            MediaContract.Episodes.AUDIO_LANGUAGE),
                stringResource(R.string.subtitles) to episode.string(MediaContract.Episodes.SUBTITLES_LANGUAGES),
            ))
        }
    }
    StatusBarScrim(detailListState)
}
