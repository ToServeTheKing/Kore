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

import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.xbmc.kore.ui.compose.components.LocalSharedTransitionScope
import org.xbmc.kore.ui.compose.components.sharedPoster
import android.app.Application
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
import org.xbmc.kore.ui.compose.components.groupItemShape

/** What can be done to a library item without opening it, from a long press */
class LibraryActions(
    val play: (LibrarySection, LibraryItem) -> Unit,
    val queue: (LibrarySection, LibraryItem) -> Unit,
    val setWatched: (LibrarySection, LibraryItem, Boolean) -> Unit,
)

/** Key of the item's poster, shared with its details screen */
fun LibrarySection.posterKey(id: Int) = org.xbmc.kore.ui.compose.components.posterKey(
    when (this) {
        LibrarySection.MOVIES -> "movie"
        LibrarySection.TV_SHOWS -> "tvshow"
        LibrarySection.ALBUMS -> "album"
        LibrarySection.ARTISTS -> "artist"
    }, id)

/**
 * A library tab: one or more sections (Music has Albums and Artists), each filterable and sortable, as a poster
 * grid or a list, with [header] rows on top (e.g. Continue watching). On wide screens the selected item's details
 * show beside the list, in [detailPane]
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(@StringRes title: Int, sections: List<LibrarySection>, hostName: String,
                  onOpen: (LibrarySection, LibraryItem) -> Unit,
                  onSearch: () -> Unit,
                  actions: LibraryActions,
                  scrollToTop: Flow<Unit> = emptyFlow(),
                  header: (@Composable (LibrarySection) -> Unit)? = null,
                  detailPane: (@Composable (LibrarySection, LibraryItem, onClose: () -> Unit) -> Unit)? = null) {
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
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(scrollToTop) {
        scrollToTop.collect {
            scope.launch { gridState.animateScrollToItem(0) }
            scope.launch { listState.animateScrollToItem(0) }
        }
    }
    var selectedId by rememberSaveable(section) { mutableStateOf<Int?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = detailPane != null && maxWidth >= 840.dp
        val selected = if (twoPane) state.items.firstOrNull { it.id == selectedId } else null
        Row(Modifier.fillMaxSize()) {
            Scaffold(
                modifier = if (twoPane) Modifier.weight(0.45f) else Modifier.fillMaxSize(),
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
                        SearchPill(onSearch)
                        // A fixed height, so every tab's list starts at the same place
                        Row(Modifier.fillMaxWidth().height(56.dp)
                                // Movies' filters may need to scroll; a weighted toggle can't
                                .then(if (sections.size > 1) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                                .padding(horizontal = 16.dp),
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
                            if (section == LibrarySection.MOVIES) {
                                val facets by viewModel.facets.collectAsStateWithLifecycle()
                                val all = stringResource(R.string.all)
                                if (facets.genres.size > 1) {
                                    FacetChip(stringResource(R.string.genre), query.genre, facets.genres, { it },
                                              all, viewModel::setGenre)
                                }
                                if (facets.decades.size > 1) {
                                    FacetChip(stringResource(R.string.year), query.decade, facets.decades, { "${it}s" },
                                              all, viewModel::setDecade)
                                }
                            }
                        }
                    }
                },
            ) { padding ->
                PullToRefreshBox(
                    isRefreshing = state.syncing,
                    onRefresh = viewModel::sync,
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    val open = { item: LibraryItem -> if (twoPane) selectedId = item.id else onOpen(section, item) }
                    when {
                        state.loaded && state.items.isEmpty() -> EmptyLibrary(section, query.search.isNotEmpty(), hostName)
                        grid -> LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(112.dp),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (header != null && !query.filtered) {
                                item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                                    // The rows reach the screen's edges
                                    Box(Modifier.layout { measurable, constraints ->
                                        val extra = 32.dp.roundToPx()
                                        val placeable = measurable.measure(
                                            constraints.copy(minWidth = constraints.maxWidth + extra,
                                                             maxWidth = constraints.maxWidth + extra))
                                        layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
                                    }) { header(section) }
                                }
                            }
                            items(state.items, key = { it.id }) { item ->
                                PosterCard(item, section, selected = item.id == selected?.id, actions = actions,
                                           onClick = { open(item) })
                            }
                        }
                        else -> LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (header != null && !query.filtered) item(contentType = "header") { header(section) }
                            itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                                LibraryRow(item, section, groupItemShape(index, state.items.size), actions,
                                           onClick = { open(item) }, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
            }
            if (twoPane) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(28.dp),
                        modifier = Modifier.weight(0.55f).fillMaxSize().statusBarsPadding().padding(8.dp)) {
                    if (selected != null) {
                        // Without the shared poster: both lists and details are on screen
                        CompositionLocalProvider(LocalSharedTransitionScope provides null) {
                            key(section, selected.id) { detailPane!!(section, selected) { selectedId = null } }
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.TouchApp, null, Modifier.size(48.dp),
                                 tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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

/** Opens the search of the whole library */
@Composable
private fun SearchPill(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.search_library), style = MaterialTheme.typography.bodyLarge,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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

