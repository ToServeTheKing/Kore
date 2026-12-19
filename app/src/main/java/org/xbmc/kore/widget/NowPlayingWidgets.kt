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

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.preference.PreferenceManager
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.xbmc.kore.R
import org.xbmc.kore.data.await
import org.xbmc.kore.data.describe
import org.xbmc.kore.data.koreImageLoader
import org.xbmc.kore.data.loadInProgress
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.ApiMethod
import org.xbmc.kore.jsonrpc.method.Player
import org.xbmc.kore.jsonrpc.type.ListType
import org.xbmc.kore.jsonrpc.type.PlayerType
import org.xbmc.kore.jsonrpc.type.PlaylistType
import java.io.File

/** Something started but not finished, offered when nothing plays */
data class ResumeOffer(val title: String, val subtitle: String, val artUrl: String?, val movieId: Int,
                       val episodeId: Int)

/** What the widget shows */
data class WidgetSnapshot(
    val configured: Boolean = true,
    val hostName: String = "",
    val reachable: Boolean = true,
    val title: String = "",
    val subtitle: String = "",
    val artUrl: String? = null,
    val playing: Boolean = false,
    /** When the playing item ends, in whole minutes since the epoch, or 0 when unknown */
    val endsAtMinute: Long = 0,
    /** Minutes left of the item, or -1 when unknown */
    val minutesLeft: Int = -1,
    val resume: ResumeOffer? = null,
) {
    val active get() = title.isNotEmpty()

    companion object {
        /** The playing item, timed from Kodi's elapsed and total seconds, rounded to the minute so it rarely changes */
        fun playing(hostName: String, title: String, subtitle: String, artUrl: String?, playing: Boolean,
                    elapsedSeconds: Int, totalSeconds: Int): WidgetSnapshot {
            val left = if (totalSeconds > 0) (totalSeconds - elapsedSeconds).coerceAtLeast(0) else -1
            return WidgetSnapshot(
                hostName = hostName, title = title, subtitle = subtitle, artUrl = artUrl, playing = playing,
                endsAtMinute = if (left >= 0 && playing) (System.currentTimeMillis() / 1000 + left + 30) / 60 else 0,
                minutesLeft = if (left >= 0) (left + 59) / 60 else -1)
        }
    }
}

internal val CONFIGURED = booleanPreferencesKey("configured")
internal val HOST = stringPreferencesKey("host")
internal val REACHABLE = booleanPreferencesKey("reachable")
internal val TITLE = stringPreferencesKey("title")
internal val SUBTITLE = stringPreferencesKey("subtitle")
internal val PLAYING = booleanPreferencesKey("playing")
internal val ENDS_AT_MINUTE = longPreferencesKey("ends_at_minute")
internal val MINUTES_LEFT = intPreferencesKey("minutes_left")
internal val RESUME_TITLE = stringPreferencesKey("resume_title")
internal val RESUME_SUBTITLE = stringPreferencesKey("resume_subtitle")
internal val RESUME_MOVIE = intPreferencesKey("resume_movie")
internal val RESUME_EPISODE = intPreferencesKey("resume_episode")
internal val ART_VERSION = longPreferencesKey("art_version")
/** What a button is doing, such as "Skipping…"; the buttons rest meanwhile */
internal val PENDING = stringPreferencesKey("pending")

/**
 * Keeps the now playing widgets up to date. The app publishes its player state while it's open, the media session
 * service while something plays in the background, and the widget asks the media center itself when it's added and
 * after its buttons are pressed.
 */
object NowPlayingWidgets {
    private const val PREVIEW_VERSION = 4
    private const val PREVIEW_VERSION_KEY = "widget_preview_version"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutex = Mutex()
    private var last: WidgetSnapshot? = null
    private var offer: ResumeOffer? = null
    private var imageLoader: ImageLoader? = null

    private val itemFields = arrayOf(
        ListType.FieldsAll.ART, ListType.FieldsAll.ARTIST, ListType.FieldsAll.ALBUM, ListType.FieldsAll.DISPLAYARTIST,
        ListType.FieldsAll.EPISODE, ListType.FieldsAll.FANART, ListType.FieldsAll.SEASON, ListType.FieldsAll.SHOWTITLE,
        ListType.FieldsAll.TAGLINE, ListType.FieldsAll.THUMBNAIL, ListType.FieldsAll.TITLE, ListType.FieldsAll.YEAR,
    )

    /** Makes the next publish write every widget, as a newly placed one has nothing yet */
    internal fun forget() {
        last = null
    }

    internal fun artFile(context: Context) = File(context.filesDir, "widget/art.jpg")

    private suspend fun write(context: Context, change: (MutablePreferences) -> Unit) {
        GlanceAppWidgetManager(context).getGlanceIds(NowPlayingWidget::class.java).forEach { id ->
            updateAppWidgetState(context, id) { prefs -> change(prefs) }
            NowPlayingWidget().update(context, id)
        }
    }

