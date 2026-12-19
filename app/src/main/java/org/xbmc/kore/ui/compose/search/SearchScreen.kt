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
package org.xbmc.kore.ui.compose.search

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.xbmc.kore.R
import org.xbmc.kore.data.currentHostId
import org.xbmc.kore.data.imageUrl
import org.xbmc.kore.provider.MediaContract
import org.xbmc.kore.ui.compose.components.groupItemShape

/** What a search result opens */
sealed interface SearchTarget {
    data class Movie(val id: Int) : SearchTarget
    data class TvShow(val id: Int) : SearchTarget
    data class Episode(val tvshowId: Int, val id: Int) : SearchTarget
    data class Album(val id: Int) : SearchTarget
    data class Artist(val id: Int) : SearchTarget
}

private data class SearchResult(val title: String, val subtitle: String, val imageUrl: String?, val ratio: Float,
                                val target: SearchTarget)

private data class ResultGroup(val label: Int, val results: List<SearchResult>)

/** One search over the whole synced library: movies, shows, episodes, albums and artists */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpen: (SearchTarget) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    val groups by produceState(emptyList<ResultGroup>(), query) {
        val text = query.trim()
        if (text.length < 2) {
            value = emptyList()
            return@produceState
        }
        delay(150)
        value = withContext(Dispatchers.IO) { context.search(text) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, null) } }
                } else null,
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.weight(1f).padding(end = 8.dp).focusRequester(focus),
            )
        }
        if (query.trim().length >= 2 && groups.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.search_no_results, query.trim()), textAlign = TextAlign.Center,
                     style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                   verticalArrangement = Arrangement.spacedBy(2.dp)) {
            groups.forEach { group ->
                item(key = "title-${group.label}") {
                    Text(stringResource(group.label), style = MaterialTheme.typography.titleSmall,
                         color = MaterialTheme.colorScheme.primary,
                         modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp))
                }
                itemsIndexed(group.results, key = { _, it -> it.target.toString() }) { index, result ->
                    ListItem(
                        headlineContent = { Text(result.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (result.subtitle.isNotBlank()) {
                            { Text(result.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        } else null,
                        leadingContent = {
                            Surface(shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.height(56.dp).width(56.dp * result.ratio)) {
                                result.imageUrl?.let {
                                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop)
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.clip(groupItemShape(index, group.results.size))
                            .clickable { onOpen(result.target) },
                    )
                }
            }
        }
    }
}

private const val LIMIT = 20

private fun android.content.Context.search(text: String): List<ResultGroup> {
    val hostId = currentHostId()
    val like = "%$text%"
    fun rows(uri: Uri, columns: Array<String>, titleColumn: String, extraWhere: String = ""): List<Array<String?>> =
        contentResolver.query(uri.buildUpon().appendQueryParameter(MediaContract.LIMIT_QUERY, LIMIT.toString()).build(),
                              columns, "$titleColumn LIKE ?$extraWhere", arrayOf(like),
                              "$titleColumn COLLATE NOCASE ASC")?.use { c ->
            buildList { while (c.moveToNext()) add(Array(columns.size) { c.getString(it) }) }
        } ?: emptyList()

    val movies = rows(MediaContract.Movies.buildMoviesListUri(hostId),
                      arrayOf(MediaContract.Movies.MOVIEID, MediaContract.Movies.TITLE, MediaContract.Movies.YEAR,
                              MediaContract.Movies.POSTER), MediaContract.Movies.TITLE)
        .map { SearchResult(it[1].orEmpty(), it[2]?.takeIf { y -> y != "0" }.orEmpty(), imageUrl(it[3]), 2f / 3f,
                            SearchTarget.Movie(it[0]?.toInt() ?: 0)) }
    val shows = rows(MediaContract.TVShows.buildTVShowsListUri(hostId),
                     arrayOf(MediaContract.TVShows.TVSHOWID, MediaContract.TVShows.TITLE, MediaContract.TVShows.PREMIERED,
                             MediaContract.TVShows.POSTER), MediaContract.TVShows.TITLE)
        .map { SearchResult(it[1].orEmpty(), it[2]?.take(4).orEmpty(), imageUrl(it[3]), 2f / 3f,
                            SearchTarget.TvShow(it[0]?.toInt() ?: 0)) }
    val episodes = rows(MediaContract.Episodes.CONTENT_URI,
                        arrayOf(MediaContract.Episodes.TVSHOWID, MediaContract.Episodes.EPISODEID,
                                MediaContract.Episodes.TITLE, MediaContract.Episodes.SHOWTITLE,
                                MediaContract.Episodes.SEASON, MediaContract.Episodes.EPISODE,
                                MediaContract.Episodes.THUMBNAIL),
                        MediaContract.Episodes.TITLE, " AND ${MediaContract.Episodes.HOST_ID}=$hostId")
        .map {
            SearchResult(it[2].orEmpty(),
                         "${it[3].orEmpty()} · S%02d E%02d".format(it[4]?.toIntOrNull() ?: 0, it[5]?.toIntOrNull() ?: 0),
                         imageUrl(it[6]), 16f / 9f, SearchTarget.Episode(it[0]?.toInt() ?: 0, it[1]?.toInt() ?: 0))
        }
    val albums = rows(MediaContract.Albums.buildAlbumsListUri(hostId),
                      arrayOf(MediaContract.Albums.ALBUMID, MediaContract.Albums.TITLE,
                              MediaContract.Albums.DISPLAYARTIST, MediaContract.Albums.THUMBNAIL),
                      MediaContract.Albums.TITLE)
        .map { SearchResult(it[1].orEmpty(), it[2].orEmpty(), imageUrl(it[3]), 1f, SearchTarget.Album(it[0]?.toInt() ?: 0)) }
    val artists = rows(MediaContract.Artists.buildArtistsListUri(hostId),
                       arrayOf(MediaContract.Artists.ARTISTID, MediaContract.Artists.ARTIST, MediaContract.Artists.GENRE,
                               MediaContract.Artists.THUMBNAIL), MediaContract.Artists.ARTIST)
        .map { SearchResult(it[1].orEmpty(), it[2].orEmpty(), imageUrl(it[3]), 1f, SearchTarget.Artist(it[0]?.toInt() ?: 0)) }

    return listOf(ResultGroup(R.string.movies, movies), ResultGroup(R.string.tv_shows, shows),
                  ResultGroup(R.string.episodes, episodes), ResultGroup(R.string.albums, albums),
                  ResultGroup(R.string.artists, artists))
        .filter { it.results.isNotEmpty() }
}
