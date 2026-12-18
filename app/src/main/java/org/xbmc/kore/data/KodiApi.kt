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

import android.content.Context
import android.os.Handler
import android.os.Looper
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.xbmc.kore.host.HostConnection
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.jsonrpc.ApiCallback
import org.xbmc.kore.jsonrpc.ApiMethod
import org.xbmc.kore.utils.NetUtils
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A Kodi JSON-RPC error */
class KodiException(val code: Int, message: String?) : Exception(message)

private val mainHandler = Handler(Looper.getMainLooper())

/** Runs the method on the host and suspends until Kodi answers */
suspend fun <T> ApiMethod<T>.await(connection: HostConnection?): T =
    suspendCancellableCoroutine { cont ->
        execute(connection, object : ApiCallback<T> {
            override fun onSuccess(result: T) {
                if (cont.isActive) cont.resume(result)
            }

            override fun onError(errorCode: Int, description: String?) {
                if (cont.isActive) cont.resumeWithException(KodiException(errorCode, description))
            }
        }, mainHandler)
    }

/** Sends the method to the host without waiting for the answer, reporting errors to [onError] */
fun <T> ApiMethod<T>.send(connection: HostConnection?, onError: (KodiException) -> Unit = {}) {
    execute(connection, object : ApiCallback<T> {
        override fun onSuccess(result: T) {}
        override fun onError(errorCode: Int, description: String?) = onError(KodiException(errorCode, description))
    }, mainHandler)
}

/**
 * Coil image loader for Kodi artwork. It authenticates with whichever host is current, the same way as the
 * Picasso instance in [HostManager.getPicasso], and caches on disk like it.
 */
fun koreImageLoader(context: PlatformContext): ImageLoader {
    val appContext = (context as Context).applicationContext
    val cacheDir = NetUtils.createDefaultCacheDir(appContext)
    val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val connection = HostManager.getInstance(appContext).connection
            if (connection != null) connection.okHttpAuthInterceptor.intercept(chain)
            else chain.proceed(chain.request())
        }
        .cache(Cache(cacheDir, NetUtils.calculateDiskCacheSize(cacheDir)))
        .build()
    return ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
        .crossfade(true)
        .build()
}