    private suspend fun hasWidgets(context: Context) =
        GlanceAppWidgetManager(context).getGlanceIds(NowPlayingWidget::class.java).isNotEmpty()

    /**
     * Shows [snapshot] on every placed widget; does nothing when none are placed or nothing changed. The text shows
     * at once; new artwork follows when it has loaded, with a placeholder of the same size meanwhile, so nothing moves.
     * When nothing plays, the widget offers what was last left unfinished.
     */
    suspend fun publish(context: Context, incoming: WidgetSnapshot) {
        val app = context.applicationContext
        if (!hasWidgets(app)) return
        val idle = !incoming.active && incoming.configured && incoming.reachable
        // Keep the offer already found, so an idle update from the app doesn't drop it
        val snapshot = if (idle && incoming.resume == null) incoming.copy(resume = offer, artUrl = offer?.artUrl)
                       else incoming
        val (artChanged, becameIdle) = mutex.withLock {
            if (snapshot == last) return
            val previous = last
            val artChanged = previous == null || snapshot.artUrl != previous.artUrl
            last = snapshot
            write(app) { prefs ->
                prefs[CONFIGURED] = snapshot.configured
                prefs[HOST] = snapshot.hostName
                prefs[REACHABLE] = snapshot.reachable
                prefs[TITLE] = snapshot.title
                prefs[SUBTITLE] = snapshot.subtitle
                prefs[PLAYING] = snapshot.playing
                prefs[ENDS_AT_MINUTE] = snapshot.endsAtMinute
                prefs[MINUTES_LEFT] = snapshot.minutesLeft
                val resume = snapshot.resume
                prefs[RESUME_TITLE] = resume?.title ?: ""
                prefs[RESUME_SUBTITLE] = resume?.subtitle ?: ""
                prefs[RESUME_MOVIE] = resume?.movieId ?: -1
                prefs[RESUME_EPISODE] = resume?.episodeId ?: -1
                prefs.remove(PENDING)
                if (artChanged) prefs[ART_VERSION] = 0L
            }
            val wasIdle = previous != null && !previous.active && previous.configured && previous.reachable
            artChanged to (idle && !wasIdle)
        }
        if (becameIdle) scope.launch { findOffer(app) }
        if (!artChanged || snapshot.artUrl == null) return
        // Outside the lock, so a newer item isn't held up by this one's artwork
        val bitmap = loadBitmap(app, snapshot.artUrl) ?: return
        mutex.withLock {
            if (last?.artUrl != snapshot.artUrl) return
            withContext(Dispatchers.IO) {
                val file = artFile(app)
                file.parentFile?.mkdirs()
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            }
            write(app) { prefs -> prefs[ART_VERSION] = System.currentTimeMillis() }
        }
    }

    /** Looks for the most recent unfinished movie or episode, to offer while nothing plays */
    private suspend fun findOffer(context: Context) {
        val found = try {
            withTimeout(8000) { loadInProgress(HostManager.getInstance(context)).firstOrNull() }
        } catch (_: Exception) {
            return
        }
        val newOffer = found?.let { ResumeOffer(it.title, it.subtitle, it.artUrl, it.movieId, it.episodeId) }
        if (newOffer == offer) return
        offer = newOffer
        val current = last ?: return
        if (!current.active && current.reachable) publish(context, current.copy(resume = newOffer, artUrl = newOffer?.artUrl))
    }

    private suspend fun setPending(context: Context, text: String?) {
        write(context) { prefs -> if (text == null) prefs.remove(PENDING) else prefs[PENDING] = text }
    }

    /** For the media session service: shows the playing [item], or nothing playing when it's null */
    @JvmStatic
    fun publishItem(context: Context, item: ListType.ItemsAll?, properties: PlayerType.PropertyValue?,
                    playing: Boolean) {
        val app = context.applicationContext
        scope.launch { publish(app, snapshotOf(app, item, properties, playing)) }
    }