/** A filter with a menu of values: shows the value picked, with a way back to all */
@Composable
private fun <T> FacetChip(label: String, current: T?, values: List<T>, name: (T) -> String, all: String,
                          onPick: (T?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = current != null,
            onClick = { expanded = true },
            label = { Text(current?.let(name) ?: label) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(all) },
                             leadingIcon = { RadioButton(selected = current == null, onClick = null) },
                             onClick = { expanded = false; onPick(null) })
            values.forEach { value ->
                DropdownMenuItem(text = { Text(name(value)) },
                                 leadingIcon = { RadioButton(selected = value == current, onClick = null) },
                                 onClick = { expanded = false; onPick(value) })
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterCard(item: LibraryItem, section: LibrarySection, selected: Boolean, actions: LibraryActions,
                       onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val view = LocalView.current
    val pressed = remember { MutableInteractionSource() }
    val isPressed by pressed.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.95f else 1f, label = "press")
    Box {
        Column(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                   .clip(RoundedCornerShape(16.dp))
                   .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                   .combinedClickable(interactionSource = pressed, indication = LocalIndication.current,
                                      onClick = onClick,
                                      onLongClick = {
                                          view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                          menu = true
                                      })) {
            Box {
                Poster(item.posterUrl, section.posterRatio, Modifier.fillMaxWidth().sharedPoster(section.posterKey(item.id)),
                       RoundedCornerShape(16.dp))
                androidx.compose.animation.AnimatedVisibility(
                    item.watched, Modifier.align(Alignment.TopEnd).padding(6.dp),
                    enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn(), exit = scaleOut() + fadeOut(),
                ) { WatchedBadge(Modifier) }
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
        QuickActionsMenu(menu, item, section, actions, onDismiss = { menu = false })
    }
}

/** Play, Queue and Mark watched, from a long press */
@Composable
private fun QuickActionsMenu(expanded: Boolean, item: LibraryItem, section: LibrarySection, actions: LibraryActions,
                             onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 240.dp))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.play)) },
            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
            onClick = { onDismiss(); actions.play(section, item) },
        )
        if (section != LibrarySection.TV_SHOWS) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.queue_action)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                onClick = { onDismiss(); actions.queue(section, item) },
            )
        }
        if (section == LibrarySection.MOVIES) {
            DropdownMenuItem(
                text = { Text(stringResource(if (item.watched) R.string.mark_unwatched_action else R.string.mark_watched_action)) },
                leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                onClick = { onDismiss(); actions.setWatched(section, item, !item.watched) },
            )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryRow(item: LibraryItem, section: LibrarySection, shape: RoundedCornerShape, actions: LibraryActions,
                       onClick: () -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val view = LocalView.current
    Box(modifier) {
        ListItem(
            headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (item.subtitle.isNotEmpty()) {
                { Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            } else null,
            leadingContent = {
                Poster(item.posterUrl, section.posterRatio,
                       Modifier.height(72.dp).sharedPoster(section.posterKey(item.id)), RoundedCornerShape(10.dp))
            },
            trailingContent = if (item.watched) {
                { Icon(Icons.Rounded.CheckCircle, stringResource(R.string.watched_status),
                       tint = MaterialTheme.colorScheme.primary) }
            } else null,
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.clip(shape).combinedClickable(onClick = onClick, onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                menu = true
            }),
        )
        QuickActionsMenu(menu, item, section, actions, onDismiss = { menu = false })
    }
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
