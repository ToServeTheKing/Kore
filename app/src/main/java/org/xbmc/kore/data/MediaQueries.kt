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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.transformLatest
import org.xbmc.kore.provider.MediaContract
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.onEach
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.service.library.LibrarySyncService

/** A row of a query on the synced library, read by column name */
class Row(private val values: Map<String, String?>) {
    fun string(column: String): String = values[column].orEmpty()
    fun stringOrNull(column: String): String? = values[column]?.takeIf { it.isNotBlank() }
    fun int(column: String): Int = values[column]?.toIntOrNull() ?: values[column]?.toDoubleOrNull()?.toInt() ?: 0
    fun double(column: String): Double = values[column]?.toDoubleOrNull() ?: 0.0
}

internal fun Cursor.toRows(): List<Row> = buildList {
    while (moveToNext()) {
        add(Row(columnNames.indices.associate { i ->
            columnNames[i] to (if (getType(i) == Cursor.FIELD_TYPE_NULL || getType(i) == Cursor.FIELD_TYPE_BLOB) null
                               else getString(i))
        }))
    }
}

/** Queries the synced library, again whenever it changes. Emits null until the first result */
@OptIn(FlowPreview::class)
fun Context.queryFlow(uri: Uri, selection: String? = null, args: Array<String>? = null,
                      sortOrder: String? = null, projection: Array<String>? = null): Flow<List<Row>?> =
    callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        // The whole library, not just [uri]: a sync inserts through other addresses than the ones it reads
        // from (it deletes hosts/1/tvshows/5/episodes, then inserts into /episodes), so watching [uri] alone
        // would only see the delete
        contentResolver.registerContentObserver(MediaContract.BASE_CONTENT_URI, true, observer)
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }
        .debounce(300)
        .onStart { emit(Unit) }
        .map<Unit, List<Row>?> {
            contentResolver.query(uri, projection, selection, args, sortOrder)?.use { it.toRows() } ?: emptyList()
        }
        .flowOn(Dispatchers.IO)

/** The result of [queryFlow], as Compose state */
/**
 * The last results of queries and loads, so a screen shown again starts with what it showed before, rather than
 * empty and then filling in, which pushes everything below around
 */
private val lastResults = object : LinkedHashMap<String, Any?>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any?>?) = size > 96
}

@Suppress("UNCHECKED_CAST")
private fun <T> lastResult(key: String): T? = synchronized(lastResults) { lastResults[key] as T? }

private fun keepResult(key: String, value: Any?) = synchronized(lastResults) { lastResults[key] = value }

/**
 * Rows that turn empty right after having some are held a moment: syncing an item deletes then re-inserts it,
 * and showing the gap would empty the screen and lose its scroll position. Empty for real shows after the wait
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun Flow<List<Row>?>.holdThroughResync(): Flow<List<Row>?> {
    var last: List<Row>? = null
    return transformLatest { rows ->
        if (rows.isNullOrEmpty() && !last.isNullOrEmpty()) delay(2500)
        last = rows
        emit(rows)
    }
}

@Composable
fun rememberQuery(uri: Uri, selection: String? = null, args: Array<String>? = null,
                  sortOrder: String? = null, projection: Array<String>? = null): State<List<Row>?> {
    val context = LocalContext.current.applicationContext
    val key = remember(uri, selection, args?.toList(), sortOrder, projection?.toList()) {
        listOf(uri, selection, args?.toList(), sortOrder, projection?.toList()).toString()
    }
    val flow = remember(key) {
        context.queryFlow(uri, selection, args, sortOrder, projection).holdThroughResync().onEach { keepResult(key, it) }
    }
    return flow.collectAsStateWithLifecycle(initialValue = remember(key) { lastResult<List<Row>>(key) })
}

/** Counts changes to the synced library, to recompute what's derived from several tables of it */
@OptIn(FlowPreview::class)
@Composable
fun rememberLibraryChanges(): Int {
    val context = LocalContext.current.applicationContext
    val changes = remember {
        callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { trySend(Unit) }
            }
            context.contentResolver.registerContentObserver(MediaContract.BASE_CONTENT_URI, true, observer)
            awaitClose { context.contentResolver.unregisterContentObserver(observer) }
        }.debounce(800).runningFold(0) { count, _ -> count + 1 }
    }
    return changes.collectAsStateWithLifecycle(0).value
}

/**
 * The result of [load], rerun whenever [keys] change, starting from its last result under [cacheKey]. A load
 * returning null keeps what's shown
 */
@Composable
fun <T> rememberLoad(cacheKey: String, initial: T, vararg keys: Any?, load: suspend () -> T?): State<T> {
    val state = remember(cacheKey) { mutableStateOf(lastResult<T>(cacheKey) ?: initial) }
    LaunchedEffect(cacheKey, *keys) {
        load()?.let {
            state.value = it
            keepResult(cacheKey, it)
        }
    }
    return state
}

/** The current host's id, as the library URIs want it */
fun Context.currentHostId(): Long = (HostManager.getInstance(this).hostInfo?.id ?: -1).toLong()

/** Kodi image URL of a library image, for Coil */
fun Context.imageUrl(kodiUrl: String?): String? =
    kodiUrl?.takeIf { it.isNotBlank() }?.let { HostManager.getInstance(this).hostInfo?.getImageUrl(it) }

/** Re-syncs one movie or TV show quietly, e.g. after changing its watched state */
fun Context.syncSingle(movieId: Int? = null, tvshowId: Int? = null) {
    val intent = Intent(this, LibrarySyncService::class.java)
        .putExtra(LibrarySyncService.SYNC_ITEM_PARAMS, Bundle().apply { putBoolean(LibrarySyncService.SILENT_SYNC, true) })
    when {
        movieId != null -> intent.putExtra(LibrarySyncService.SYNC_SINGLE_MOVIE, true)
            .putExtra(LibrarySyncService.SYNC_MOVIEID, movieId)
        tvshowId != null -> intent.putExtra(LibrarySyncService.SYNC_SINGLE_TVSHOW, true)
            .putExtra(LibrarySyncService.SYNC_TVSHOWID, tvshowId)
        else -> return
    }
    startSync(intent)
}

/** Starts the sync service, unless the app went to the background meanwhile, when Android refuses to */
internal fun Context.startSync(intent: Intent) {
    try {
        startService(intent)
    } catch (e: IllegalStateException) {
    }
}
