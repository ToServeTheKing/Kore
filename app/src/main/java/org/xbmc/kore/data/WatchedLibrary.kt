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

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import com.fasterxml.jackson.databind.JsonNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xbmc.kore.host.HostConnection
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.method.VideoLibrary
import org.xbmc.kore.jsonrpc.type.VideoType
import org.xbmc.kore.provider.MediaContract
import org.xbmc.kore.service.library.LibrarySyncService

/** A movie or an episode in the library */
data class LibraryVideo(val id: Int, val tvshowId: Int = -1) {
    val isMovie get() = tvshowId < 0
}

/** What Kodi knew of a video before it was marked, to be able to put it back */
data class WatchedBefore(val video: LibraryVideo, val playcount: Int, val lastPlayed: String?,
                         val resume: VideoType.Resume?)

/**
 * What's been watched, kept the same in the synced library and on the media center.
 *
 * Marking shows right away and is then sent. In the other direction, [refresh] reads what's watched, and which
 * movies and episodes there are, and changes only what differs: things get watched on the TV too, and a full sync
 * takes too long to run each time.
 */
object WatchedLibrary {
    /** With more new things than this, one full sync is faster than syncing them one by one */
    private const val MAX_SINGLE_MOVIES = 10
    private const val MAX_SINGLE_SHOWS = 5
    private const val MIN_REFRESH_INTERVAL = 5000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pending: Job? = null
    private var lastRefresh = 0L

    private val refreshing = Mutex()
    /** Held while writing to the synced library */
    private val writing = Mutex()
    /** Counts changes made here, as what was read from the media center before one is out of date */
    @Volatile private var edits = 0
    @Volatile private var marking = 0
    /** What was already sent to be synced, so something that never syncs isn't tried over and over */
    private val attempted = HashSet<String>()

    private val _version = MutableStateFlow(0)
    /** Changes whenever what's watched may have, for what's read straight from the media center */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** Refreshes in a moment. Calls in a row, as Kodi sends while it scans its library, make one refresh */
    fun requestRefresh(context: Context, delayMillis: Long = 1500, newConnection: Boolean = false) {
        if (newConnection) attempted.clear()
        val appContext = context.applicationContext
        val sinceLast = SystemClock.elapsedRealtime() - lastRefresh
        pending?.cancel()
        pending = scope.launch {
            delay(maxOf(delayMillis, if (lastRefresh == 0L) 0 else MIN_REFRESH_INTERVAL - sinceLast))
            // On its own, so the next request doesn't cancel it halfway
            scope.launch { refresh(appContext) }
        }
    }

    suspend fun refresh(context: Context) = refreshing.withLock {
        val hostInfo = HostManager.getInstance(context).hostInfo ?: return@withLock
        val connection = HostConnection(hostInfo).apply { setProtocol(HostConnection.PROTOCOL_HTTP) }
        try {
            for (attempt in 1..3) {
                // A sync reads everything anew
                if (LibrarySyncService.isSyncing()) break
                val editsBefore = edits
                val movies = VideoLibrary.GetMovies(VideoType.FieldsMovie.PLAYCOUNT, VideoType.FieldsMovie.LASTPLAYED)
                    .await(connection).items
                val shows = VideoLibrary.GetTVShows(VideoType.FieldsTVShow.PLAYCOUNT, VideoType.FieldsTVShow.LASTPLAYED,
                                                    VideoType.FieldsTVShow.EPISODE, VideoType.FieldsTVShow.WATCHEDEPISODES)
                    .await(connection).items
                val episodes = VideoLibrary.GetEpisodes(null as JsonNode?, VideoType.FieldsEpisode.PLAYCOUNT,
                                                        VideoType.FieldsEpisode.TVSHOWID, VideoType.FieldsEpisode.SEASON)
                    .await(connection)
                val applied = writing.withLock {
                    if (edits != editsBefore || marking > 0 || LibrarySyncService.isSyncing()) false
                    else {
                        withContext(Dispatchers.IO) {
                            refreshMovies(context, hostInfo.id.toLong(), movies)
                            refreshShows(context, hostInfo.id.toLong(), shows, episodes)
                        }
                        true
                    }
                }
                if (applied) break
                delay(1000)
            }
        } catch (e: KodiException) {
            // Not reachable: the next connection refreshes
        } finally {
            connection.disconnect()
            lastRefresh = SystemClock.elapsedRealtime()
            _version.update { it + 1 }
        }
    }

