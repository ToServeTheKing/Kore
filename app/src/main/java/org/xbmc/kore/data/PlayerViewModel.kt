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

import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.xbmc.kore.host.HostConnection
import org.xbmc.kore.jsonrpc.method.AudioLibrary
import org.xbmc.kore.jsonrpc.type.AudioType
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.xbmc.kore.eventclient.ButtonCodes
import org.xbmc.kore.eventclient.EventServerConnection
import org.xbmc.kore.eventclient.PacketBUTTON
import org.xbmc.kore.host.HostConnectionObserver
import org.xbmc.kore.service.MediaSessionService
import org.xbmc.kore.widget.NowPlayingWidgets
import org.xbmc.kore.widget.WidgetSnapshot
import org.xbmc.kore.host.HostInfo
import org.xbmc.kore.host.actions.GetPlaylist
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.ApiMethod
import org.xbmc.kore.jsonrpc.method.Application as KodiApplication
import org.xbmc.kore.jsonrpc.method.GUI
import org.xbmc.kore.jsonrpc.method.Input
import org.xbmc.kore.jsonrpc.method.Player
import org.xbmc.kore.jsonrpc.method.Playlist
import org.xbmc.kore.jsonrpc.method.Settings as KodiSettings
import org.xbmc.kore.jsonrpc.method.VideoLibrary
import org.xbmc.kore.jsonrpc.method.XBMC
import org.xbmc.kore.jsonrpc.type.PlaylistType
import org.xbmc.kore.jsonrpc.type.VideoType
import org.xbmc.kore.utils.UIUtils
import org.xbmc.kore.R
import org.xbmc.kore.jsonrpc.method.System as KodiSystem
import org.xbmc.kore.jsonrpc.notification.Player.NotificationsData
import org.xbmc.kore.jsonrpc.type.GlobalType
import org.xbmc.kore.jsonrpc.type.ListType
import org.xbmc.kore.jsonrpc.type.PlayerType

enum class ConnectionState { CONNECTING, CONNECTED, ERROR }
enum class PlaybackState { STOPPED, PLAYING, PAUSED }

/** Whether the playing item can be played faster or slower */
enum class TempoStatus {
    AVAILABLE,
    /** Kodi's "Sync playback to display" is off, which it needs for this */
    NEEDS_DISPLAY_SYNC,
    UNAVAILABLE
}

data class MediaStream(val index: Int, val name: String)

/** An item of the queue (Kodi's current playlist), [position] being its index in it */
data class QueueItem(val position: Int, val title: String, val subtitle: String, val artUrl: String?,
                     val durationSeconds: Int, val item: PlaylistType.Item? = null)

/** A message for the snackbar, with an optional action such as Undo */
data class UiMessage(val text: String, val actionLabel: String? = null, val action: (() -> Unit)? = null)

/** Something started from the app's library that's in progress on the media center */
data class InProgressItem(val title: String, val subtitle: String, val artUrl: String?, val progress: Float,
                          val item: PlaylistType.Item, val movieId: Int = -1, val tvshowId: Int = -1,
                          val episodeId: Int = -1, val lastPlayed: String = "", val secondsLeft: Int = 0)

/** Everything the UI shows about the current host and what's playing on it */
data class PlayerState(
    val hostName: String = "",
    val hasHost: Boolean = false,
    val connection: ConnectionState = ConnectionState.CONNECTING,
    val playback: PlaybackState = PlaybackState.STOPPED,
    val playerId: Int = -1,
    val playerType: String = "",
    val playlistId: Int = -1,
    /** Position of the playing item in the queue */
    val queuePosition: Int = -1,
    val title: String = "",
    val subtitle: String = "",
    val artUrl: String? = null,
    val fanartUrl: String? = null,
    val timeSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val speed: Int = 0,
    /** How fast it plays, 1 being normal, while [speed] is 1 */
    val tempo: Double = 1.0,
    val canSeek: Boolean = false,
    val volume: Int = 0,
    val muted: Boolean = false,
    val repeat: String = PlayerType.Repeat.OFF,
    val shuffled: Boolean = false,
    val audioStreams: List<MediaStream> = emptyList(),
    val currentAudioStream: Int = -1,
    val subtitles: List<MediaStream> = emptyList(),
    val currentSubtitle: Int = -1,
    val subtitlesEnabled: Boolean = false,
) {
    val isActive get() = playback != PlaybackState.STOPPED
    val isVideo get() = playerType == PlayerType.GetActivePlayersReturnType.VIDEO
}

/** A sleep timer: playback stops at [endsAt] (elapsed realtime), or when the playing item ends */
data class SleepTimer(val endsAt: Long = 0, val totalMillis: Long = 0, val endOfItem: Boolean = false)

/**
 * The sleep timer, kept outside the screen so it carries on when the app is in the background (as long as its
 * process lives: the media session keeps it alive while something plays)
 */
object SleepTimers {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _timer = MutableStateFlow<SleepTimer?>(null)
    val timer: StateFlow<SleepTimer?> = _timer.asStateFlow()
    /** Title of the item playing when "end of item" was chosen */
    internal var itemTitle: String? = null

    fun start(context: Context, minutes: Int) {
        cancel()
        val millis = minutes * 60_000L
        _timer.value = SleepTimer(SystemClock.elapsedRealtime() + millis, millis)
        job = scope.launch {
            delay(millis)
            stopPlayback(context.applicationContext)
        }
    }