    /** Asks the media center what's playing and shows it */
    @JvmStatic
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { fetchAndPublish(app) }
    }

    /** Gives the widget picker a picture of the widget (Android 15 and later), once per version of its look */
    @JvmStatic
    fun updatePickerPreview(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val app = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        if (prefs.getInt(PREVIEW_VERSION_KEY, 0) == PREVIEW_VERSION) return
        scope.launch {
            try {
                val result = GlanceAppWidgetManager(app).setWidgetPreviews(NowPlayingWidgetReceiver::class)
                if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
                    prefs.edit().putInt(PREVIEW_VERSION_KEY, PREVIEW_VERSION).apply()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun snapshotOf(context: Context, item: ListType.ItemsAll?, properties: PlayerType.PropertyValue?,
                           playing: Boolean): WidgetSnapshot {
        val host = HostManager.getInstance(context).hostInfo ?: return WidgetSnapshot(configured = false)
        if (item == null) return WidgetSnapshot(hostName = host.name)
        val description = describe(item)
        // The wide fanart suits the widget's shape better than a poster
        val art = item.fanart?.takeIf { it.isNotBlank() } ?: description.art
        return WidgetSnapshot.playing(host.name, description.title, description.subtitle,
                                      host.getImageUrl(art), playing,
                                      properties?.time?.toSeconds() ?: 0, properties?.totaltime?.toSeconds() ?: 0)
    }

    private suspend fun fetchAndPublish(context: Context) {
        val hostManager = HostManager.getInstance(context)
        val host = hostManager.hostInfo ?: return publish(context, WidgetSnapshot(configured = false))
        val snapshot = try {
            withTimeout(6000) {
                val connection = hostManager.connection
                val player = Player.GetActivePlayers().await(connection).firstOrNull()
                if (player == null) {
                    WidgetSnapshot(hostName = host.name)
                } else {
                    val properties = Player.GetProperties(player.playerid, PlayerType.PropertyName.SPEED,
                                                          PlayerType.PropertyName.TIME,
                                                          PlayerType.PropertyName.TOTALTIME).await(connection)
                    val item = Player.GetItem(player.playerid, *itemFields).await(connection)
                    snapshotOf(context, item, properties, properties.speed != 0)
                }
            }
        } catch (e: Exception) {
            WidgetSnapshot(hostName = host.name, reachable = false)
        }
        publish(context, snapshot)
    }

    /** Checks the media center again, from a widget that couldn't reach it */
    internal suspend fun retry(context: Context) {
        val app = context.applicationContext
        setPending(app, app.getString(R.string.host_checking))
        forget()
        fetchAndPublish(app)
        setPending(app, null)
    }

    /**
     * Sends a player command from a widget button, then shows the result. [pending] says what's happening until the
     * media center answers, and keeps the buttons from being pressed twice meanwhile.
     */
    internal suspend fun control(context: Context, pending: String? = null,
                                 optimistic: ((WidgetSnapshot) -> WidgetSnapshot)? = null,
                                 settle: Long = 500, command: (Int) -> ApiMethod<*>) {
        val app = context.applicationContext
        val connection = HostManager.getInstance(app).connection
        if (pending != null) setPending(app, pending)
        last?.let { current -> optimistic?.let { publish(app, it(current)) } }
        try {
            withTimeout(6000) {
                val player = Player.GetActivePlayers().await(connection).firstOrNull() ?: return@withTimeout
                command(player.playerid).await(connection)
            }
            delay(settle)
        } catch (_: Exception) {
        }
        fetchAndPublish(app)
        // Skipping past the last item leaves the same one playing, which publishes nothing
        if (pending != null) setPending(app, null)
    }

    /** Resumes the offered movie or episode */
    internal suspend fun resume(context: Context, movieId: Int, episodeId: Int) {
        val app = context.applicationContext
        val item = PlaylistType.Item().apply {
            if (movieId >= 0) movieid = movieId else episodeid = episodeId
        }
        setPending(app, app.getString(R.string.widget_starting))
        try {
            withTimeout(6000) { Player.Open(item, true).await(HostManager.getInstance(app).connection) }
            delay(1200)
        } catch (_: Exception) {
        }
        fetchAndPublish(app)
        setPending(app, null)
    }

    private suspend fun loadBitmap(context: Context, url: String): Bitmap? {
        val loader = imageLoader ?: koreImageLoader(context).also { imageLoader = it }
        // Sharp across the whole widget, yet small enough for the size limit of a widget update
        val request = ImageRequest.Builder(context).data(url).size(720).allowHardware(false).build()
        return (loader.execute(request) as? SuccessResult)?.image?.toBitmap()
    }
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        NowPlayingWidgets.control(context, optimistic = { it.copy(playing = !it.playing) }, settle = 300) {
            Player.PlayPause(it)
        }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        NowPlayingWidgets.control(context, pending = context.getString(R.string.widget_skipping)) {
            Player.GoTo(it, Player.GoTo.NEXT)
        }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        NowPlayingWidgets.control(context, pending = context.getString(R.string.widget_going_back)) {
            Player.GoTo(it, Player.GoTo.PREVIOUS)
        }
}

class ResumeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        NowPlayingWidgets.resume(context, parameters[MOVIE_ID] ?: -1, parameters[EPISODE_ID] ?: -1)

    companion object {
        val MOVIE_ID = ActionParameters.Key<Int>("movie_id")
        val EPISODE_ID = ActionParameters.Key<Int>("episode_id")
    }
}

class RetryAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        NowPlayingWidgets.retry(context)
}