    private fun refreshMovies(context: Context, hostId: Long, remote: List<VideoType.DetailsMovie>) {
        val local = context.rows(MediaContract.Movies.buildMoviesListUri(hostId), MediaContract.Movies.MOVIEID,
                                 MediaContract.Movies.PLAYCOUNT, MediaContract.Movies.LASTPLAYED)
            .associateBy { it.int(MediaContract.Movies.MOVIEID) }
        // Never synced, or nothing there at all, which is more likely a library being rebuilt than an emptied one
        if (local.isEmpty() || remote.isEmpty()) return
        val added = mutableListOf<Int>()
        for (movie in remote) {
            val row = local[movie.movieid]
            if (row == null) {
                added += movie.movieid
            } else if (row.int(MediaContract.Movies.PLAYCOUNT) != movie.playcount ||
                       row.string(MediaContract.Movies.LASTPLAYED) != movie.lastplayed.orEmpty()) {
                context.updateRow(MediaContract.Movies.buildMovieUri(hostId, movie.movieid.toLong()),
                                  MediaContract.Movies.PLAYCOUNT to movie.playcount,
                                  MediaContract.Movies.LASTPLAYED to movie.lastplayed.orEmpty())
            }
        }
        for (id in local.keys - remote.map { it.movieid }.toSet()) {
            context.contentResolver.delete(MediaContract.MovieCast.buildMovieCastListUri(hostId, id.toLong()), null, null)
            context.contentResolver.delete(MediaContract.Movies.buildMovieUri(hostId, id.toLong()), null, null)
        }
        val toSync = added.filter { attempted.add("$hostId/movie/$it") }
        if (toSync.size > MAX_SINGLE_MOVIES) context.syncQuietly(LibrarySyncService.SYNC_ALL_MOVIES)
        else toSync.forEach { context.syncSingle(movieId = it) }
    }

