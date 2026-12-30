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
package org.xbmc.kore.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityIntent
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import org.xbmc.kore.R
import org.xbmc.kore.ui.compose.MainActivity
import java.util.Date

/** Everything the widget draws, read from its state */
private data class WidgetData(
    val configured: Boolean,
    val hostName: String,
    val reachable: Boolean,
    val title: String,
    val subtitle: String,
    val playing: Boolean,
    val endsAtMinute: Long = 0,
    val minutesLeft: Int = -1,
    val resumeTitle: String = "",
    val resumeSubtitle: String = "",
    val resumeMovie: Int = -1,
    val resumeEpisode: Int = -1,
    val pending: String? = null,
)

// Text and buttons sit on darkened artwork, in white whatever the theme
private val White = ColorProvider(Color.White)
private val WhiteSoft = ColorProvider(Color(0xD9FFFFFF))
private val WhiteFaint = ColorProvider(Color(0x80FFFFFF))
private val Ink = ColorProvider(Color(0xFF1B1B1F))
/** Behind the text while artwork loads, or when there is none */
private val ArtFallback = ColorProvider(Color(0xFF2A2C33))

class NowPlayingWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    // Exact, so each layout can use the space it's actually given
    override val sizeMode = SizeMode.Exact

    // The picker shows the widget at its usual size, a 4×1 strip, not at its smallest
    override val previewSizeMode = SizeMode.Responsive(setOf(DpSize(320.dp, 64.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                Content()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            GlanceTheme {
                Body(WidgetData(configured = true, hostName = context.getString(R.string.widget_preview_host),
                                reachable = true, title = context.getString(R.string.widget_preview_title),
                                subtitle = context.getString(R.string.widget_preview_subtitle), playing = true),
                     art = null)
            }
        }
    }
}

class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        NowPlayingWidgets.forget()
        NowPlayingWidgets.refresh(context)
    }
}

@Composable
private fun Content() {
    val context = LocalContext.current
    val prefs = currentState<Preferences>()
    val data = WidgetData(
        configured = prefs[CONFIGURED] ?: true,
        hostName = prefs[HOST] ?: "",
        reachable = prefs[REACHABLE] ?: true,
        title = prefs[TITLE] ?: "",
        subtitle = prefs[SUBTITLE] ?: "",
        playing = prefs[PLAYING] ?: false,
        endsAtMinute = prefs[ENDS_AT_MINUTE] ?: 0,
        minutesLeft = prefs[MINUTES_LEFT] ?: -1,
        resumeTitle = prefs[RESUME_TITLE] ?: "",
        resumeSubtitle = prefs[RESUME_SUBTITLE] ?: "",
        resumeMovie = prefs[RESUME_MOVIE] ?: -1,
        resumeEpisode = prefs[RESUME_EPISODE] ?: -1,
        pending = prefs[PENDING],
    )
    val showsArt = data.title.isNotEmpty() || data.resumeTitle.isNotEmpty()
    val art = prefs[ART_FILE].orEmpty()
    Body(data, if (showsArt && art.isNotEmpty()) loadArt(context, art) else null)
}

private fun loadArt(context: Context, name: String): Bitmap? {
    val file = NowPlayingWidgets.artFile(context, name)
    return if (file.exists()) BitmapFactory.decodeFile(file.path) else null
}

/** Opens the app with the player showing, on top of whatever screen it was on */
private fun openPlayer(context: Context): Action =
    actionStartActivityIntent(Intent(context, MainActivity::class.java)
                                  .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))

/** "Ends 9:42 PM" while playing, "Paused · 42 min left" when paused */
private fun status(context: Context, data: WidgetData): String {
    if (data.playing) {
        return if (data.endsAtMinute > 0) {
            context.getString(R.string.widget_ends_at,
                              DateFormat.getTimeFormat(context).format(Date(data.endsAtMinute * 60_000)))
        } else ""
    }
    return listOfNotNull(context.getString(R.string.widget_paused),
                         if (data.minutesLeft > 0) context.getString(R.string.widget_minutes_left, data.minutesLeft)
                         else null).joinToString(" · ")
}