    fun endOfItem(title: String) {
        cancel()
        itemTitle = title
        _timer.value = SleepTimer(endOfItem = true)
    }

    fun cancel() {
        job?.cancel()
        job = null
        itemTitle = null
        _timer.value = null
    }

    internal fun stopPlayback(context: Context) {
        cancel()
        val connection = HostManager.getInstance(context).connection ?: return
        scope.launch {
            try {
                Player.GetActivePlayers().await(connection).forEach { Player.Stop(it.playerid).await(connection) }
            } catch (e: KodiException) {
                // Nothing playing any more
            }
        }
    }
}

/** A media center's state, for the host switcher */
data class HostStatus(val reachable: Boolean, val playing: String? = null)

/** An album, for the rows on top of Music */
data class AlbumSummary(val id: Int, val title: String, val artist: String, val thumbnailUrl: String?)

/** Kodi asked for text input (e.g. a search field is focused on the TV) */
data class InputRequest(val title: String, val value: String)

/** How long a seek made in the app is shown before trusting what the media center says, in ms */
private const val SEEK_HOLD = 1500L

/** D-pad and other remote keys */
enum class RemoteKey { UP, DOWN, LEFT, RIGHT, SELECT, BACK, HOME, INFO, CODEC_INFO, CONTEXT_MENU, OSD }

/** Kodi windows that can be opened on the TV */
enum class KodiWindow { HOME, MOVIES, TV_SHOWS, MUSIC, TV_CHANNELS, PICTURES, VIDEOS, ADDONS, WEATHER, SETTINGS }

