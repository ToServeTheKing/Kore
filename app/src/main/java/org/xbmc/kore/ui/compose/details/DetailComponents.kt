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

import org.xbmc.kore.data.WatchedLibrary
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.derivedStateOf
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.ui.compose.components.formatTime
import org.xbmc.kore.ui.compose.components.sharedPoster
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.xbmc.kore.R

/**
 * The top of a details screen: the fanart, fading into the background, with the poster and the title over its
 * bottom. Without a poster (e.g. episodes) the art is shown alone and the title below it
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
/** Covers the status bar once the page scrolls, so text doesn't run under the clock */
@Composable
fun StatusBarScrim(listState: androidx.compose.foundation.lazy.LazyListState) {
    val scrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 200 }
    }
    val alpha by animateFloatAsState(if (scrolled) 1f else 0f, label = "status scrim")
    // Pinned to the top whatever the container's alignment
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .graphicsLayer { this.alpha = alpha }.background(MaterialTheme.colorScheme.surface))
    }
}

@Composable
fun ArtHeader(fanartUrl: String?, posterUrl: String?, title: String, lines: List<String>, onBack: () -> Unit,
              posterRatio: Float = 2f / 3f, sharedKey: String? = null) {
    val surface = MaterialTheme.colorScheme.surface
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val artHeight = minOf(maxWidth * 9 / 16, 360.dp)
        Box(Modifier.fillMaxWidth().height(artHeight)) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxSize()) {
                if (fanartUrl != null) {
                    AsyncImage(model = fanartUrl, contentDescription = null, contentScale = ContentScale.Crop)
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.35f), 0.3f to Color.Transparent, 1f to surface)))
        }
        Column {
            // The poster overlaps the bottom of the art
            Spacer(Modifier.height(if (posterUrl != null) artHeight - 72.dp else artHeight + 4.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                if (posterUrl != null) {
                    Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 6.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.sharedPoster(sharedKey).width(112.dp).aspectRatio(posterRatio)) {
                        AsyncImage(model = posterUrl, contentDescription = null, contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 3,
                         overflow = TextOverflow.Ellipsis)
                    lines.filter { it.isNotBlank() }.forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                             color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                             overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // Back, over the art
        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.35f), contentColor = Color.White,
                modifier = Modifier.statusBarsPadding().padding(8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
        }
    }
}

private enum class PlayStatus { IDLE, STARTING, STARTED }

/**
 * Play (the main action), Queue, and the watched toggle. Play shows that it's starting, then where it's playing,
 * before the app moves on. With a [resumeSeconds], Play resumes, and Play from start is offered too
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailActions(playLabel: String, player: PlayerViewModel, item: PlaylistType.Item, queueType: String,
                  watched: Boolean?, onWatched: (Boolean) -> Unit, modifier: Modifier = Modifier,
                  resumeSeconds: Int = 0) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val hostName by player.state.collectAsStateWithLifecycle()
    var status by remember { mutableStateOf(PlayStatus.IDLE) }
    fun start(resume: Boolean) {
        if (status != PlayStatus.IDLE) return
        scope.launch {
            status = PlayStatus.STARTING
            if (player.open(item, resume)) {
                status = PlayStatus.STARTED
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                delay(900)
                player.announcePlayStarted()
                delay(400)
            }
            status = PlayStatus.IDLE
        }
    }
    val resuming = resumeSeconds > 0
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val containerColor by animateColorAsState(
                if (status == PlayStatus.STARTED) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                label = "play color")
            Button(onClick = { start(resuming) }, modifier = Modifier.weight(1f).height(56.dp),
                   shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = containerColor)) {
                AnimatedContent(status, label = "play status", transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f))
                }) { shown ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (shown) {
                            PlayStatus.STARTING -> LoadingIndicator(Modifier.size(32.dp),
                                                                    color = MaterialTheme.colorScheme.onPrimary)
                            PlayStatus.STARTED -> {
                                Icon(Icons.Rounded.Cast, null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.playing_on, hostName.hostName), maxLines = 1,
                                     overflow = TextOverflow.Ellipsis)
                            }
                            PlayStatus.IDLE -> {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (resuming) stringResource(R.string.resume_from, formatTime(resumeSeconds))
                                     else playLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            FilledTonalIconButton(onClick = { player.queue(item, queueType) }, modifier = Modifier.size(56.dp),
                                  shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.queue_action))
            }
            if (watched != null) {
                FilledIconToggleButton(
                    checked = watched,
                    onCheckedChange = {
                        view.performHapticFeedback(if (it) HapticFeedbackConstants.CONFIRM
                                                   else HapticFeedbackConstants.VIRTUAL_KEY)
                        onWatched(it)
                    },
                    modifier = Modifier.size(56.dp),
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    val scale by animateFloatAsState(if (watched) 1f else 0.75f,
                                                     spring(dampingRatio = 0.4f, stiffness = 500f), label = "check")
                    Icon(if (watched) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                         stringResource(if (watched) R.string.mark_unwatched else R.string.mark_watched),
                         Modifier.scale(scale))
                }
            }
        }
        if (resuming) {
            TextButton(onClick = { start(false) }) {
                Icon(Icons.Rounded.Replay, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.play_from_start))
            }
        }
    }
}

/** Where a movie or episode was stopped, once known */
@Composable
fun rememberResumePoint(player: PlayerViewModel, movieId: Int = -1, episodeId: Int = -1, playcount: Int = 0): Int {
    val version by WatchedLibrary.version.collectAsStateWithLifecycle()
    val seconds by produceState(0, movieId, episodeId, playcount, version) {
        value = player.resumePoint(movieId = movieId, episodeId = episodeId)
    }
    return seconds
}

/** A long text, cut to a few lines until tapped */
@Composable
fun ExpandableText(text: String, modifier: Modifier = Modifier, collapsedLines: Int = 4) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier.animateContentSize().clickable { expanded = !expanded }) {
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = if (expanded) Int.MAX_VALUE else collapsedLines,
             overflow = TextOverflow.Ellipsis)
        Text(stringResource(if (expanded) R.string.show_less else R.string.show_more),
             style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
             modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun Tagline(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
         color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(horizontal = 16.dp))
}