@Composable
private fun Body(data: WidgetData, art: Bitmap?) {
    val context = LocalContext.current
    val size = LocalSize.current
    val strip = size.height < 100.dp
    val onArt = data.reachable && data.configured && (data.title.isNotEmpty() || data.resumeTitle.isNotEmpty())
    val onClick = when {
        !data.configured -> actionStartActivity<MainActivity>()
        !data.reachable -> actionRunCallback<RetryAction>()
        data.title.isEmpty() -> actionStartActivity<MainActivity>()
        else -> openPlayer(context)
    }

    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground()
            .background(if (onArt) ArtFallback else GlanceTheme.colors.widgetBackground)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .clickable(onClick),
    ) {
        when {
            !data.configured -> Message(context.getString(R.string.app_name), context.getString(R.string.widget_add_host))
            !data.reachable -> Message(
                data.hostName.ifEmpty { context.getString(R.string.app_name) },
                data.pending ?: context.getString(R.string.widget_tap_to_retry))
            data.title.isEmpty() && data.resumeTitle.isEmpty() ->
                Message(context.getString(R.string.nothing_playing), data.pending ?: data.hostName, refresh = true)
            else -> {
                Backdrop(art, strip)
                if (data.title.isEmpty()) Resume(data, strip) else if (strip) Strip(data) else Card(data)
            }
        }
    }
}

/** The artwork filling the widget, darkened where the text sits */
@Composable
private fun Backdrop(art: Bitmap?, strip: Boolean) {
    if (art != null) {
        Image(ImageProvider(art), contentDescription = null, contentScale = ContentScale.Crop,
              modifier = GlanceModifier.fillMaxSize())
    }
    Image(ImageProvider(if (strip) R.drawable.widget_scrim_start else R.drawable.widget_scrim),
          contentDescription = null, contentScale = ContentScale.FillBounds, modifier = GlanceModifier.fillMaxSize())
}

/** Nothing to show: the media center's name and why, in the middle */
@Composable
private fun Message(heading: String, text: String, refresh: Boolean = false) {
    val size = LocalSize.current
    if (size.height < 100.dp) {
        Row(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            MessageIcon()
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(heading, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp,
                                                             fontWeight = FontWeight.Medium))
                Text(text, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp))
            }
            if (refresh) Refresh(enabled = true, GlanceTheme.colors.onSurfaceVariant, 44)
        }
    } else {
        Column(GlanceModifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
               verticalAlignment = Alignment.CenterVertically) {
            MessageIcon()
            Spacer(GlanceModifier.height(10.dp))
            Text(heading, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp,
                                                         fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
            Text(text, maxLines = 2, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp,
                                                      textAlign = TextAlign.Center))
            if (refresh) Refresh(enabled = true, GlanceTheme.colors.onSurfaceVariant, 44)
        }
    }
}

@Composable
private fun MessageIcon() {
    Box(GlanceModifier.size(40.dp).cornerRadius(20.dp).background(GlanceTheme.colors.secondaryContainer),
        contentAlignment = Alignment.Center) {
        Image(ImageProvider(R.drawable.ic_round_devices_24), contentDescription = null,
              colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer), modifier = GlanceModifier.size(22.dp))
    }
}

/** One row: title on the left, buttons on the right */
@Composable
private fun Strip(data: WidgetData) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= 250.dp
    Row(GlanceModifier.fillMaxSize().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(data.title, maxLines = 1, style = TextStyle(color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            SecondLine(data.pending ?: if (data.playing) data.subtitle else status(context, data), 12.sp)
        }
        Controls(data, previous = wide, playSize = 44)
    }
}

/** Larger: the title big at the bottom left, buttons at the bottom right */
@Composable
private fun Card(data: WidgetData) {
    val context = LocalContext.current
    val size = LocalSize.current
    val roomy = size.width >= 250.dp
    Column(GlanceModifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.Bottom) {
        // Where it plays and when it ends, under the title
        val details = listOfNotNull(data.hostName.takeIf { it.isNotEmpty() }, status(context, data).takeIf { it.isNotEmpty() })
            .joinToString(" · ")
        if (roomy) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(data.title, maxLines = 2,
                         style = TextStyle(color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                    SecondLine(data.pending ?: data.subtitle, 14.sp)
                    SecondLine(details, 12.sp)
                }
                Spacer(GlanceModifier.width(8.dp))
                Controls(data, previous = true, playSize = 52)
            }
        } else {
            // Square: the title gets the full width, the buttons go under it
            Text(data.title, maxLines = 2, style = TextStyle(color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            SecondLine(data.pending ?: data.subtitle.ifEmpty { details }, 13.sp)
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Controls(data, previous = false, playSize = 44)
            }
        }
    }
}