/**
 * Activity-scoped state of the current host's player, shared by the remote, the mini player and the player sheet.
 * It bridges the [HostConnectionObserver] callbacks to a [StateFlow], and sends remote and playback commands.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application),
    HostConnectionObserver.PlayerEventsObserver,
    HostConnectionObserver.PlaylistEventsObserver,
    HostConnectionObserver.ApplicationEventsObserver,
    HostConnectionObserver.LibraryEventsObserver,
    HostConnectionObserver.ConnectionStatusObserver {

    private val hostManager = HostManager.getInstance(application)
    private var observer: HostConnectionObserver? = null
    private var eventServer: EventServerConnection? = null
    private var ticker: Job? = null

    /** Where playback was at a time of [SystemClock.elapsedRealtime], and how fast it has run since */
    private class Clock(val millis: Long, val at: Long, val rate: Double) {
        fun millisAt(now: Long) = millis + ((now - at) * rate).toLong()
    }
    private var clock = Clock(0, 0, 0.0)
    /** Until when a seek made here counts for more than what the media center says, which may be from before it */
    private var seekHeldUntil = 0L

    private var observedHostId = -1
    private var stoppedObservingAt = 0L
    /** Whether to check the synced library against the media center when it next answers */
    private var refreshOnConnect = true

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    /** The items in the queue of what's playing */
    val queue: StateFlow<List<QueueItem>> = _queue.asStateFlow()
    private var playlists: List<GetPlaylist.GetPlaylistResult> = emptyList()

    private val _volumeOverlay = MutableStateFlow(false)
    /** Whether to briefly show the volume, after the phone's volume keys changed it */
    val volumeOverlay: StateFlow<Boolean> = _volumeOverlay.asStateFlow()
    private var volumeOverlayJob: Job? = null

    fun flashVolume() {
        _volumeOverlay.value = true
        volumeOverlayJob?.cancel()
        volumeOverlayJob = viewModelScope.launch {
            delay(1500)
            _volumeOverlay.value = false
        }
    }

    private val _inputRequests = MutableSharedFlow<InputRequest>(extraBufferCapacity = 1)
    val inputRequests: SharedFlow<InputRequest> = _inputRequests

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    /** Confirmations and errors to show to the user, some with an Undo */
    val messages: SharedFlow<UiMessage> = _messages

    private val connection get() = hostManager.connection

    private val _openPlayer = MutableStateFlow(false)
    /** Whether something outside the app, such as the home screen widget, asked to show the full player */
    val openPlayer: StateFlow<Boolean> = _openPlayer.asStateFlow()
    fun requestOpenPlayer() { _openPlayer.value = true }
    fun openPlayerHandled() { _openPlayer.value = false }

    init {
        // Home screen widgets follow what the app sees while it's open
        viewModelScope.launch {
            // Only what a connected media center reports, or that there is none: the state before connecting says
            // nothing about either
            _state.filter { it.connection != ConnectionState.CONNECTING || hostManager.hostInfo == null }
                .map { s ->
                    if (hostManager.hostInfo == null) WidgetSnapshot(configured = false)
                    else if (s.connection == ConnectionState.ERROR) WidgetSnapshot(hostName = s.hostName, reachable = false)
                    else if (s.playback == PlaybackState.STOPPED || s.title.isEmpty()) WidgetSnapshot(hostName = s.hostName)
                    else WidgetSnapshot.playing(s.hostName, s.title, s.subtitle, s.fanartUrl ?: s.artUrl,
                                                s.playback == PlaybackState.PLAYING, s.timeSeconds, s.totalSeconds, s.tempo)
                }
                .distinctUntilChanged()
                .collect { NowPlayingWidgets.publish(getApplication(), it) }
        }
        // What the widget offers to resume may have been watched, or something else left unfinished since
        viewModelScope.launch {
            WatchedLibrary.version.drop(1).collect { NowPlayingWidgets.refreshOffer(getApplication()) }
        }
    }

    /** (Re)starts observing the current host. Call when the screen starts, or after switching hosts */
    fun startObserving() {
        stopObserving()
        val hostInfo: HostInfo? = hostManager.hostInfo
        // Back to the app after a moment: what it showed is still about right, and better than nothing until the
        // media center answers
        val recent = SystemClock.elapsedRealtime() - stoppedObservingAt < 60_000
        if (recent && hostInfo != null && hostInfo.id == observedHostId &&
            _state.value.connection == ConnectionState.CONNECTED) {
            _state.update { it.copy(hostName = hostInfo.name ?: "") }
            startTicker()
        } else {
            _state.value = PlayerState(hostName = hostInfo?.name ?: "", hasHost = hostInfo != null)
            playlists = emptyList()
            _queue.value = emptyList()
        }
        observedHostId = hostInfo?.id ?: -1
        refreshOnConnect = true
        if (hostInfo == null) return
        observer = hostManager.hostConnectionObserver?.also {
            it.registerConnectionStatusObserver(this)
            it.registerPlayerObserver(this)
            it.registerApplicationObserver(this)
            it.registerPlaylistObserver(this)
            it.registerLibraryObserver(this)
        }
        if (hostInfo.useEventServer) {
            eventServer = EventServerConnection(hostInfo, { success -> if (!success) eventServer = null },
                                              android.os.Handler(android.os.Looper.getMainLooper()))
        }
    }

    fun stopObserving() {
        observer?.let {
            it.unregisterPlayerObserver(this)
            it.unregisterApplicationObserver(this)
            it.unregisterPlaylistObserver(this)
            it.unregisterLibraryObserver(this)
            it.unregisterConnectionStatusObserver(this)
            stoppedObservingAt = SystemClock.elapsedRealtime()
        }
        observer = null
        eventServer?.quit()
        eventServer = null
        ticker?.cancel()
    }

    override fun onCleared() = stopObserving()

    // Commands

    private fun <T> run(method: ApiMethod<T>, onError: () -> Unit = {}) =
        method.send(connection) { e ->
            onError()
            _messages.tryEmit(UiMessage(e.message ?: "Error ${e.code}"))
        }

    private val eventServerButtons = mapOf(
        RemoteKey.UP to ButtonCodes.REMOTE_UP, RemoteKey.DOWN to ButtonCodes.REMOTE_DOWN,
        RemoteKey.LEFT to ButtonCodes.REMOTE_LEFT, RemoteKey.RIGHT to ButtonCodes.REMOTE_RIGHT,
        RemoteKey.SELECT to ButtonCodes.REMOTE_SELECT
    )

    fun press(key: RemoteKey) {
        // The event server responds faster to navigation keys, when enabled
        val server = eventServer
        val button = eventServerButtons[key]
        if (server != null && button != null) {
            server.sendPacket(PacketBUTTON(ButtonCodes.MAP_REMOTE, button, false, true, true, 0.toShort(), 0.toByte()))
            return
        }
        run(when (key) {
            RemoteKey.UP -> Input.Up()
            RemoteKey.DOWN -> Input.Down()
            RemoteKey.LEFT -> Input.Left()
            RemoteKey.RIGHT -> Input.Right()
            RemoteKey.SELECT -> Input.Select()
            RemoteKey.BACK -> Input.Back()
            RemoteKey.HOME -> Input.Home()
            RemoteKey.INFO -> Input.ExecuteAction(Input.ExecuteAction.INFO)
            // Kodi 17 shows codec details in a different window
            RemoteKey.CODEC_INFO -> Input.ExecuteAction(
                if (hostManager.hostInfo?.isKryptonOrLater == true) Input.ExecuteAction.PLAYERPROCESSINFO
                else Input.ExecuteAction.CODECINFO)
            RemoteKey.CONTEXT_MENU -> Input.ExecuteAction(Input.ExecuteAction.CONTEXTMENU)
            RemoteKey.OSD -> Input.ExecuteAction(Input.ExecuteAction.OSD)
        })
    }

    fun openOnTv(window: KodiWindow) = run(when (window) {
        KodiWindow.HOME -> GUI.ActivateWindow(GUI.ActivateWindow.HOME)
        KodiWindow.MOVIES -> GUI.ActivateWindow(GUI.ActivateWindow.VIDEOS, GUI.ActivateWindow.PARAM_MOVIE_TITLES)
        KodiWindow.TV_SHOWS -> GUI.ActivateWindow(GUI.ActivateWindow.VIDEOS, GUI.ActivateWindow.PARAM_TV_SHOWS_TITLES)
        KodiWindow.MUSIC -> GUI.ActivateWindow(GUI.ActivateWindow.MUSIC, GUI.ActivateWindow.PARAM_ROOT)
        KodiWindow.TV_CHANNELS -> GUI.ActivateWindow(GUI.ActivateWindow.TVCHANNELS)
        KodiWindow.PICTURES -> GUI.ActivateWindow(GUI.ActivateWindow.PICTURES)
        KodiWindow.VIDEOS -> GUI.ActivateWindow(GUI.ActivateWindow.VIDEOS, GUI.ActivateWindow.PARAM_ROOT)
        KodiWindow.ADDONS -> GUI.ActivateWindow(GUI.ActivateWindow.ADDONBROWSER)
        KodiWindow.WEATHER -> GUI.ActivateWindow(GUI.ActivateWindow.WEATHER)
        KodiWindow.SETTINGS -> GUI.ActivateWindow(GUI.ActivateWindow.SETTINGS)
    })

    fun sendText(text: String, done: Boolean) = run(Input.SendText(text, done))

    /** Sends text, returning whether the media center took it */
    suspend fun sendTextConfirmed(text: String, done: Boolean): Boolean = try {
        Input.SendText(text, done).await(connection)
        true
    } catch (e: KodiException) {
        message(e.message ?: "")
        false
    }

    /**
     * Sends a command to the player, then reads what's playing: over HTTP nothing announces the change, and even
     * over TCP not every change is
     */
    private fun command(onError: () -> Unit = {}, settle: Long = 300, block: (Int) -> ApiMethod<*>) {
        val id = _state.value.playerId
        if (id < 0) return
        viewModelScope.launch {
            try {
                block(id).await(connection)
                delay(settle)
            } catch (e: KodiException) {
                onError()
                message(e.message ?: "Error ${e.code}")
            }
            observer?.refreshWhatsPlaying()
        }
    }

    /** Shows the change right away, Kodi's notification confirms it, and an error puts it back */
    private fun optimistic(change: (PlayerState) -> PlayerState, send: (Int) -> ApiMethod<*>) {
        val before = _state.value
        if (before.playerId < 0) return
        _state.update(change)
        command(onError = {
            _state.update { it.copy(playback = before.playback, shuffled = before.shuffled, repeat = before.repeat,
                                    tempo = before.tempo) }
            setRate()
        }, block = send)
    }

    fun playPause() {
        // What to do, not just to toggle: if the TV was paused meanwhile, pausing must not start it
        val play = _state.value.playback != PlaybackState.PLAYING
        optimistic({
            it.copy(playback = if (play) PlaybackState.PLAYING else PlaybackState.PAUSED, speed = if (play) 1 else 0)
        }) { Player.PlayPause(it, play) }
        setRate()
    }

    /** Plays faster or slower than normal, 1 being normal. The sound keeps its pitch */
    fun setTempo(tempo: Double) {
        optimistic({ it.copy(tempo = tempo) }) { Player.SetTempo(it, tempo) }
        setRate()
    }

    suspend fun tempoStatus(): TempoStatus = try {
        val available = XBMC.GetInfoBooleans(XBMC.PLAYER_TEMPO_ENABLED).await(connection)
        when {
            available[XBMC.PLAYER_TEMPO_ENABLED] == true -> TempoStatus.AVAILABLE
            KodiSettings.GetSettingValue(KodiSettings.VIDEOPLAYER_USEDISPLAYASCLOCK).await(connection)
                ?.asBoolean() == false -> TempoStatus.NEEDS_DISPLAY_SYNC
            else -> TempoStatus.UNAVAILABLE
        }
    } catch (e: KodiException) {
        TempoStatus.UNAVAILABLE
    }

    /** Turns on "Sync playback to display", returning whether speed can be changed now */
    suspend fun enableDisplaySync(): TempoStatus {
        try {
            KodiSettings.SetSettingValue(KodiSettings.VIDEOPLAYER_USEDISPLAYASCLOCK, true).await(connection)
            delay(500)
        } catch (e: KodiException) {
            message(e.message ?: "")
        }
        return tempoStatus()
    }

    fun stop() = command { Player.Stop(it) }
    fun next() = command(settle = 700) { Player.GoTo(it, Player.GoTo.NEXT) }
    fun previous() = command(settle = 700) { Player.GoTo(it, Player.GoTo.PREVIOUS) }
    fun fastForward() = command { Player.SetSpeed(it, GlobalType.IncrementDecrement.INCREMENT) }
    fun rewind() = command { Player.SetSpeed(it, GlobalType.IncrementDecrement.DECREMENT) }
    fun toggleShuffle() = optimistic({ it.copy(shuffled = !it.shuffled) }) { Player.SetShuffle(it) }
    fun cycleRepeat() = optimistic({
        it.copy(repeat = when (it.repeat) {
            PlayerType.Repeat.OFF -> PlayerType.Repeat.ALL
            PlayerType.Repeat.ALL -> PlayerType.Repeat.ONE
            else -> PlayerType.Repeat.OFF
        })
    }) { Player.SetRepeat(it, PlayerType.Repeat.CYCLE) }

    /** Seeks a small step, if what's playing can seek. Returns whether it did */
    fun seekStep(forward: Boolean): Boolean {
        val state = _state.value
        if (state.playerId < 0 || !state.canSeek) return false
        command { Player.Seek(it, if (forward) Player.Seek.FORWARD else Player.Seek.BACKWARD) }
        return true
    }

    fun seekTo(seconds: Int) {
        val now = SystemClock.elapsedRealtime()
        clock = Clock(seconds * 1000L, now, clock.rate)
        seekHeldUntil = now + SEEK_HOLD
        _state.update { it.copy(timeSeconds = seconds) }
        command(onError = { seekHeldUntil = 0 }, settle = SEEK_HOLD) {
            Player.Seek(it, PlayerType.PositionTime(seconds))
        }
    }

    fun setVolume(volume: Int) {
        run(KodiApplication.SetVolume(volume))
        _state.update { it.copy(volume = volume) }
    }

    fun toggleMute() {
        val before = _state.value.muted
        _state.update { it.copy(muted = !before) }
        run(KodiApplication.SetMute()) { _state.update { it.copy(muted = before) } }
    }

    private val _playStarted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when playback was started from the app, e.g. to switch to the remote */
    val playStarted: SharedFlow<Unit> = _playStarted

    private fun string(resId: Int, vararg args: Any) = getApplication<Application>().getString(resId, *args)
    private fun message(text: String, undo: (() -> Unit)? = null) {
        _messages.tryEmit(UiMessage(text, if (undo != null) string(R.string.undo) else null, undo))
    }
    private fun message(resId: Int, vararg args: Any) = message(string(resId, *args))

    /** Shows a message */
    fun say(resId: Int) = message(resId)

    /** Plays a library item on the media center, and says so */
    fun play(item: PlaylistType.Item, resume: Boolean = false) = viewModelScope.launch {
        if (open(item, resume)) announcePlayStarted()
    }

    /** Plays a library item, returning whether the media center started it. Errors are shown */
    suspend fun open(item: PlaylistType.Item, resume: Boolean = false): Boolean = try {
        (if (resume) Player.Open(item, true) else Player.Open(item)).await(connection)
        true
    } catch (e: KodiException) {
        message(R.string.error_play_media_file, e.message ?: "")
        false
    }

    /** Tells the app playback started, e.g. to switch to the remote */
    fun announcePlayStarted() {
        _playStarted.tryEmit(Unit)
    }

    /** Adds a library item to the end of the queue of its kind ([PlaylistType.GetPlaylistsReturnType.VIDEO] or AUDIO) */
    fun queue(item: PlaylistType.Item, type: String) = viewModelScope.launch {
        try {
            val playlistId = Playlist.GetPlaylists().await(connection).firstOrNull { it.type == type }?.playlistid
            if (playlistId == null) {
                message(R.string.no_suitable_playlist)
                return@launch
            }
            Playlist.Add(playlistId, item).await(connection)
            // It went to the end, so Undo removes the last item
            val position = Playlist.GetItems(playlistId).await(connection).size - 1
            message(string(R.string.item_added_to_playlist)) {
                if (position >= 0) run(Playlist.Remove(playlistId, position))
            }
        } catch (e: KodiException) {
            message(R.string.error_queue_media_file, e.message ?: "")
        }
    }

    fun setMovieWatched(movieId: Int, watched: Boolean) = setWatched(watched) { listOf(LibraryVideo(movieId)) }

    fun setEpisodeWatched(tvshowId: Int, episodeId: Int, watched: Boolean) =
        setWatched(watched) { listOf(LibraryVideo(episodeId, tvshowId)) }

    /** Marks a whole show, or one of its seasons */
    fun setShowWatched(tvshowId: Int, watched: Boolean, season: Int? = null) =
        setWatched(watched) { WatchedLibrary.episodes(getApplication(), tvshowId, season) }

    private fun setWatched(watched: Boolean, videos: suspend () -> List<LibraryVideo>) {
        viewModelScope.launch {
            try {
                val all = videos()
                if (all.isEmpty()) return@launch
                val before = WatchedLibrary.setWatched(getApplication(), all, watched)
                val text = if (all.size == 1) string(if (watched) R.string.marked_watched else R.string.marked_unwatched)
                    else getApplication<Application>().resources.getQuantityString(
                        if (watched) R.plurals.episodes_marked_watched else R.plurals.episodes_marked_unwatched,
                        before.size.takeIf { it > 0 } ?: all.size, before.size.takeIf { it > 0 } ?: all.size)
                message(text, undo = if (before.isEmpty()) null else ({ restoreWatched(before) }))
            } catch (e: KodiException) {
                message(R.string.marking_failed, e.message ?: "")
            }
        }
    }

    private fun restoreWatched(before: List<WatchedBefore>) {
        viewModelScope.launch {
            try {
                WatchedLibrary.restore(getApplication(), before)
            } catch (e: KodiException) {
                message(R.string.marking_failed, e.message ?: "")
            }
        }
    }

    /** Where a movie or episode was stopped, in seconds, or 0 */
    suspend fun resumePoint(movieId: Int = -1, episodeId: Int = -1): Int = try {
        val resume = when {
            movieId >= 0 -> VideoLibrary.GetMovieDetails(movieId, VideoType.FieldsMovie.RESUME).await(connection).resume
            episodeId >= 0 -> VideoLibrary.GetEpisodeDetails(episodeId, VideoType.FieldsEpisode.RESUME)
                .await(connection).resume
            else -> null
        }
        resume?.position?.toInt() ?: 0
    } catch (e: KodiException) {
        0
    }

    /** Everything started but not finished, most recently played first, or null if it couldn't be read */
    suspend fun inProgress(): List<InProgressItem>? = try {
        loadInProgress(hostManager)
    } catch (e: KodiException) {
        null
    }

    /** Wakes the media center with a Wake-on-LAN packet, if its MAC address is known */
    fun wakeUp() {
        val hostInfo = hostManager.hostInfo ?: return
        UIUtils.sendWolAsync(getApplication(), hostInfo)
        message(R.string.wol_sent)
    }

    val canWakeUp: Boolean get() = !hostManager.hostInfo?.macAddress.isNullOrBlank()

    /** Plays the item at [position] of the queue */
    fun playQueueItem(position: Int) = command(settle = 700) { Player.GoTo(it, position) }

    fun removeQueueItem(position: Int) {
        val playlistId = _state.value.playlistId
        if (playlistId < 0) return
        val removed = _queue.value.firstOrNull { it.position == position }
        changeQueue(Playlist.Remove(playlistId, position))
        // Show it gone right away, renumbered so a second removal names the right item
        _queue.update { items ->
            items.filter { it.position != position }.mapIndexed { index, item -> item.copy(position = index) }
        }
        val item = removed?.item ?: return
        message(string(R.string.removed_from_queue, removed.title)) {
            changeQueue(Playlist.Insert(playlistId, position, item))
        }
    }

    /**
     * Sends a queue change, then reads the queue back: Kodi announces queue changes over TCP only, so a media
     * center reached over HTTP would otherwise keep showing the old queue
     */
    private fun changeQueue(method: ApiMethod<String>) {
        viewModelScope.launch {
            try {
                method.await(connection)
            } catch (e: KodiException) {
                message(e.message ?: "")
            }
            observer?.refreshPlaylists()
        }
    }

    /** Moves a queue item from [from] to [to], by swapping it along its neighbours */
    fun moveQueueItem(from: Int, to: Int) {
        val playlistId = _state.value.playlistId
        if (playlistId < 0 || from == to) return
        // Show the new order right away
        _queue.update { items ->
            val list = items.toMutableList()
            val moved = list.removeAt(from)
            list.add(to, moved)
            list.mapIndexed { index, item -> item.copy(position = index) }
        }
        _state.update {
            it.copy(queuePosition = when (it.queuePosition) {
                from -> to
                in minOf(from, to)..maxOf(from, to) -> if (from < to) it.queuePosition - 1 else it.queuePosition + 1
                else -> it.queuePosition
            })
        }
        viewModelScope.launch {
            try {
                val step = if (to > from) 1 else -1
                var position = from
                while (position != to) {
                    Playlist.Swap(playlistId, position, position + step).await(connection)
                    position += step
                }
            } catch (e: KodiException) {
                message(e.message ?: "")
            }
            observer?.refreshPlaylists()
        }
    }

    // The sleep timer

    val sleepTimer: StateFlow<SleepTimer?> = SleepTimers.timer

    fun setSleepTimer(minutes: Int?) {
        when (minutes) {
            null -> SleepTimers.cancel()
            0 -> {
                SleepTimers.endOfItem(_state.value.title)
                message(R.string.sleep_timer_set_end)
            }
            else -> {
                SleepTimers.start(getApplication(), minutes)
                message(R.string.sleep_timer_set, minutes)
            }
        }
    }

    /** Albums played lately, newest first */
    suspend fun recentlyPlayedAlbums(): List<AlbumSummary> = try {
        val hostInfo = hostManager.hostInfo
        AudioLibrary.GetRecentlyPlayedAlbums(ListType.Limits(0, 15), AudioType.FieldsAlbum.TITLE,
                                             AudioType.FieldsAlbum.DISPLAYARTIST, AudioType.FieldsAlbum.THUMBNAIL)
            .await(connection).items
            .map { AlbumSummary(it.albumid, it.title ?: it.label ?: "", it.displayartist.orEmpty(),
                                hostInfo?.getImageUrl(it.thumbnail)) }
    } catch (e: KodiException) {
        emptyList()
    }

    /** Whether a media center answers, and what it's playing. Uses its own short-lived connection */
    suspend fun hostStatus(host: HostInfo): HostStatus {
        val hostConnection = HostConnection(host, 3000).apply { setProtocol(HostConnection.PROTOCOL_HTTP) }
        return try {
            withTimeoutOrNull(4000) {
                val player = Player.GetActivePlayers().await(hostConnection).firstOrNull()
                    ?: return@withTimeoutOrNull HostStatus(true)
                val item = Player.GetItem(player.playerid, ListType.FieldsAll.TITLE, ListType.FieldsAll.SHOWTITLE)
                    .await(hostConnection)
                HostStatus(true, listOfNotNull(item.showtitle?.takeIf { it.isNotBlank() },
                                               item.title?.takeIf { it.isNotBlank() } ?: item.label)
                    .joinToString(" · ").ifEmpty { null })
            } ?: HostStatus(false)
        } catch (e: KodiException) {
            HostStatus(false)
        } finally {
            hostConnection.disconnect()
        }
    }

    /** Switches to the next media center, returning its name, or null if there's only one */
    fun switchToNextHost(): String? {
        val hosts = hostManager.hosts
        if (hosts.size < 2) return null
        val index = hosts.indexOfFirst { it.id == hostManager.hostInfo?.id }
        val next = hosts[(index + 1) % hosts.size]
        hostManager.switchHost(next)
        startObserving()
        message(R.string.switched_to, next.name)
        return next.name
    }

    fun setAudioStream(index: Int) = command { Player.SetAudioStream(it, index) }

    fun setSubtitle(index: Int?) = command {
        if (index == null) Player.SetSubtitle(it, Player.SetSubtitle.OFF, true)
        else Player.SetSubtitle(it, index, true)
    }

    fun power(action: PowerAction) = run(when (action) {
        PowerAction.QUIT -> KodiApplication.Quit()
        PowerAction.SUSPEND -> KodiSystem.Suspend()
        PowerAction.REBOOT -> KodiSystem.Reboot()
        PowerAction.SHUTDOWN -> KodiSystem.Shutdown()
    })

    /**
     * What the machine Kodi runs on can do: a Raspberry Pi can't suspend, for one. Everything is offered if Kodi
     * doesn't say
     */
    suspend fun powerActions(): List<PowerAction> {
        val can: Map<String, Boolean> = try {
            XBMC.GetInfoBooleans(*PowerAction.entries.mapNotNull { it.condition }.toTypedArray()).await(connection)
        } catch (_: KodiException) {
            emptyMap()
        }
        return PowerAction.entries.filter { can[it.condition] != false }
    }

    /** [condition] is Kodi's own check for whether the action is possible */
    enum class PowerAction(val condition: String?) {
        QUIT(null),
        SUSPEND("System.CanSuspend"),
        REBOOT("System.CanReboot"),
        SHUTDOWN("System.CanPowerDown"),
    }

    // HostConnectionObserver callbacks

    override fun onConnectionStatusNoResultsYet() {}

    override fun onConnectionStatusSuccess() {
        _state.update { it.copy(connection = ConnectionState.CONNECTED) }
        if (refreshOnConnect) {
            refreshOnConnect = false
            WatchedLibrary.requestRefresh(getApplication(), delayMillis = 500, newConnection = true)
        }
    }

    override fun onConnectionStatusError(errorCode: Int, description: String?) {
        refreshOnConnect = true
        _state.update { it.copy(connection = ConnectionState.ERROR, playback = PlaybackState.STOPPED) }
    }

    override fun onVideoLibraryChanged() = WatchedLibrary.requestRefresh(getApplication())

    override fun onApplicationVolumeChanged(volume: Int, muted: Boolean) =
        _state.update { it.copy(volume = volume, muted = muted) }

    override fun onPlayerPropertyChanged(data: NotificationsData) {
        val property = data.property ?: return
        _state.update {
            it.copy(
                repeat = property.repeatMode ?: it.repeat,
                shuffled = property.shuffled ?: it.shuffled,
            )
        }
    }

    override fun onPlayerPlay(player: PlayerType.GetActivePlayersReturnType,
                              properties: PlayerType.PropertyValue, item: ListType.ItemsAll) {
        setNowPlaying(player, properties, item, PlaybackState.PLAYING)
        // The playback notification and lock screen controls, which also keep the widget up to date in the
        // background. Android refuses to start it while the app is in the background, which is fine: it starts
        // the next time the app is open.
        try {
            MediaSessionService.startIfNotRunning(getApplication())
        } catch (e: IllegalStateException) {
        }
    }

    override fun onPlayerPause(player: PlayerType.GetActivePlayersReturnType,
                               properties: PlayerType.PropertyValue, item: ListType.ItemsAll) =
        setNowPlaying(player, properties, item, PlaybackState.PAUSED)

    override fun onPlayerStop() = setStopped()
    override fun onPlayerConnectionError(errorCode: Int, description: String?) = setStopped()
    override fun onPlayerNoResultsYet() {}
    override fun onSystemQuit() = setStopped()
    override fun onObserverStopObserving() {}

    override fun onPlaylistsAvailable(playlists: ArrayList<GetPlaylist.GetPlaylistResult>) {
        this.playlists = playlists
        updateQueue()
    }

    override fun onPlaylistClear(playlistId: Int) {
        playlists = playlists.filter { it.id != playlistId }
        updateQueue()
    }

    override fun onPlaylistError(errorCode: Int, description: String?) {}

    private fun updateQueue() {
        val hostInfo = hostManager.hostInfo
        val items = playlists.firstOrNull { it.id == _state.value.playlistId }?.items.orEmpty()
        _queue.value = items.mapIndexed { position, item ->
            val (title, subtitle, art) = describe(item)
            QueueItem(position, title, subtitle, hostInfo?.getImageUrl(art),
                      if (item.duration > 0) item.duration else item.runtime, playlistItem(item))
        }
    }

    override fun onInputRequested(title: String?, type: String?, value: String?) {
        _inputRequests.tryEmit(InputRequest(title ?: "", value ?: ""))
    }

    private fun setStopped() {
        ticker?.cancel()
        clock = Clock(0, 0, 0.0)
        // Kodi notes what was watched, and where it stopped, as playback ends
        if (_state.value.isActive && _state.value.isVideo) WatchedLibrary.requestRefresh(getApplication(), delayMillis = 2000)
        if (SleepTimers.timer.value?.endOfItem == true) SleepTimers.cancel()
        _state.update {
            it.copy(playback = PlaybackState.STOPPED, playerId = -1, playlistId = -1, queuePosition = -1, title = "", subtitle = "", artUrl = null,
                    fanartUrl = null, timeSeconds = 0, totalSeconds = 0, speed = 0, tempo = 1.0)
        }
        updateQueue()
    }

    private fun setNowPlaying(player: PlayerType.GetActivePlayersReturnType, properties: PlayerType.PropertyValue,
                              item: ListType.ItemsAll, playback: PlaybackState) {
        val hostInfo = hostManager.hostInfo
        val (title, subtitle, art) = describe(item)
        val sleepAfter = SleepTimers.itemTitle
        if (SleepTimers.timer.value?.endOfItem == true && sleepAfter != null && title != sleepAfter) {
            SleepTimers.stopPlayback(getApplication())
        }
        val before = _state.value
        val sameItem = before.isActive && before.title == title && before.subtitle == subtitle
        if (before.isActive && !sameItem && before.isVideo) {
            WatchedLibrary.requestRefresh(getApplication(), delayMillis = 2000)
        }
        val now = SystemClock.elapsedRealtime()
        val position = properties.positionMillis(now)
        val shown = clock.millisAt(now)
        clock = Clock(if (sameItem && now < seekHeldUntil && abs(position - shown) > 2000) shown else position, now,
                      properties.rate())
        _state.update {
            it.copy(
                connection = ConnectionState.CONNECTED,
                playback = playback,
                playerId = player.playerid,
                playerType = player.type ?: "",
                playlistId = properties.playlistid,
                queuePosition = properties.position,
                title = title,
                subtitle = subtitle,
                artUrl = hostInfo?.getImageUrl(art),
                fanartUrl = hostInfo?.getImageUrl(item.fanart),
                timeSeconds = (clock.millis / 1000).toInt(),
                totalSeconds = properties.totaltime?.toSeconds() ?: 0,
                speed = properties.speed,
                tempo = properties.tempo,
                canSeek = properties.canseek,
                repeat = properties.repeat ?: PlayerType.Repeat.OFF,
                shuffled = properties.shuffled,
                audioStreams = properties.audiostreams.orEmpty().map { s -> MediaStream(s.index, streamName(s.name, s.language, s.index)) },
                currentAudioStream = properties.currentaudiostream?.index ?: -1,
                subtitles = properties.subtitles.orEmpty().map { s -> MediaStream(s.index, streamName(s.name, s.language, s.index)) },
                currentSubtitle = properties.currentsubtitle?.index ?: -1,
                subtitlesEnabled = properties.subtitleenabled,
            )
        }
        startTicker()
        updateQueue()
    }

    /** Runs the clock at the speed the state says, from where it is */
    private fun setRate() {
        val now = SystemClock.elapsedRealtime()
        val s = _state.value
        val rate = when {
            s.playback != PlaybackState.PLAYING -> 0.0
            s.speed == 1 -> s.tempo
            else -> s.speed.toDouble()
        }
        clock = Clock(clock.millisAt(now), now, rate)
        startTicker()
    }

    /** Advances the playback time between Kodi's reports, from the real time passed, so it can't drift */
    private fun startTicker() {
        ticker?.cancel()
        if (_state.value.playback != PlaybackState.PLAYING) return
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(200)
                val seconds = (clock.millisAt(SystemClock.elapsedRealtime()) / 1000).toInt()
                _state.update {
                    val shown = seconds.coerceIn(0, if (it.totalSeconds > 0) it.totalSeconds else Int.MAX_VALUE)
                    if (it.timeSeconds == shown) it else it.copy(timeSeconds = shown)
                }
            }
        }
    }

    private fun streamName(name: String?, language: String?, index: Int): String =
        listOfNotNull(name?.takeIf { it.isNotBlank() }, language?.takeIf { it.isNotBlank() })
            .joinToString(" · ").ifEmpty { "#${index + 1}" }

    /** What to add back to the queue to undo removing [item] */
    private fun playlistItem(item: ListType.ItemsAll): PlaylistType.Item? = PlaylistType.Item().apply {
        when {
            item.type == ListType.ItemsAll.TYPE_MOVIE && item.id > 0 -> movieid = item.id
            item.type == ListType.ItemsAll.TYPE_EPISODE && item.id > 0 -> episodeid = item.id
            item.type == ListType.ItemsAll.TYPE_SONG && item.id > 0 -> songid = item.id
            item.type == ListType.ItemsAll.TYPE_MUSIC_VIDEO && item.id > 0 -> musicvideoid = item.id
            !item.file.isNullOrBlank() -> file = item.file
            else -> return null
        }
    }
}

