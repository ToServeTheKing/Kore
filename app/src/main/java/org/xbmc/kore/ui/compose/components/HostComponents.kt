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

import androidx.compose.animation.core.Animatable
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.xbmc.kore.data.HostStatus
import org.xbmc.kore.host.HostInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import org.xbmc.kore.R
import org.xbmc.kore.data.ConnectionState
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.ui.compose.openLegacy
import org.xbmc.kore.ui.sections.hosts.HostManagerActivity

/**
 * The current media center, with a dot showing whether it's reachable. Tap opens the host switcher; a long press
 * switches straight to the next media center, if there's more than one
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HostChip(name: String, connection: ConnectionState, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val view = LocalView.current
    val statusColor by animateColorAsState(when (connection) {
        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
        ConnectionState.CONNECTING -> MaterialTheme.colorScheme.tertiary
        ConnectionState.ERROR -> MaterialTheme.colorScheme.error
    }, label = "status")
    // The dot pulses while connecting
    val pulseAlpha = remember { Animatable(1f) }
    LaunchedEffect(connection) {
        if (connection == ConnectionState.CONNECTING) {
            pulseAlpha.animateTo(0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
        } else pulseAlpha.snapTo(1f)
    }
    val status = stringResource(when (connection) {
        ConnectionState.CONNECTED -> R.string.connected_to
        ConnectionState.CONNECTING -> R.string.connecting
        ConnectionState.ERROR -> R.string.not_connected
    }, name)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick?.let { {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                it()
            } },
            onLongClickLabel = if (onLongClick != null) stringResource(R.string.switch_media_center) else null,
        ),
    ) {
        Row(Modifier.height(32.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).graphicsLayer {
                alpha = pulseAlpha.value
            }.background(statusColor, CircleShape))
            Spacer(Modifier.width(8.dp))
            AnimatedContent(name, label = "host name") {
                Text(it.ifEmpty { stringResource(R.string.xbmc_media_center) }, maxLines = 1,
                     style = MaterialTheme.typography.labelLarge)
            }
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = status)
        }
    }
}

/** Lists the media centers to switch between, with whether each answers and what it's playing */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostSwitcherSheet(onDismiss: () -> Unit, onSwitched: () -> Unit, status: suspend (HostInfo) -> HostStatus) {
    val context = LocalContext.current
    val hostManager = remember { HostManager.getInstance(context) }
    val hosts = remember { hostManager.hosts }
    val currentId = hostManager.hostInfo?.id

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.switch_media_center), style = MaterialTheme.typography.titleLarge,
             modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Column {
            hosts.forEach { host ->
                val hostStatus by produceState<HostStatus?>(null, host.id) { value = status(host) }
                val dot by animateColorAsState(when (hostStatus?.reachable) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.outline
                }, label = "host status")
                ListItem(
                    headlineContent = { Text(host.name) },
                    supportingContent = {
                        AnimatedContent(hostStatus, label = "host status text") { shown ->
                            Text(when {
                                shown == null -> stringResource(R.string.host_checking)
                                !shown.reachable -> stringResource(R.string.host_unreachable)
                                shown.playing != null -> shown.playing
                                else -> stringResource(R.string.host_idle)
                            }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    leadingContent = {
                        Box {
                            Icon(Icons.Rounded.Dns, contentDescription = null)
                            Box(Modifier.align(Alignment.BottomEnd).size(10.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                    .padding(2.dp).background(dot, CircleShape))
                        }
                    },
                    trailingContent = {
                        if (host.id == currentId) Icon(Icons.Rounded.Check, contentDescription = null,
                                                       tint = MaterialTheme.colorScheme.primary)
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clickableRow {
                        if (host.id != currentId) {
                            hostManager.switchHost(host)
                            onSwitched()
                        }
                        onDismiss()
                    },
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.manage_media_centers)) },
                leadingContent = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickableRow {
                    onDismiss()
                    context.openLegacy(HostManagerActivity::class.java)
                },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

fun Modifier.clickableRow(onClick: () -> Unit) = this.clickable(onClick = onClick)

private enum class SendStatus { IDLE, SENDING, SENT }

/**
 * Text to type into the media center, e.g. into a search field it's showing. What's typed goes to the TV as you
 * type, with a line saying it's being sent and when the TV has it
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SendTextDialog(title: String, initialValue: String, send: suspend (String, Boolean) -> Boolean,
                   onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialValue) }
    var status by remember { mutableStateOf(SendStatus.IDLE) }
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // Send while typing, after a short pause
    LaunchedEffect(text) {
        if (text == initialValue) return@LaunchedEffect
        delay(400)
        status = SendStatus.SENDING
        status = if (send(text, false)) SendStatus.SENT else SendStatus.IDLE
    }
    fun finish() {
        scope.launch {
            status = SendStatus.SENDING
            if (send(text, true)) {
                status = SendStatus.SENT
                delay(500)
                onDismiss()
            } else status = SendStatus.IDLE
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { finish() }),
                    modifier = Modifier.focusRequester(focusRequester),
                )
                AnimatedContent(status, label = "send status", modifier = Modifier.padding(top = 8.dp).height(24.dp)) { shown ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (shown) {
                            SendStatus.SENDING -> {
                                LoadingIndicator(Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.sending_to_tv), style = MaterialTheme.typography.bodySmall,
                                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SendStatus.SENT -> {
                                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.sent_to_tv), style = MaterialTheme.typography.bodySmall,
                                     color = MaterialTheme.colorScheme.primary)
                            }
                            SendStatus.IDLE -> {}
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { finish() }) { Text(stringResource(R.string.remote_send_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}
