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

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.xbmc.kore.R
import org.xbmc.kore.Settings
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.event.MediaSyncEvent
import org.xbmc.kore.provider.MediaContract
import org.xbmc.kore.provider.MediaDatabase
import org.xbmc.kore.service.library.LibrarySyncService
import org.xbmc.kore.ui.AbstractFragment

/** The library sections shown in the new screens */
enum class LibrarySection(
    val syncType: String,
    /** Poster aspect ratio: video posters are tall, music covers square */
    val posterRatio: Float,
    val hasWatchedFilter: Boolean,
    val sortPref: String?,
    val defaultSort: Int,
    val sorts: List<LibrarySort>,
) {
    MOVIES(LibrarySyncService.SYNC_ALL_MOVIES, 2f / 3f, true, Settings.KEY_PREF_MOVIES_SORT_ORDER,
           Settings.DEFAULT_PREF_MOVIES_SORT_ORDER,
           listOf(LibrarySort.NAME, LibrarySort.DATE_ADDED, LibrarySort.LAST_PLAYED, LibrarySort.RATING,
                  LibrarySort.YEAR, LibrarySort.LENGTH)),
    TV_SHOWS(LibrarySyncService.SYNC_ALL_TVSHOWS, 2f / 3f, true, Settings.KEY_PREF_TVSHOWS_SORT_ORDER,
             Settings.DEFAULT_PREF_TVSHOWS_SORT_ORDER,
             listOf(LibrarySort.NAME, LibrarySort.DATE_ADDED, LibrarySort.LAST_PLAYED, LibrarySort.RATING,
                    LibrarySort.YEAR)),
    ALBUMS(LibrarySyncService.SYNC_ALL_MUSIC, 1f, false, Settings.KEY_PREF_ALBUMS_SORT_ORDER,
           Settings.DEFAULT_PREF_ALBUMS_SORT_ORDER,
           listOf(LibrarySort.ALBUM, LibrarySort.ARTIST, LibrarySort.ARTIST_YEAR, LibrarySort.YEAR)),
    ARTISTS(LibrarySyncService.SYNC_ALL_MUSIC, 1f, false, null, Settings.SORT_BY_NAME, emptyList()),
}

/** Sort orders, with the ids the existing settings store */
enum class LibrarySort(val settingsId: Int, @StringRes val label: Int) {
    NAME(Settings.SORT_BY_NAME, R.string.sort_by_name),
    DATE_ADDED(Settings.SORT_BY_DATE_ADDED, R.string.sort_by_date_added),
    LAST_PLAYED(Settings.SORT_BY_LAST_PLAYED, R.string.sort_by_last_played),
    RATING(Settings.SORT_BY_RATING, R.string.sort_by_rating),
    YEAR(Settings.SORT_BY_YEAR, R.string.sort_by_year),
    LENGTH(Settings.SORT_BY_LENGTH, R.string.sort_by_length),
    ALBUM(Settings.SORT_BY_ALBUM, R.string.sort_by_album),
    ARTIST(Settings.SORT_BY_ARTIST, R.string.sort_by_artist),
    ARTIST_YEAR(Settings.SORT_BY_ARTIST_YEAR, R.string.sort_by_artist_and_year),
}

data class LibraryItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val watched: Boolean = false,
    /** Share of episodes watched, for TV shows */
    val progress: Float? = null,
    /** What the existing details screens expect, see [AbstractFragment.DataHolder] */
    val details: Bundle,
)

data class LibraryQuery(val search: String = "", val hideWatched: Boolean = false, val sort: LibrarySort,
                        val genre: String? = null, val decade: Int? = null) {
    val filtered get() = genre != null || decade != null
}

/** What the movie filters can offer: the library's genres and decades */
data class LibraryFacets(val genres: List<String> = emptyList(), val decades: List<Int> = emptyList())

data class LibraryState(
    val items: List<LibraryItem> = emptyList(),
    val loaded: Boolean = false,
    val syncing: Boolean = false,
)