/** How the app names a playing item: its title, a subtitle, and the artwork to show */
internal data class Description(val title: String, val subtitle: String, val art: String?)

internal fun describe(item: ListType.ItemsAll): Description = when {
    // Episodes played from the file browser aren't typed as episodes, but still have the show's name
    item.type == ListType.ItemsAll.TYPE_EPISODE || !item.showtitle.isNullOrBlank() -> Description(
        item.title ?: item.label ?: "",
        listOfNotNull(item.showtitle?.takeIf { it.isNotBlank() },
                      if (item.season > 0) "S%02d E%02d".format(item.season, item.episode) else null)
            .joinToString(" · "),
        item.thumbnail ?: item.fanart)
    item.type == ListType.ItemsAll.TYPE_SONG -> Description(
        item.title ?: item.label ?: "",
        listOfNotNull(item.displayartist?.takeIf { it.isNotBlank() } ?: item.artist?.joinToString(", "), item.album)
            .filter { it.isNotBlank() }.joinToString(" · "),
        item.thumbnail ?: item.fanart)
    item.type == ListType.ItemsAll.TYPE_MOVIE -> Description(
        item.title ?: item.label ?: "",
        listOfNotNull(if (item.year > 0) item.year.toString() else null, item.tagline)
            .filter { it.isNotBlank() }.joinToString(" · "),
        item.thumbnail ?: item.fanart)
    item.type == ListType.ItemsAll.TYPE_CHANNEL -> Description(
        item.label ?: item.title ?: "", item.channel ?: "", item.thumbnail ?: item.fanart)
    else -> Description(
        item.title?.takeIf { it.isNotBlank() } ?: item.label ?: "",
        item.displayartist ?: "",
        item.thumbnail ?: item.fanart)
}
