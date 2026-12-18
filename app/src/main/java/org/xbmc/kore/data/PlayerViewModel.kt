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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.xbmc.kore.eventclient.ButtonCodes
import org.xbmc.kore.eventclient.EventServerConnection
import org.xbmc.kore.eventclient.PacketBUTTON
import org.xbmc.kore.host.HostConnectionObserver
import org.xbmc.kore.host.HostInfo
import org.xbmc.kore.host.actions.GetPlaylist
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.ApiMethod
import org.xbmc.kore.jsonrpc.method.Application as KodiApplication
import org.xbmc.kore.jsonrpc.method.GUI
import org.xbmc.kore.jsonrpc.method.Input
import org.xbmc.kore.jsonrpc.method.Player
import org.xbmc.kore.jsonrpc.method.Playlist
import org.xbmc.kore.jsonrpc.method.System as KodiSystem
import org.xbmc.kore.jsonrpc.notification.Player.NotificationsData
import org.xbmc.kore.jsonrpc.type.GlobalType
import org.xbmc.kore.jsonrpc.type.ListType
import org.xbmc.kore.jsonrpc.type.PlayerType

enum class ConnectionState { CONNECTING, CONNECTED, ERROR }
enum class PlaybackState { STOPPED, PLAYING, PAUSED }

data class MediaStream(val index: Int, val name: String)

/** An item of the queue (Kodi's current playlist), [position] being its index in it */
data class QueueItem(val position: Int, val title: String, val subtitle: String, val artUrl: String?,
                     val durationSeconds: Int)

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
}

