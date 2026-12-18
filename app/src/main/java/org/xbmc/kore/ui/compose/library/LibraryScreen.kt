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

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.preference.PreferenceManager
import coil3.compose.AsyncImage
import org.xbmc.kore.R
import org.xbmc.kore.data.LibraryItem
import org.xbmc.kore.data.LibrarySection
import org.xbmc.kore.data.LibraryViewModel
import org.xbmc.kore.ui.BaseMediaActivity
import org.xbmc.kore.ui.compose.components.groupItemShape
import org.xbmc.kore.ui.sections.audio.MusicActivity
import org.xbmc.kore.ui.sections.video.MoviesActivity
import org.xbmc.kore.ui.sections.video.TVShowsActivity

/**
 * A library tab: one or more sections (Music has Albums and Artists), each searchable, filterable and sortable,
 * as a poster grid or a list
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(@StringRes title: Int, sections: List<LibrarySection>, hostName: String) {
    var sectionIndex by rememberSaveable { mutableStateOf(0) }
    val section = sections[sectionIndex]
    val context = LocalContext.current
    val viewModel: LibraryViewModel = viewModel(
        key = section.name,
        factory = viewModelFactory { initializer { LibraryViewModel(context.applicationContext as Application, section) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    LaunchedEffect(hostName) { viewModel.onHostChanged() }

    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val gridKey = "compose_library_grid_${section.name}"
    var grid by remember(section) { mutableStateOf(prefs.getBoolean(gridKey, true)) }

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(title)) },
                    actions = {
                        IconButton(onClick = {
                            grid = !grid
                            prefs.edit().putBoolean(gridKey, grid).apply()
                        }) {
                            Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                 stringResource(if (grid) R.string.list_view else R.string.grid_view))
                        }
                    },
                )
                SearchField(query.search, viewModel::setSearch)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (sections.size > 1) {
                        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                            sections.forEachIndexed { index, s ->
                                SegmentedButton(
                                    selected = index == sectionIndex,
                                    onClick = { sectionIndex = index },
                                    shape = SegmentedButtonDefaults.itemShape(index, sections.size),
                                    label = { Text(stringResource(s.label())) },
                                )
                            }
                        }
                    }
                    if (section.hasWatchedFilter) {
                        FilterChip(
                            selected = query.hideWatched,
                            onClick = { viewModel.setHideWatched(!query.hideWatched) },
                            label = { Text(stringResource(R.string.unwatched_status)) },
                            leadingIcon = if (query.hideWatched) {
                                { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else null,
                        )
                    }
                    if (section.sorts.size > 1) SortChip(section, query.sort, viewModel::setSort)
                }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.syncing,
            onRefresh = viewModel::sync,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            val open = { item: LibraryItem -> context.openDetails(section, item) }
            when {
                state.loaded && state.items.isEmpty() -> EmptyLibrary(section, query.search.isNotEmpty(), hostName)
                grid -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.items, key = { it.id }) { item ->
                        PosterCard(item, section.posterRatio, onClick = { open(item) })
                    }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                        LibraryRow(item, section.posterRatio, groupItemShape(index, state.items.size),
                                   onClick = { open(item) })
                    }
                }
            }
        }
    }
}

@StringRes
private fun LibrarySection.label(): Int = when (this) {
    LibrarySection.MOVIES -> R.string.movies
    LibrarySection.TV_SHOWS -> R.string.tv_shows
    LibrarySection.ALBUMS -> R.string.albums
    LibrarySection.ARTISTS -> R.string.artists
}

/** Opens the item's details. These are still the existing screens, opened on the item */
private fun Context.openDetails(section: LibrarySection, item: LibraryItem) {
    val activity = when (section) {
        LibrarySection.MOVIES -> MoviesActivity::class.java
        LibrarySection.TV_SHOWS -> TVShowsActivity::class.java
        LibrarySection.ALBUMS, LibrarySection.ARTISTS -> MusicActivity::class.java
    }
    startActivity(Intent(this, activity)
                      .putExtra(BaseMediaActivity.EXTRA_DETAILS, item.details)
                      .putExtra(BaseMediaActivity.EXTRA_DETAILS_TYPE,
                                if (section == LibrarySection.ARTISTS) MusicActivity.DETAILS_TYPE_ARTIST
                                else MusicActivity.DETAILS_TYPE_ALBUM))
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.action_search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) {
            { IconButton(onClick = { onValueChange("") }) { Icon(Icons.Rounded.Close, null) } }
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}

@Composable
private fun SortChip(section: LibrarySection, current: org.xbmc.kore.data.LibrarySort,
                     onSort: (org.xbmc.kore.data.LibrarySort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(stringResource(current.label)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            section.sorts.forEach { sort ->
                DropdownMenuItem(
                    text = { Text(stringResource(sort.label)) },
                    leadingIcon = { RadioButton(selected = sort == current, onClick = null) },
                    onClick = { expanded = false; onSort(sort) },
                )
            }
        }
    }
}

@Composable
private fun Poster(url: String?, ratio: Float, modifier: Modifier, shape: RoundedCornerShape) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = shape,
            modifier = modifier.aspectRatio(ratio)) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop)
    }
}

@Composable
private fun PosterCard(item: LibraryItem, ratio: Float, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Box {
            Poster(item.posterUrl, ratio, Modifier.fillMaxWidth(), RoundedCornerShape(16.dp))
            if (item.watched) WatchedBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        item.progress?.takeIf { it > 0f && it < 1f }?.let { progress ->
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
        if (item.subtitle.isNotEmpty()) {
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                 overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                 modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
}

@Composable
private fun WatchedBadge(modifier: Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = modifier) {
        Icon(Icons.Rounded.CheckCircle, stringResource(R.string.watched_status),
             tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun LibraryRow(item: LibraryItem, ratio: Float, shape: RoundedCornerShape, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (item.subtitle.isNotEmpty()) {
            { Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else null,
        leadingContent = { Poster(item.posterUrl, ratio, Modifier.height(72.dp), RoundedCornerShape(10.dp)) },
        trailingContent = if (item.watched) {
            { Icon(Icons.Rounded.CheckCircle, stringResource(R.string.watched_status),
                   tint = MaterialTheme.colorScheme.primary) }
        } else null,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clip(shape).clickable(onClick = onClick),
    )
}

/** Explains why the list is empty, and how to fill it. Scrollable, so pull to refresh works on it */
@Composable
private fun EmptyLibrary(section: LibrarySection, searching: Boolean, hostName: String) {
    val icon: ImageVector = when (section) {
        LibrarySection.MOVIES -> Icons.Rounded.Movie
        LibrarySection.TV_SHOWS -> Icons.Rounded.Tv
        else -> Icons.Rounded.LibraryMusic
    }
    val titleRes = when (section) {
        LibrarySection.MOVIES -> R.string.no_movies_found_refresh
        LibrarySection.TV_SHOWS -> R.string.no_tvshows_found_refresh
        LibrarySection.ALBUMS -> R.string.no_albums_found_refresh
        LibrarySection.ARTISTS -> R.string.no_artists_found_refresh
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(32.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
                if (!searching) {
                    Text(stringResource(R.string.library_empty_description, hostName),
                         style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                         color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
