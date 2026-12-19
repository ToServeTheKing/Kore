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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import org.xbmc.kore.provider.MediaProvider
import org.xbmc.kore.ui.compose.components.formatTime
import org.xbmc.kore.ui.compose.components.groupItemShape

private const val AUDIO = PlaylistType.GetPlaylistsReturnType.AUDIO

private fun songItem(songId: Int) = PlaylistType.Item().apply { songid = songId }

/** An album: its cover, the artists, and its songs by disc */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumDetailScreen(albumId: Int, player: PlayerViewModel, onBack: () -> Unit, onArtist: (Int) -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val rows = rememberQuery(MediaContract.Albums.buildAlbumUri(hostId, albumId.toLong())).value
    val songs = rememberQuery(MediaContract.Songs.buildAlbumSongsListUri(hostId, albumId.toLong()),
                              sortOrder = "${MediaContract.Songs.DISC} ASC, ${MediaContract.Songs.TRACK} ASC").value
    val artists = rememberQuery(MediaContract.Albums.buildAlbumArtistsListUri(hostId, albumId.toLong()),
                                projection = arrayOf(MediaContract.Artists.ARTISTID, MediaContract.Artists.ARTIST)).value
    val album = rows?.firstOrNull()
    if (album == null) {
        LoadingOrGone(rows == null)
        return
    }

    val item = PlaylistType.Item().apply { albumid = albumId }
    val cover = context.imageUrl(album.stringOrNull(MediaContract.Albums.THUMBNAIL))
    val discs = songs.orEmpty().groupBy { it.int(MediaContract.Songs.DISC) }
    val detailListState = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = detailListState, contentPadding = PaddingValues(bottom = 24.dp),
               verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ArtHeader(
                fanartUrl = context.imageUrl(album.stringOrNull(MediaContract.Albums.FANART)) ?: cover,
                posterUrl = cover,
                posterRatio = 1f,
                sharedKey = posterKey("album", albumId),
                title = album.string(MediaContract.Albums.TITLE),
                lines = listOf(
                    album.string(MediaContract.Albums.DISPLAYARTIST),
                    listOfNotNull(album.int(MediaContract.Albums.YEAR).takeIf { it > 0 }?.toString(),
                                  album.stringOrNull(MediaContract.Albums.GENRE),
                                  album.stringOrNull(MediaContract.Albums.ALBUMLABEL)).joinToString(" · "),
                    RatingLine(album.double(MediaContract.Albums.RATING), null),
                ),
                onBack = onBack,
            )
        }
        item {
            DetailActions(stringResource(R.string.play), player, item, AUDIO, watched = null, onWatched = {})
        }
        if (!artists.isNullOrEmpty()) {
            item {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    artists.forEach { artist ->
                        AssistChip(onClick = { onArtist(artist.int(MediaContract.Artists.ARTISTID)) },
                                   label = { Text(artist.string(MediaContract.Artists.ARTIST)) },
                                   leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(18.dp)) })
                    }
                }
            }
        }
        album.stringOrNull(MediaContract.Albums.DESCRIPTION)?.let {
            item { ExpandableText(it, Modifier.padding(horizontal = 16.dp)) }
        }
        discs.forEach { (disc, discSongs) ->
            item {
                SectionTitle(if (discs.size > 1) stringResource(R.string.disc_number, disc.coerceAtLeast(1))
                             else stringResource(R.string.songs))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    discSongs.forEachIndexed { index, song ->
                        SongRow(
                            number = song.int(MediaContract.Songs.TRACK).takeIf { it > 0 }?.toString(),
                            title = song.string(MediaContract.Songs.TITLE),
                            // Only shown when it isn't the album's artist, e.g. on compilations
                            subtitle = song.string(MediaContract.Songs.DISPLAYARTIST)
                                .takeIf { it != album.string(MediaContract.Albums.DISPLAYARTIST) }.orEmpty(),
                            seconds = song.int(MediaContract.Songs.DURATION),
                            shape = groupItemShape(index, discSongs.size),
                            onPlay = { player.play(songItem(song.int(MediaContract.Songs.SONGID))) },
                            onQueue = { player.queue(songItem(song.int(MediaContract.Songs.SONGID)), AUDIO) },
                        )
                    }
                }
            }
        }
    }
    StatusBarScrim(detailListState)
}