/** The item's genres, as chips */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreChips(genres: String, modifier: Modifier = Modifier) {
    val list = genres.split("/", ",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (list.isEmpty()) return
    FlowRow(modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { SuggestionChip(onClick = {}, label = { Text(it) }) }
    }
}

/** Labeled facts, e.g. Director, Writers, Studio; blank values are left out */
@Composable
fun Facts(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val shown = facts.filter { it.second.isNotBlank() }
    if (shown.isEmpty()) return
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            shown.forEach { (label, value) ->
                Column {
                    Text(label, style = MaterialTheme.typography.labelMedium,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Kodi's rating, out of 10, with a star */
@Composable
fun RatingLine(rating: Double, votes: String?): String =
    if (rating <= 0.0) "" else buildString {
        append("★ %.1f".format(rating))
        if (!votes.isNullOrBlank() && votes != "0") append("  ").append(stringResource(R.string.votes, votes))
    }

data class CastMember(val name: String, val role: String, val photoUrl: String?)

@Composable
fun CastRow(cast: List<CastMember>) {
    if (cast.isEmpty()) return
    SectionTitle(stringResource(R.string.cast))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(cast) { member ->
            Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(80.dp)) {
                    if (member.photoUrl != null) {
                        AsyncImage(model = member.photoUrl, contentDescription = null, contentScale = ContentScale.Crop,
                                   modifier = Modifier.clip(CircleShape))
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text(member.name, style = MaterialTheme.typography.labelLarge, maxLines = 2,
                     overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                if (member.role.isNotBlank()) {
                    Text(member.role, style = MaterialTheme.typography.labelMedium, maxLines = 2,
                         overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
