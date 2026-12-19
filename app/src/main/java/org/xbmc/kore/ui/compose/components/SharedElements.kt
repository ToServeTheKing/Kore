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

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xbmc.kore.R

/** The shared transition around the app's navigation, for posters that fly into details screens */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The navigation animation of the screen being composed */
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Key of a poster shared between a library list and the item's details screen */
fun posterKey(kind: String, id: Int) = "poster-$kind-$id"

/** Makes this a shared element, if there's a shared transition around it */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPoster(key: String?): Modifier {
    val shared = LocalSharedTransitionScope.current
    val animated = LocalNavAnimatedScope.current
    if (key == null || shared == null || animated == null) return this
    return with(shared) {
        this@sharedPoster.sharedElement(rememberSharedContentState(key), animated)
    }
}

/** A vivid color picked from the image at [url], once loaded, to tint the player with */
@Composable
fun rememberArtColor(url: String?): Color? {
    val context = LocalContext.current
    val color by produceState<Color?>(null, url) {
        value = null
        if (url == null) return@produceState
        val request = ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@produceState
        value = withContext(Dispatchers.Default) { vividColor(result.image.toBitmap()) }
    }
    return color
}

/** The most common saturated hue of a small bitmap, as a mid-tone color */
private fun vividColor(bitmap: Bitmap): Color? {
    val buckets = FloatArray(24)
    val hsv = FloatArray(3)
    for (x in 0 until bitmap.width) for (y in 0 until bitmap.height) {
        android.graphics.Color.colorToHSV(bitmap.getPixel(x, y), hsv)
        // Gray, very dark and very bright pixels don't say much about the image's color
        if (hsv[1] < 0.25f || hsv[2] < 0.2f || hsv[2] > 0.95f) continue
        buckets[(hsv[0] / 15f).toInt().coerceIn(0, 23)] += hsv[1] * hsv[2]
    }
    val best = buckets.indices.maxBy { buckets[it] }
    if (buckets[best] < bitmap.width * bitmap.height * 0.02f) return null
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(best * 15f + 7.5f, 0.6f, 0.75f)))
}

/** Shown when the media center can't be reached, with ways to fix it */
@Composable
fun OfflineBanner(hostName: String, canWakeUp: Boolean, onReconnect: () -> Unit, onWakeUp: () -> Unit,
                  onSwitch: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(stringResource(R.string.offline_title, hostName), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.offline_description), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onReconnect) { Text(stringResource(R.string.reconnect)) }
                if (canWakeUp) OutlinedButton(onClick = onWakeUp) { Text(stringResource(R.string.wake_up)) }
                OutlinedButton(onClick = onSwitch) { Text(stringResource(R.string.switch_media_center_short)) }
            }
        }
    }
}
