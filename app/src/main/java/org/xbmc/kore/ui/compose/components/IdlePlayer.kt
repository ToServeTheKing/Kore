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
package org.xbmc.kore.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.xbmc.kore.R
import org.xbmc.kore.data.InProgressItem
import org.xbmc.kore.data.LibrarySection
import org.xbmc.kore.data.PlayerViewModel

/** Where to go from the player while nothing plays */
class IdleActions(
    /** Opens the details of something left unfinished */
    val open: (InProgressItem) -> Unit,
    /** Shows a section of the library */
    val browse: (LibrarySection) -> Unit,
)

/** The show and episode, or the year, and how long is left: "2019 · 42 min left" */
@Composable
private fun idleDetails(item: InProgressItem): String = listOfNotNull(
    item.subtitle.takeIf { it.isNotBlank() },
    if (item.secondsLeft >= 60) stringResource(R.string.widget_minutes_left, item.secondsLeft / 60) else null,
).joinToString(" · ")

/** Resumes [item]. It rests while the media center starts it, which can take a few seconds */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ResumeButton(item: InProgressItem, viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    var starting by remember(item) { mutableStateOf(false) }
    LaunchedEffect(starting) {
        if (starting) {
            delay(8000)
            starting = false
        }
    }
    Button(onClick = { starting = true; viewModel.play(item.item, resume = true) }, enabled = !starting,
           shapes = ButtonDefaults.shapes(), contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
           modifier = modifier) {
        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.resume))
    }
}

@Composable
private fun BrowseButtons(actions: IdleActions, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(LibrarySection.MOVIES to R.string.movies, LibrarySection.TV_SHOWS to R.string.tv_shows,
               LibrarySection.ALBUMS to R.string.music).forEach { (section, label) ->
            FilledTonalButton(onClick = { actions.browse(section) }, modifier = Modifier.weight(1f),
                              contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What the now playing card holds while nothing plays: what to pick up again, else where to find something */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IdleCardContent(connected: Boolean, looking: Boolean, item: InProgressItem?, viewModel: PlayerViewModel, actions: IdleActions) {
    if (!connected) {
        Row(Modifier.padding(16.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.connecting), style = MaterialTheme.typography.titleMedium)
        }
    } else if (looking) {
        // For a moment, while asking what was left unfinished: nothing yet, rather than something that jumps away
        Spacer(Modifier.fillMaxWidth().height(96.dp))
    } else if (item != null) {
        Column(Modifier.clickable(onClickLabel = stringResource(R.string.details)) { actions.open(item) }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(item.artUrl, Modifier.width(112.dp).aspectRatio(16f / 9f), RoundedCornerShape(14.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2,
                         overflow = TextOverflow.Ellipsis)
                    Text(idleDetails(item), style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                         overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(16.dp))
                ResumeButton(item, viewModel)
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(R.string.nothing_playing), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(stringResource(R.string.nothing_playing_hint), style = MaterialTheme.typography.bodyMedium,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
            BrowseButtons(actions, Modifier.padding(top = 12.dp))
        }
    }
}

/** The same for the full player */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IdlePage(item: InProgressItem?, viewModel: PlayerViewModel, actions: IdleActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
           horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Column(Modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (item != null) {
                Artwork(item.artUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f), RoundedCornerShape(28.dp))
                Spacer(Modifier.height(24.dp))
                Text(item.title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center,
                     maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(idleDetails(item), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                     color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                LinearProgressIndicator(progress = { item.progress },
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
                ResumeButton(item, viewModel, Modifier.fillMaxWidth().height(56.dp))
            } else {
                Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(48.dp),
                     tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.nothing_playing), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.nothing_playing_hint), style = MaterialTheme.typography.bodyMedium,
                     color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                BrowseButtons(actions, Modifier.padding(top = 24.dp))
            }
        }
        Spacer(Modifier.height(48.dp))
    }
}