    private fun refreshShows(context: Context, hostId: Long, allRemote: List<VideoType.DetailsTVShow>,
                             remoteEpisodes: List<VideoType.DetailsEpisode>) {
        val local = context.rows(MediaContract.TVShows.buildTVShowsListUri(hostId), MediaContract.TVShows.TVSHOWID,
                                 MediaContract.TVShows.PLAYCOUNT, MediaContract.TVShows.LASTPLAYED,
                                 MediaContract.TVShows.WATCHEDEPISODES)
            .associateBy { it.int(MediaContract.TVShows.TVSHOWID) }
        // The sync leaves out shows without episodes
        val remote = allRemote.filter { it.episode > 0 }
        if (local.isEmpty() || remote.isEmpty() || remoteEpisodes.isEmpty()) return
        val episodesByShow = remoteEpisodes.groupBy { it.tvshowid }
        val changed = mutableListOf<Int>()
        for (show in remote) {
            val row = local[show.tvshowid]
            val episodes = episodesByShow[show.tvshowid].orEmpty()
            val ids = episodes.map { it.episodeid }.toSet()
            val localEpisodes = if (row == null) emptyMap() else
                context.rows(MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, show.tvshowid.toLong()),
                             MediaContract.Episodes.EPISODEID, MediaContract.Episodes.PLAYCOUNT)
                    .associate { it.int(MediaContract.Episodes.EPISODEID) to it.int(MediaContract.Episodes.PLAYCOUNT) }
            if (localEpisodes.keys != ids && attempted.add("$hostId/show/${show.tvshowid}/${ids.hashCode()}")) {
                // New, or with new or removed episodes
                changed += show.tvshowid
                continue
            }
            if (row == null) continue
            for (episode in episodes) {
                val playcount = localEpisodes[episode.episodeid] ?: continue
                if (playcount != episode.playcount) {
                    context.updateRow(MediaContract.Episodes.buildTVShowEpisodeUri(
                        hostId, show.tvshowid.toLong(), episode.episodeid.toLong()),
                                      MediaContract.Episodes.PLAYCOUNT to episode.playcount)
                }
            }
            updateSeasons(context, hostId, show.tvshowid, episodes.groupBy({ it.season }, { it.playcount > 0 }))
            if (row.int(MediaContract.TVShows.WATCHEDEPISODES) != show.watchedepisodes ||
                row.int(MediaContract.TVShows.PLAYCOUNT) != show.playcount ||
                row.string(MediaContract.TVShows.LASTPLAYED) != show.lastplayed.orEmpty()) {
                context.updateRow(MediaContract.TVShows.buildTVShowUri(hostId, show.tvshowid.toLong()),
                                  MediaContract.TVShows.WATCHEDEPISODES to show.watchedepisodes,
                                  MediaContract.TVShows.PLAYCOUNT to show.playcount,
                                  MediaContract.TVShows.LASTPLAYED to show.lastplayed.orEmpty())
            }
        }
        for (id in local.keys - remote.map { it.tvshowid }.toSet()) {
            val show = id.toLong()
            listOf(MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, show),
                   MediaContract.Seasons.buildTVShowSeasonsListUri(hostId, show),
                   MediaContract.TVShowCast.buildTVShowCastListUri(hostId, show),
                   MediaContract.TVShows.buildTVShowUri(hostId, show))
                .forEach { context.contentResolver.delete(it, null, null) }
        }
        if (changed.size > MAX_SINGLE_SHOWS) context.syncQuietly(LibrarySyncService.SYNC_ALL_TVSHOWS)
        else changed.forEach { context.syncSingle(tvshowId = it) }
    }

    /** Updates how many episodes of each season are watched, from whether each episode is */
    private fun updateSeasons(context: Context, hostId: Long, tvshowId: Int, watched: Map<Int, List<Boolean>>) {
        context.rows(MediaContract.Seasons.buildTVShowSeasonsListUri(hostId, tvshowId.toLong()),
                     MediaContract.Seasons.SEASON, MediaContract.Seasons.WATCHEDEPISODES).forEach { row ->
            val season = row.int(MediaContract.Seasons.SEASON)
            val count = watched[season]?.count { it } ?: return@forEach
            if (count != row.int(MediaContract.Seasons.WATCHEDEPISODES)) {
                context.updateRow(MediaContract.Seasons.buildTVShowSeasonUri(hostId, tvshowId.toLong(), season.toLong()),
                                  MediaContract.Seasons.WATCHEDEPISODES to count)
            }
        }
    }

    /** The synced episodes of a show, or of one of its seasons */
    suspend fun episodes(context: Context, tvshowId: Int, season: Int? = null): List<LibraryVideo> =
        withContext(Dispatchers.IO) {
            val hostId = context.currentHostId()
            context.rows(if (season == null) MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, tvshowId.toLong())
                         else MediaContract.Episodes.buildTVShowSeasonEpisodesListUri(hostId, tvshowId.toLong(),
                                                                                      season.toLong()),
                         MediaContract.Episodes.EPISODEID)
                .map { LibraryVideo(it.int(MediaContract.Episodes.EPISODEID), tvshowId) }
        }

    /**
     * Marks videos, all movies or all of one show, as watched or not. Returns those that changed as they were
     * before, for [restore]. If the media center refuses, what it didn't take is put back
     */
    suspend fun setWatched(context: Context, videos: List<LibraryVideo>, watched: Boolean): List<WatchedBefore> {
        val connection = HostManager.getInstance(context).connection
        return change(context, videos.associateWith { if (watched) 1 else 0 }) {
            val before = videosBefore(connection, videos)
                // Marking as watched also ends one left halfway
                .filter { (it.playcount > 0) != watched || (watched && (it.resume?.position ?: 0.0) > 0) }
            before.forEach {
                send(connection, it.video, if (watched) maxOf(1, it.playcount) else 0, null,
                     if (watched && (it.resume?.position ?: 0.0) > 0) VideoType.Resume(0.0, 0.0) else null)
            }
            before
        }
    }

    /** Puts videos back to how they were before [setWatched] */
    suspend fun restore(context: Context, before: List<WatchedBefore>) {
        val connection = HostManager.getInstance(context).connection
        change(context, before.associate { it.video to it.playcount }) {
            before.forEach {
                send(connection, it.video, it.playcount, it.lastPlayed?.takeIf(String::isNotBlank),
                     it.resume?.takeIf { resume -> resume.position > 0 })
            }
        }
    }

    private suspend fun <T> change(context: Context, playcounts: Map<LibraryVideo, Int>, send: suspend () -> T): T {
        val hostId = context.currentHostId()
        marking++
        edits++
        try {
            val previous = writing.withLock { writePlaycounts(context, hostId, playcounts) }
            try {
                return send()
            } catch (e: KodiException) {
                writing.withLock { writePlaycounts(context, hostId, previous) }
                // Some may have been taken before the error: read what is so
                requestRefresh(context)
                throw e
            }
        } finally {
            marking--
            edits++
            _version.update { it + 1 }
        }
    }

    /** Writes to the synced library, returning what was there */
    private suspend fun writePlaycounts(context: Context, hostId: Long, playcounts: Map<LibraryVideo, Int>) =
        withContext(Dispatchers.IO) {
            val previous = HashMap<LibraryVideo, Int>()
            playcounts.forEach { (video, playcount) ->
                val uri = if (video.isMovie) MediaContract.Movies.buildMovieUri(hostId, video.id.toLong())
                          else MediaContract.Episodes.buildTVShowEpisodeUri(hostId, video.tvshowId.toLong(), video.id.toLong())
                // Both tables name the column the same
                val row = context.rows(uri, MediaContract.Movies.PLAYCOUNT).firstOrNull() ?: return@forEach
                previous[video] = row.int(MediaContract.Movies.PLAYCOUNT)
                if (previous[video] != playcount) context.updateRow(uri, MediaContract.Movies.PLAYCOUNT to playcount)
            }
            playcounts.keys.filter { !it.isMovie }.map { it.tvshowId }.distinct().forEach { tvshowId ->
                val bySeason = context.rows(MediaContract.Episodes.buildTVShowEpisodesListUri(hostId, tvshowId.toLong()),
                                            MediaContract.Episodes.SEASON, MediaContract.Episodes.PLAYCOUNT)
                    .groupBy({ it.int(MediaContract.Episodes.SEASON) }, { it.int(MediaContract.Episodes.PLAYCOUNT) > 0 })
                updateSeasons(context, hostId, tvshowId, bySeason)
                val all = bySeason.values.flatten()
                if (all.isNotEmpty()) {
                    context.updateRow(MediaContract.TVShows.buildTVShowUri(hostId, tvshowId.toLong()),
                                      MediaContract.TVShows.WATCHEDEPISODES to all.count { it },
                                      MediaContract.TVShows.PLAYCOUNT to if (all.all { it }) 1 else 0)
                }
            }
            previous
        }

    private suspend fun videosBefore(connection: HostConnection?, videos: List<LibraryVideo>): List<WatchedBefore> {
        val single = videos.singleOrNull()
        val wanted = videos.associateBy { it.id }
        return when {
            videos.isEmpty() -> emptyList()
            videos.first().isMovie -> videos.map {
                val movie = VideoLibrary.GetMovieDetails(it.id, VideoType.FieldsMovie.PLAYCOUNT,
                                                         VideoType.FieldsMovie.LASTPLAYED, VideoType.FieldsMovie.RESUME)
                    .await(connection)
                WatchedBefore(it, movie.playcount, movie.lastplayed, movie.resume)
            }
            single != null -> listOf(
                VideoLibrary.GetEpisodeDetails(single.id, VideoType.FieldsEpisode.PLAYCOUNT,
                                               VideoType.FieldsEpisode.LASTPLAYED, VideoType.FieldsEpisode.RESUME)
                    .await(connection))
                .map { WatchedBefore(single, it.playcount, it.lastplayed, it.resume) }
            else -> VideoLibrary.GetEpisodes(videos.first().tvshowId, VideoType.FieldsEpisode.PLAYCOUNT,
                                             VideoType.FieldsEpisode.LASTPLAYED, VideoType.FieldsEpisode.RESUME)
                .await(connection)
                .mapNotNull { e -> wanted[e.episodeid]?.let { WatchedBefore(it, e.playcount, e.lastplayed, e.resume) } }
        }
    }

    private suspend fun send(connection: HostConnection?, video: LibraryVideo, playcount: Int, lastPlayed: String?,
                             resume: VideoType.Resume?) {
        if (video.isMovie) VideoLibrary.SetMovieDetails(video.id, playcount, lastPlayed, resume).await(connection)
        else VideoLibrary.SetEpisodeDetails(video.id, playcount, lastPlayed, resume).await(connection)
    }

    private fun Context.rows(uri: Uri, vararg columns: String): List<Row> =
        contentResolver.query(uri, columns, null, null, null)?.use { it.toRows() } ?: emptyList()

    private fun Context.updateRow(uri: Uri, vararg values: Pair<String, Any>) {
        contentResolver.update(uri, ContentValues().apply {
            values.forEach { (column, value) -> if (value is Int) put(column, value) else put(column, value.toString()) }
        }, null, null)
    }

    private fun Context.syncQuietly(syncType: String) = startSync(
        Intent(this, LibrarySyncService::class.java).putExtra(syncType, true)
            .putExtra(LibrarySyncService.SYNC_ITEM_PARAMS,
                      Bundle().apply { putBoolean(LibrarySyncService.SILENT_SYNC, true) }))
}
