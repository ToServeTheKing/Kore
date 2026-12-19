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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.xbmc.kore.R
import org.xbmc.kore.ui.compose.components.posterKey
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.Row
import org.xbmc.kore.data.currentHostId
import org.xbmc.kore.data.imageUrl
import org.xbmc.kore.data.rememberQuery
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.provider.MediaContract

@Composable
fun MovieDetailScreen(movieId: Int, player: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val rows = rememberQuery(MediaContract.Movies.buildMovieUri(hostId, movieId.toLong())).value
    val cast = rememberQuery(MediaContract.MovieCast.buildMovieCastListUri(hostId, movieId.toLong()),
                             sortOrder = "${MediaContract.MovieCast.ORDER} ASC").value
    val movie = rows?.firstOrNull()
    if (movie == null) {
        LoadingOrGone(rows == null)
        return
    }

    val item = PlaylistType.Item().apply { movieid = movieId }
    val watched = movie.int(MediaContract.Movies.PLAYCOUNT) > 0
    val minutes = movie.int(MediaContract.Movies.RUNTIME) / 60
    val resume = rememberResumePoint(player, movieId = movieId, playcount = movie.int(MediaContract.Movies.PLAYCOUNT))
    val detailListState = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = detailListState, contentPadding = PaddingValues(bottom = 24.dp),
               verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ArtHeader(
                fanartUrl = context.imageUrl(movie.stringOrNull(MediaContract.Movies.FANART)),
                posterUrl = context.imageUrl(movie.stringOrNull(MediaContract.Movies.POSTER)),
                title = movie.string(MediaContract.Movies.TITLE),
                lines = listOf(
                    listOfNotNull(movie.int(MediaContract.Movies.YEAR).takeIf { it > 0 }?.toString(),
                                  minutes.takeIf { it > 0 }?.let { stringResource(R.string.minutes_abbrev, it.toString()) },
                                  movie.stringOrNull(MediaContract.Movies.MPAA)).joinToString(" · "),
                    RatingLine(movie.double(MediaContract.Movies.RATING), movie.stringOrNull(MediaContract.Movies.VOTES)),
                ),
                onBack = onBack,
                sharedKey = posterKey("movie", movieId),
            )
        }
        item {
            DetailActions(stringResource(R.string.play), player, item, PlaylistType.GetPlaylistsReturnType.VIDEO,
                          watched = watched, onWatched = { player.setMovieWatched(movieId, it) },
                          resumeSeconds = resume)
        }
        movie.stringOrNull(MediaContract.Movies.TAGLINE)?.let { item { Tagline(it, Modifier.padding(horizontal = 16.dp)) } }
        movie.stringOrNull(MediaContract.Movies.PLOT)?.let {
            item { ExpandableText(it, Modifier.padding(horizontal = 16.dp)) }
        }
        item { GenreChips(movie.string(MediaContract.Movies.GENRES)) }
        item {
            CastRow(cast.orEmpty().map {
                CastMember(it.string(MediaContract.MovieCast.NAME), it.string(MediaContract.MovieCast.ROLE),
                           context.imageUrl(it.stringOrNull(MediaContract.MovieCast.THUMBNAIL)))
            })
        }
        item {
            Facts(listOf(
                stringResource(R.string.director) to movie.string(MediaContract.Movies.DIRECTOR),
                stringResource(R.string.writers) to movie.string(MediaContract.Movies.WRITERS),
                stringResource(R.string.studio).trimEnd(':') to movie.string(MediaContract.Movies.STUDIOS),
                stringResource(R.string.video) to videoInfo(movie),
                stringResource(R.string.audio) to audioInfo(movie),
                stringResource(R.string.subtitles) to movie.string(MediaContract.Movies.SUBTITLES_LANGUAGES),
            ))
        }
    }
    StatusBarScrim(detailListState)
}

internal fun videoInfo(row: Row, width: String = MediaContract.Movies.VIDEO_WIDTH,
                       height: String = MediaContract.Movies.VIDEO_HEIGHT,
                       codec: String = MediaContract.Movies.VIDEO_CODEC): String {
    val w = row.int(width)
    val h = row.int(height)
    return listOfNotNull(if (w > 0 && h > 0) "${w}×$h" else null,
                         row.stringOrNull(codec)?.uppercase()).joinToString(" · ")
}

internal fun audioInfo(row: Row, codec: String = MediaContract.Movies.AUDIO_CODEC,
                       channels: String = MediaContract.Movies.AUDIO_CHANNELS,
                       languages: String = MediaContract.Movies.AUDIO_LANGUAGE): String {
    val ch = row.int(channels)
    return listOfNotNull(row.stringOrNull(codec)?.uppercase(),
                         when (ch) { 0 -> null; 1 -> "Mono"; 2 -> "Stereo"; else -> "${ch - 1}.1" },
                         row.stringOrNull(languages)).joinToString(" · ")
}

/** While the item loads, a loading indicator; if it isn't in the library (any more), nothing */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LoadingOrGone(loading: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (loading) ContainedLoadingIndicator()
    }
}
