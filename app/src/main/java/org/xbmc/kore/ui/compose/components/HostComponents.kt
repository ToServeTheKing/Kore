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
import androidx.compose.material3.FilterChip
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

/** The current media center, with a dot showing whether it's reachable. Opens the host switcher */
@Composable
fun HostChip(name: String, connection: ConnectionState, onClick: () -> Unit) {
    val statusColor = when (connection) {
        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
        ConnectionState.CONNECTING -> MaterialTheme.colorScheme.tertiary
        ConnectionState.ERROR -> MaterialTheme.colorScheme.error
    }
    val status = stringResource(when (connection) {
        ConnectionState.CONNECTED -> R.string.connected_to
        ConnectionState.CONNECTING -> R.string.connecting
        ConnectionState.ERROR -> R.string.not_connected
    }, name)
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(name.ifEmpty { stringResource(R.string.xbmc_media_center) }, maxLines = 1) },
        leadingIcon = {
            Box(Modifier.size(10.dp).background(statusColor, CircleShape))
        },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = status) },
    )
}

/** Lists the media centers to switch between, and links to managing them */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostSwitcherSheet(onDismiss: () -> Unit, onSwitched: () -> Unit) {
    val context = LocalContext.current
    val hostManager = remember { HostManager.getInstance(context) }
    val hosts = remember { hostManager.hosts }
    val currentId = hostManager.hostInfo?.id

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.switch_media_center), style = MaterialTheme.typography.titleLarge,
             modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Column {
            hosts.forEach { host ->
                ListItem(
                    headlineContent = { Text(host.name) },
                    supportingContent = { Text(host.address) },
                    leadingContent = { Icon(Icons.Rounded.Dns, contentDescription = null) },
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

/** Text to type into the media center, e.g. into a search field it's showing */
@Composable
fun SendTextDialog(title: String, initialValue: String, onSend: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialValue) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSend(text, true) }),
                modifier = Modifier.focusRequester(focusRequester),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSend(text, true) }) { Text(stringResource(R.string.remote_send_done)) }
        },
        dismissButton = {
            TextButton(onClick = { onSend(text, false) }) { Text(stringResource(R.string.remote_send)) }
        },
    )
}