/** One library section's list, read from the local database the library sync fills */
@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class LibraryViewModel(application: Application, val section: LibrarySection) : AndroidViewModel(application) {
    private val context: Context get() = getApplication()
    private val prefs = PreferenceManager.getDefaultSharedPreferences(application)
    private val hostManager = HostManager.getInstance(application)
    private val hostId: Long get() = (hostManager.hostInfo?.id ?: -1).toLong()

    private val _query = MutableStateFlow(LibraryQuery(
        hideWatched = when (section) {
            LibrarySection.MOVIES -> prefs.getBoolean(Settings.KEY_PREF_MOVIES_FILTER_HIDE_WATCHED,
                                                      Settings.DEFAULT_PREF_MOVIES_FILTER_HIDE_WATCHED)
            LibrarySection.TV_SHOWS -> prefs.getBoolean(Settings.KEY_PREF_TVSHOWS_FILTER_HIDE_WATCHED,
                                                        Settings.DEFAULT_PREF_TVSHOWS_FILTER_HIDE_WATCHED)
            else -> false
        },
        sort = section.sortPref?.let { pref ->
            val id = prefs.getInt(pref, section.defaultSort)
            section.sorts.firstOrNull { it.settingsId == id }
        } ?: section.sorts.firstOrNull() ?: LibrarySort.NAME,
    ))
    val query: StateFlow<LibraryQuery> = _query.asStateFlow()

    private val syncing = MutableStateFlow(false)
    private var hostIdShown = hostId

    val state: StateFlow<LibraryState> =
        combine(_query.debounce { if (it.search.isEmpty()) 0 else 200 }, databaseChanges()) { query, _ -> query }
            .mapLatest { query -> load(query) }
            .flowOn(Dispatchers.IO)
            .combine(syncing) { items, syncing -> LibraryState(items, loaded = true, syncing = syncing) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryState())

    private val syncListener = object {
        @Subscribe(threadMode = ThreadMode.MAIN)
        fun onEvent(event: MediaSyncEvent) {
            if (event.syncType == section.syncType) syncing.value = false
        }
    }

    init {
        EventBus.getDefault().register(syncListener)
    }

    override fun onCleared() {
        EventBus.getDefault().unregister(syncListener)
    }

    fun setSearch(search: String) = _query.update { it.copy(search = search) }

    fun setGenre(genre: String?) = _query.update { it.copy(genre = genre) }

    fun setDecade(decade: Int?) = _query.update { it.copy(decade = decade) }

    /** The genres and decades in the library, for the filters on Movies */
    val facets: StateFlow<LibraryFacets> = databaseChanges()
        .mapLatest { if (section == LibrarySection.MOVIES) loadFacets() else LibraryFacets() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryFacets())

    private fun loadFacets(): LibraryFacets {
        val genres = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
        val decades = sortedSetOf<Int>()
        context.contentResolver.query(listUri(), arrayOf(MediaContract.Movies.GENRES, MediaContract.Movies.YEAR),
                                      null, null, null)?.use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.let(genres::addAll)
                c.getInt(1).takeIf { it > 0 }?.let { decades += it / 10 * 10 }
            }
        }
        return LibraryFacets(genres.toList(), decades.toList().reversed())
    }

    fun setHideWatched(hide: Boolean) {
        _query.update { it.copy(hideWatched = hide) }
        val key = when (section) {
            LibrarySection.MOVIES -> Settings.KEY_PREF_MOVIES_FILTER_HIDE_WATCHED
            LibrarySection.TV_SHOWS -> Settings.KEY_PREF_TVSHOWS_FILTER_HIDE_WATCHED
            else -> return
        }
        prefs.edit().putBoolean(key, hide).apply()
    }

    fun setSort(sort: LibrarySort) {
        _query.update { it.copy(sort = sort) }
        section.sortPref?.let { prefs.edit().putInt(it, sort.settingsId).apply() }
    }

    /** Loads the section's library from the media center */
    fun sync() {
        syncing.value = true
        context.startService(Intent(context, LibrarySyncService::class.java).putExtra(section.syncType, true))
    }

    /** Re-reads the list when the media center changes */
    fun onHostChanged() {
        if (hostIdShown != hostId) {
            hostIdShown = hostId
            _query.update { it.copy() }
            context.contentResolver.notifyChange(listUri(), null)
        }
    }

    private fun listUri(): Uri = when (section) {
        LibrarySection.MOVIES -> MediaContract.Movies.buildMoviesListUri(hostId)
        LibrarySection.TV_SHOWS -> MediaContract.TVShows.buildTVShowsListUri(hostId)
        LibrarySection.ALBUMS -> MediaContract.Albums.buildAlbumsListUri(hostId)
        LibrarySection.ARTISTS -> MediaContract.Artists.buildArtistsListUri(hostId)
    }

    /** Emits once at the start, and again whenever the synced library changes */
    private fun databaseChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        context.contentResolver.registerContentObserver(MediaContract.BASE_CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.debounce(300).onStart { emit(Unit) }

    private fun load(query: LibraryQuery): List<LibraryItem> {
        val hostInfo = hostManager.hostInfo ?: return emptyList()
        val ignorePrefixes = when (section) {
            LibrarySection.MOVIES -> prefs.getBoolean(Settings.KEY_PREF_MOVIES_IGNORE_PREFIXES,
                                                      Settings.DEFAULT_PREF_MOVIES_IGNORE_PREFIXES)
            LibrarySection.TV_SHOWS -> prefs.getBoolean(Settings.KEY_PREF_TVSHOWS_IGNORE_PREFIXES,
                                                        Settings.DEFAULT_PREF_TVSHOWS_IGNORE_PREFIXES)
            else -> true
        }
        val titleColumn = when (section) {
            LibrarySection.ARTISTS -> MediaContract.Artists.ARTIST
            else -> "title"
        }
        val selection = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (query.search.isNotBlank()) {
            selection += "$titleColumn LIKE ?"
            args += "%${query.search.trim()}%"
        }
        if (query.hideWatched && section == LibrarySection.MOVIES) selection += "${MediaContract.Movies.PLAYCOUNT}=0"
        if (section == LibrarySection.MOVIES) {
            query.genre?.let {
                // Genres are stored joined with ", " (SyncUtils.LIST_DELIMITER)
                selection += "(', ' || ${MediaContract.Movies.GENRES} || ', ') LIKE ?"
                args += "%, $it, %"
            }
            query.decade?.let {
                selection += "${MediaContract.Movies.YEAR} BETWEEN ? AND ?"
                args += it.toString()
                args += (it + 9).toString()
            }
        }
        if (query.hideWatched && section == LibrarySection.TV_SHOWS)
            selection += "${MediaContract.TVShows.WATCHEDEPISODES}!=${MediaContract.TVShows.EPISODE}"

        val cursor = context.contentResolver.query(
            listUri(), null, selection.joinToString(" AND ").ifEmpty { null }, args.toTypedArray().ifEmpty { null },
            sortOrder(query.sort, ignorePrefixes)
        ) ?: return emptyList()
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) add(c.toItem { hostInfo.getImageUrl(it) })
            }
        }
    }

    private fun byName(column: String, ignorePrefixes: Boolean) =
        (if (ignorePrefixes) MediaDatabase.sortCommonTokens(column) else column) + " COLLATE NOCASE ASC"

    private fun sortOrder(sort: LibrarySort, ignorePrefixes: Boolean): String = when (section) {
        LibrarySection.MOVIES -> when (sort) {
            LibrarySort.DATE_ADDED -> "${MediaContract.Movies.DATEADDED} DESC"
            LibrarySort.LAST_PLAYED -> "${MediaContract.Movies.LASTPLAYED} DESC"
            LibrarySort.RATING -> "${MediaContract.Movies.RATING} DESC"
            LibrarySort.YEAR -> "${MediaContract.Movies.YEAR} ASC"
            LibrarySort.LENGTH -> "${MediaContract.Movies.RUNTIME} DESC"
            else -> byName(MediaContract.Movies.TITLE, ignorePrefixes)
        }
        LibrarySection.TV_SHOWS -> when (sort) {
            LibrarySort.DATE_ADDED -> "${MediaContract.TVShows.DATEADDED} DESC"
            LibrarySort.LAST_PLAYED -> "${MediaContract.TVShows.LASTPLAYED} DESC"
            LibrarySort.RATING -> "${MediaContract.TVShows.RATING} DESC"
            LibrarySort.YEAR -> "${MediaContract.TVShows.PREMIERED} ASC"
            else -> byName(MediaContract.TVShows.TITLE, ignorePrefixes)
        }
        LibrarySection.ALBUMS -> when (sort) {
            LibrarySort.ARTIST -> byName(MediaContract.Albums.DISPLAYARTIST, true)
            LibrarySort.ARTIST_YEAR -> byName(MediaContract.Albums.DISPLAYARTIST, true) +
                                       ", ${MediaContract.Albums.YEAR} ASC"
            LibrarySort.YEAR -> "${MediaContract.Albums.YEAR} ASC, " + byName(MediaContract.Albums.TITLE, true)
            else -> byName(MediaContract.Albums.TITLE, true)
        }
        LibrarySection.ARTISTS -> byName(MediaContract.Artists.ARTIST, true)
    }

    private fun Cursor.string(column: String): String? = getColumnIndex(column).takeIf { it >= 0 }?.let { getString(it) }
    private fun Cursor.int(column: String): Int = getColumnIndex(column).takeIf { it >= 0 }?.let { getInt(it) } ?: 0
    private fun Cursor.double(column: String): Double =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getDouble(it) } ?: 0.0

    private fun Cursor.toItem(imageUrl: (String?) -> String?): LibraryItem = when (section) {
        LibrarySection.MOVIES -> {
            val id = int(MediaContract.Movies.MOVIEID)
            val title = string(MediaContract.Movies.TITLE).orEmpty()
            val year = int(MediaContract.Movies.YEAR)
            val minutes = int(MediaContract.Movies.RUNTIME) / 60
            val genres = string(MediaContract.Movies.GENRES).orEmpty()
            val meta = listOfNotNull(year.takeIf { it > 0 }?.toString(),
                                     minutes.takeIf { it > 0 }?.let { context.getString(R.string.minutes_abbrev, it.toString()) })
                .joinToString("  |  ")
            val poster = string(MediaContract.Movies.POSTER)
            val holder = AbstractFragment.DataHolder(id).apply {
                setTitle(title)
                setUndertitle(string(MediaContract.Movies.TAGLINE))
                setRating(double(MediaContract.Movies.RATING))
                setDetails("$meta\n$genres")
                setPosterUrl(poster)
            }
            LibraryItem(id, title, meta, imageUrl(poster), watched = int(MediaContract.Movies.PLAYCOUNT) > 0,
                        details = holder.bundle)
        }
        LibrarySection.TV_SHOWS -> {
            val id = int(MediaContract.TVShows.TVSHOWID)
            val title = string(MediaContract.TVShows.TITLE).orEmpty()
            val episodes = int(MediaContract.TVShows.EPISODE)
            val watched = int(MediaContract.TVShows.WATCHEDEPISODES)
            val premiered = string(MediaContract.TVShows.PREMIERED).orEmpty()
            val poster = string(MediaContract.TVShows.POSTER)
            val holder = AbstractFragment.DataHolder(id).apply {
                setTitle(title)
                setDescription(string(MediaContract.TVShows.PLOT))
                setRating(double(MediaContract.TVShows.RATING))
                setUndertitle(context.getString(R.string.num_episodes, episodes, episodes - watched))
                setDetails(context.getString(R.string.premiered, premiered))
                setPosterUrl(poster)
            }
            LibraryItem(id, title, listOfNotNull(premiered.take(4).takeIf { it.isNotEmpty() },
                                                 "$watched/$episodes").joinToString(" · "),
                        imageUrl(poster), watched = episodes > 0 && watched >= episodes,
                        progress = if (episodes > 0) watched.toFloat() / episodes else null, details = holder.bundle)
        }
        LibrarySection.ALBUMS -> {
            val id = int(MediaContract.Albums.ALBUMID)
            val title = string(MediaContract.Albums.TITLE).orEmpty()
            val artist = string(MediaContract.Albums.DISPLAYARTIST).orEmpty()
            val year = int(MediaContract.Albums.YEAR)
            val poster = string(MediaContract.Albums.THUMBNAIL)
            val holder = AbstractFragment.DataHolder(id).apply {
                setTitle(title)
                setUndertitle(artist)
                setDescription(listOfNotNull(string(MediaContract.Albums.GENRE)?.takeIf { it.isNotEmpty() },
                                             year.takeIf { it > 0 }?.toString()).joinToString("  |  "))
                setPosterUrl(poster)
            }
            LibraryItem(id, title, listOfNotNull(artist.takeIf { it.isNotEmpty() }, year.takeIf { it > 0 }?.toString())
                .joinToString(" · "), imageUrl(poster), details = holder.bundle)
        }
        LibrarySection.ARTISTS -> {
            val id = int(MediaContract.Artists.ARTISTID)
            val name = string(MediaContract.Artists.ARTIST).orEmpty()
            val genre = string(MediaContract.Artists.GENRE).orEmpty()
            val poster = string(MediaContract.Artists.THUMBNAIL)
            val holder = AbstractFragment.DataHolder(id).apply {
                setTitle(name)
                setUndertitle(genre)
                setDescription(string(MediaContract.Artists.DESCRIPTION))
                setFanArtUrl(string(MediaContract.Artists.FANART))
                setPosterUrl(poster)
            }
            LibraryItem(id, name, genre, imageUrl(poster), details = holder.bundle)
        }
    }
}