/** Nothing playing: picks up the last unfinished movie or episode */
@Composable
private fun Resume(data: WidgetData, strip: Boolean) {
    val context = LocalContext.current
    val enabled = data.pending == null
    val button = @Composable { size: Int ->
        CircleIconButton(
            ImageProvider(R.drawable.ic_round_play_arrow_24), context.getString(R.string.resume),
            onClick = actionRunCallback<ResumeAction>(actionParametersOf(
                ResumeAction.MOVIE_ID to data.resumeMovie, ResumeAction.EPISODE_ID to data.resumeEpisode)),
            enabled = enabled, backgroundColor = if (enabled) White else WhiteFaint, contentColor = Ink,
            modifier = GlanceModifier.size(size.dp))
    }
    // The resume button says enough of why this is here: the title comes first, as when it plays
    if (strip) {
        Row(GlanceModifier.fillMaxSize().padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(data.resumeTitle, maxLines = 1,
                     style = TextStyle(color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                SecondLine(data.pending ?: data.resumeSubtitle, 12.sp)
            }
            Refresh(enabled, White, 38)
            button(44)
        }
    } else {
        Column(GlanceModifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(data.resumeTitle, maxLines = 2,
                         style = TextStyle(color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                    SecondLine(data.pending ?: data.resumeSubtitle, 14.sp)
                }
                Spacer(GlanceModifier.width(8.dp))
                Refresh(enabled, White, 44)
                button(52)
            }
        }
    }
}

/** Asks the media center again: started from the TV with the app closed, nothing tells the widget */
@Composable
private fun Refresh(enabled: Boolean, color: ColorProvider, size: Int) {
    CircleIconButton(ImageProvider(R.drawable.ic_round_refresh_24), LocalContext.current.getString(R.string.refresh),
                     onClick = actionRunCallback<RetryAction>(), enabled = enabled, backgroundColor = null,
                     contentColor = if (enabled) color else WhiteFaint, modifier = GlanceModifier.size(size.dp))
}

@Composable
private fun SecondLine(text: String, fontSize: TextUnit) {
    if (text.isEmpty()) return
    Text(text, maxLines = 1, style = TextStyle(color = WhiteSoft, fontSize = fontSize))
}

@Composable
private fun Controls(data: WidgetData, previous: Boolean, playSize: Int) {
    val context = LocalContext.current
    // While a skip is on its way, the buttons rest, so a second tap can't skip twice
    val enabled = data.pending == null
    val side = (playSize * 0.85f).toInt()
    val sideColor = if (enabled) White else WhiteFaint
    if (previous) {
        CircleIconButton(ImageProvider(R.drawable.ic_round_skip_previous_24), context.getString(R.string.previous),
                         onClick = actionRunCallback<PreviousAction>(), enabled = enabled, backgroundColor = null,
                         contentColor = sideColor, modifier = GlanceModifier.size(side.dp))
    }
    CircleIconButton(
        ImageProvider(if (data.playing) R.drawable.ic_round_pause_24 else R.drawable.ic_round_play_arrow_24),
        context.getString(if (data.playing) R.string.pause else R.string.play),
        onClick = actionRunCallback<PlayPauseAction>(), enabled = enabled,
        backgroundColor = if (enabled) White else WhiteFaint, contentColor = Ink,
        modifier = GlanceModifier.size(playSize.dp))
    CircleIconButton(ImageProvider(R.drawable.ic_round_skip_next_24), context.getString(R.string.next),
                     onClick = actionRunCallback<NextAction>(), enabled = enabled, backgroundColor = null,
                     contentColor = sideColor, modifier = GlanceModifier.size(side.dp))
}
