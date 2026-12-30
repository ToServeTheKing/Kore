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
package org.xbmc.kore.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.method.VideoLibrary
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.jsonrpc.type.VideoType

/**
 * Movies and episodes started but not finished, most recently played first, from the current media center
 * @throws KodiException if neither could be read, which isn't the same as there being none
 */
suspend fun loadInProgress(hostManager: HostManager): List<InProgressItem> = coroutineScope {
    val movies = async { attempt { moviesInProgress(hostManager) } }
    val episodes = async { attempt { episodesInProgress(hostManager) } }
    val results = listOf(movies.await(), episodes.await())
    if (results.all { it.isFailure }) results.first().getOrThrow()
    results.flatMap { it.getOrDefault(emptyList()) }.sortedByDescending { it.lastPlayed }
}

private inline fun <T> attempt(load: () -> T): Result<T> = try {
    Result.success(load())
} catch (e: KodiException) {
    Result.failure(e)
}

private suspend fun moviesInProgress(hostManager: HostManager): List<InProgressItem> {
    val connection = hostManager.connection
    val hostInfo = hostManager.hostInfo
    return VideoLibrary.GetMovies(VideoLibrary.GetMovies.inProgressFilter(), VideoType.FieldsMovie.TITLE,
                           VideoType.FieldsMovie.YEAR, VideoType.FieldsMovie.ART, VideoType.FieldsMovie.THUMBNAIL,
                           VideoType.FieldsMovie.RESUME, VideoType.FieldsMovie.LASTPLAYED)
        .await(connection).items
        .sortedByDescending { it.lastplayed.orEmpty() }
        .map { movie ->
            InProgressItem(movie.title ?: movie.label ?: "", if (movie.year > 0) movie.year.toString() else "",
                           hostInfo?.getImageUrl(movie.art?.fanart ?: movie.fanart ?: movie.thumbnail),
                           movie.resume?.let { if (it.total > 0) (it.position / it.total).toFloat() else 0f } ?: 0f,
                           PlaylistType.Item().apply { movieid = movie.movieid }, movieId = movie.movieid,
                           lastPlayed = movie.lastplayed.orEmpty(), secondsLeft = secondsLeft(movie.resume))
        }
}

/** Episodes started but not finished, most recently played first */
private suspend fun episodesInProgress(hostManager: HostManager): List<InProgressItem> {
    val connection = hostManager.connection
    val hostInfo = hostManager.hostInfo
    return VideoLibrary.GetEpisodes(VideoLibrary.GetMovies.inProgressFilter(), VideoType.FieldsEpisode.TITLE,
                             VideoType.FieldsEpisode.SHOWTITLE, VideoType.FieldsEpisode.SEASON,
                             VideoType.FieldsEpisode.EPISODE, VideoType.FieldsEpisode.THUMBNAIL,
                             VideoType.FieldsEpisode.RESUME, VideoType.FieldsEpisode.TVSHOWID,
                             VideoType.FieldsEpisode.LASTPLAYED)
        .await(connection)
        .sortedByDescending { it.lastplayed.orEmpty() }
        .map { episode ->
            InProgressItem(episode.title ?: episode.label ?: "",
                           listOfNotNull(episode.showtitle, "S%02d E%02d".format(episode.season, episode.episode))
                               .joinToString(" · "),
                           hostInfo?.getImageUrl(episode.thumbnail),
                           episode.resume?.let { if (it.total > 0) (it.position / it.total).toFloat() else 0f } ?: 0f,
                           PlaylistType.Item().apply { episodeid = episode.episodeid },
                           tvshowId = episode.tvshowid, episodeId = episode.episodeid,
                           lastPlayed = episode.lastplayed.orEmpty(), secondsLeft = secondsLeft(episode.resume))
        }
}

private fun secondsLeft(resume: VideoType.Resume?): Int =
    if (resume == null || resume.total <= 0) 0 else (resume.total - resume.position).toInt().coerceAtLeast(0)