/** Kodi asked for text input (e.g. a search field is focused on the TV) */
data class InputRequest(val title: String, val value: String)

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
    HostConnectionObserver.ConnectionStatusObserver {

    private val hostManager = HostManager.getInstance(application)
    private var observer: HostConnectionObserver? = null
    private var eventServer: EventServerConnection? = null
    private var ticker: Job? = null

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

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Errors from commands sent to Kodi, to show to the user */
    val errors: SharedFlow<String> = _errors

    private val connection get() = hostManager.connection

    /** (Re)starts observing the current host. Call when the screen starts, or after switching hosts */
    fun startObserving() {
        stopObserving()
        val hostInfo: HostInfo? = hostManager.hostInfo
        _state.value = PlayerState(hostName = hostInfo?.name ?: "", hasHost = hostInfo != null)
        playlists = emptyList()
        _queue.value = emptyList()
        if (hostInfo == null) return
        observer = hostManager.hostConnectionObserver?.also {
            it.registerConnectionStatusObserver(this)
            it.registerPlayerObserver(this)
            it.registerApplicationObserver(this)
            it.registerPlaylistObserver(this)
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
            it.unregisterConnectionStatusObserver(this)
        }
        observer = null
        eventServer?.quit()
        eventServer = null
        ticker?.cancel()
    }

    override fun onCleared() = stopObserving()

    // Commands

    private fun <T> run(method: ApiMethod<T>) =
        method.send(connection) { e -> _errors.tryEmit(e.message ?: "Error ${e.code}") }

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

    private inline fun withPlayer(block: (Int) -> ApiMethod<*>) {
        val id = _state.value.playerId
        if (id >= 0) run(block(id))
    }

    fun playPause() {
        withPlayer { Player.PlayPause(it) }
        // Answer immediately; Kodi's notification confirms it
        _state.update {
            it.copy(playback = if (it.playback == PlaybackState.PLAYING) PlaybackState.PAUSED else PlaybackState.PLAYING)
        }
    }

    fun stop() = withPlayer { Player.Stop(it) }
    fun next() = withPlayer { Player.GoTo(it, Player.GoTo.NEXT) }
    fun previous() = withPlayer { Player.GoTo(it, Player.GoTo.PREVIOUS) }
    fun fastForward() = withPlayer { Player.SetSpeed(it, GlobalType.IncrementDecrement.INCREMENT) }
    fun rewind() = withPlayer { Player.SetSpeed(it, GlobalType.IncrementDecrement.DECREMENT) }
    fun toggleShuffle() = withPlayer { Player.SetShuffle(it) }
    fun cycleRepeat() = withPlayer { Player.SetRepeat(it, PlayerType.Repeat.CYCLE) }

    /** Seeks a small step, if what's playing can seek. Returns whether it did */
    fun seekStep(forward: Boolean): Boolean {
        val state = _state.value
        if (state.playerId < 0 || !state.canSeek) return false
        run(Player.Seek(state.playerId, if (forward) Player.Seek.FORWARD else Player.Seek.BACKWARD))
        return true
    }

    fun seekTo(seconds: Int) {
        withPlayer { Player.Seek(it, PlayerType.PositionTime(seconds)) }
        _state.update { it.copy(timeSeconds = seconds) }
    }

    fun setVolume(volume: Int) {
        run(KodiApplication.SetVolume(volume))
        _state.update { it.copy(volume = volume) }
    }

    fun toggleMute() = run(KodiApplication.SetMute())

    /** Plays the item at [position] of the queue */
    fun playQueueItem(position: Int) = withPlayer { Player.GoTo(it, position) }

    fun removeQueueItem(position: Int) {
        val playlistId = _state.value.playlistId
        if (playlistId < 0) return
        run(Playlist.Remove(playlistId, position))
        // Show it gone right away; Kodi's notification refreshes the queue
        _queue.update { items -> items.filter { it.position != position } }
    }

    fun setAudioStream(index: Int) = withPlayer { Player.SetAudioStream(it, index) }

    fun setSubtitle(index: Int?) = withPlayer {
        if (index == null) Player.SetSubtitle(it, Player.SetSubtitle.OFF, true)
        else Player.SetSubtitle(it, index, true)
    }

    fun power(action: PowerAction) = run(when (action) {
        PowerAction.QUIT -> KodiApplication.Quit()
        PowerAction.SUSPEND -> KodiSystem.Suspend()
        PowerAction.REBOOT -> KodiSystem.Reboot()
        PowerAction.SHUTDOWN -> KodiSystem.Shutdown()
    })

    enum class PowerAction { QUIT, SUSPEND, REBOOT, SHUTDOWN }

    // HostConnectionObserver callbacks

    override fun onConnectionStatusNoResultsYet() = _state.update { it.copy(connection = ConnectionState.CONNECTING) }
    override fun onConnectionStatusSuccess() = _state.update { it.copy(connection = ConnectionState.CONNECTED) }
    override fun onConnectionStatusError(errorCode: Int, description: String?) =
        _state.update { it.copy(connection = ConnectionState.ERROR, playback = PlaybackState.STOPPED) }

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
                              properties: PlayerType.PropertyValue, item: ListType.ItemsAll) =
        setNowPlaying(player, properties, item, PlaybackState.PLAYING)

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
                      if (item.duration > 0) item.duration else item.runtime)
        }
    }

    override fun onInputRequested(title: String?, type: String?, value: String?) {
        _inputRequests.tryEmit(InputRequest(title ?: "", value ?: ""))
    }

    private fun setStopped() {
        ticker?.cancel()
        _state.update {
            it.copy(playback = PlaybackState.STOPPED, playerId = -1, playlistId = -1, queuePosition = -1, title = "", subtitle = "", artUrl = null,
                    fanartUrl = null, timeSeconds = 0, totalSeconds = 0, speed = 0)
        }
        updateQueue()
    }

    private fun setNowPlaying(player: PlayerType.GetActivePlayersReturnType, properties: PlayerType.PropertyValue,
                              item: ListType.ItemsAll, playback: PlaybackState) {
        val hostInfo = hostManager.hostInfo
        val (title, subtitle, art) = describe(item)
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
                timeSeconds = properties.time?.toSeconds() ?: 0,
                totalSeconds = properties.totaltime?.toSeconds() ?: 0,
                speed = properties.speed,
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

    /** Advances the playback time locally between Kodi's notifications */
    private fun startTicker() {
        ticker?.cancel()
        if (_state.value.playback != PlaybackState.PLAYING) return
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _state.update {
                    if (it.playback != PlaybackState.PLAYING || it.speed == 0) it
                    else it.copy(timeSeconds = (it.timeSeconds + it.speed).coerceIn(0, maxOf(it.totalSeconds, 0)))
                }
            }
        }
    }

    private fun streamName(name: String?, language: String?, index: Int): String =
        listOfNotNull(name?.takeIf { it.isNotBlank() }, language?.takeIf { it.isNotBlank() })
            .joinToString(" · ").ifEmpty { "#${index + 1}" }

    private data class Description(val title: String, val subtitle: String, val art: String?)

    private fun describe(item: ListType.ItemsAll): Description = when {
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
            listOfNotNull(if (item.year > 0) item.year.toString() else null, item.tagline).joinToString(" · "),
            item.thumbnail ?: item.fanart)
        item.type == ListType.ItemsAll.TYPE_CHANNEL -> Description(
            item.label ?: item.title ?: "", item.channel ?: "", item.thumbnail ?: item.fanart)
        else -> Description(
            item.title?.takeIf { it.isNotBlank() } ?: item.label ?: "",
            item.displayartist ?: "",
            item.thumbnail ?: item.fanart)
    }
}