/** An artist: their picture and biography, albums and songs */
@Composable
fun ArtistDetailScreen(artistId: Int, player: PlayerViewModel, onBack: () -> Unit, onAlbum: (Int) -> Unit) {
    val context = LocalContext.current
    val hostId = context.currentHostId()
    val rows = rememberQuery(MediaContract.Artists.buildArtistUri(hostId, artistId.toLong())).value
    val albums = rememberQuery(MediaContract.AlbumArtists.buildAlbumsForArtistListUri(hostId, artistId.toLong()),
                               projection = arrayOf(MediaContract.Albums.ALBUMID, MediaContract.Albums.TITLE,
                                                    MediaContract.Albums.THUMBNAIL, MediaContract.Albums.YEAR),
                               sortOrder = "${MediaContract.Albums.YEAR} ASC").value
    val songs = rememberQuery(MediaContract.Songs.buildArtistSongsListUri(hostId, artistId.toLong()),
                              projection = arrayOf(
                                  MediaContract.Songs.SONGID, MediaContract.Songs.TITLE,
                                  MediaProvider.Qualified.SONGS_DURATION + " AS " + MediaContract.Songs.DURATION,
                                  MediaProvider.Qualified.ALBUMS_TITLE + " AS album_title",
                                  MediaProvider.Qualified.ALBUMS_YEAR + " AS album_year",
                                  MediaProvider.Qualified.SONGS_TRACK + " AS " + MediaContract.Songs.TRACK),
                              sortOrder = "album_year ASC, album_title ASC, ${MediaContract.Songs.TRACK} ASC").value
    val artist = rows?.firstOrNull()
    if (artist == null) {
        LoadingOrGone(rows == null)
        return
    }

    val item = PlaylistType.Item().apply { artistid = artistId }
    val picture = context.imageUrl(artist.stringOrNull(MediaContract.Artists.THUMBNAIL))
    val detailListState = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = detailListState, contentPadding = PaddingValues(bottom = 24.dp),
               verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ArtHeader(
                fanartUrl = context.imageUrl(artist.stringOrNull(MediaContract.Artists.FANART)) ?: picture,
                posterUrl = picture,
                posterRatio = 1f,
                sharedKey = posterKey("artist", artistId),
                title = artist.string(MediaContract.Artists.ARTIST),
                lines = listOf(artist.string(MediaContract.Artists.GENRE)),
                onBack = onBack,
            )
        }
        item {
            DetailActions(stringResource(R.string.play), player, item, AUDIO, watched = null, onWatched = {})
        }
        artist.stringOrNull(MediaContract.Artists.DESCRIPTION)?.let {
            item { ExpandableText(it, Modifier.padding(horizontal = 16.dp)) }
        }
        if (!albums.isNullOrEmpty()) {
            item {
                SectionTitle(stringResource(R.string.albums))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums) { album -> AlbumCard(album, onClick = { onAlbum(album.int(MediaContract.Albums.ALBUMID)) }) }
                }
            }
        }
        if (!songs.isNullOrEmpty()) {
            item { SectionTitle(stringResource(R.string.songs)) }
            itemsIndexed(songs) { index, song ->
                SongRow(
                    number = null,
                    title = song.string(MediaContract.Songs.TITLE),
                    subtitle = song.string("album_title"),
                    seconds = song.int(MediaContract.Songs.DURATION),
                    shape = groupItemShape(index, songs.size),
                    onPlay = { player.play(songItem(song.int(MediaContract.Songs.SONGID))) },
                    onQueue = { player.queue(songItem(song.int(MediaContract.Songs.SONGID)), AUDIO) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
    StatusBarScrim(detailListState)
}

@Composable
private fun AlbumCard(album: Row, onClick: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.width(128.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            context.imageUrl(album.stringOrNull(MediaContract.Albums.THUMBNAIL))?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop)
            }
        }
        Text(album.string(MediaContract.Albums.TITLE), style = MaterialTheme.typography.titleSmall, maxLines = 2,
             overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
        album.int(MediaContract.Albums.YEAR).takeIf { it > 0 }?.let {
            Text(it.toString(), style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

/** A song: tap to play it, or add it to the queue */
@Composable
private fun SongRow(number: String?, title: String, subtitle: String, seconds: Int, shape: RoundedCornerShape,
                    onPlay: () -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val text = listOfNotNull(subtitle.takeIf { it.isNotBlank() }, seconds.takeIf { it > 0 }?.let(::formatTime))
                .joinToString(" · ")
            if (text.isNotEmpty()) Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = number?.let {
            {
                Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                     modifier = Modifier.width(28.dp))
            }
        },
        trailingContent = {
            IconButton(onClick = onQueue) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.queue_action))
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.clip(shape).clickable(onClick = onPlay),
    )
}
