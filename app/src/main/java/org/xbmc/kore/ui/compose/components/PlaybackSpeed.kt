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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.xbmc.kore.R
import org.xbmc.kore.data.PlaybackState
import org.xbmc.kore.data.PlayerState
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.TempoStatus
import java.text.DecimalFormat
import kotlin.math.abs

/** The speeds offered. Kodi takes from 0.75 to 1.55 */
private val SPEEDS = listOf(0.8, 1.0, 1.1, 1.25, 1.5)

@Composable
private fun speedLabel(speed: Double) = stringResource(R.string.playback_speed_value, DecimalFormat("0.##").format(speed))

private fun PlayerState.isAt(speed: Double) = abs(tempo - speed) < 0.01

/**
 * Changes the speed when it can be, and otherwise says why not. Kodi needs one of its settings on for it, which
 * is offered with what it does to the sound, never just turned on
 */
@Composable
private fun rememberSpeedChooser(state: PlayerState, viewModel: PlayerViewModel): (Double) -> Unit {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(state)
    var asking by remember { mutableStateOf<Double?>(null) }
    asking?.let { speed ->
        AlertDialog(
            onDismissRequest = { asking = null },
            icon = { Icon(Icons.Rounded.Speed, null) },
            title = { Text(stringResource(R.string.playback_speed)) },
            text = { Text(stringResource(R.string.playback_speed_needs_sync)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    scope.launch {
                        if (viewModel.enableDisplaySync() == TempoStatus.AVAILABLE) viewModel.setTempo(speed)
                        viewModel.say(R.string.playback_speed_restart)
                    }
                }) { Text(stringResource(R.string.playback_speed_turn_on)) }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    return { speed ->
        scope.launch {
            when {
                current.isAt(speed) -> {}
                current.playback != PlaybackState.PLAYING -> viewModel.say(R.string.playback_speed_paused)
                else -> when (viewModel.tempoStatus()) {
                    TempoStatus.AVAILABLE -> viewModel.setTempo(speed)
                    TempoStatus.NEEDS_DISPLAY_SYNC -> asking = speed
                    TempoStatus.UNAVAILABLE -> viewModel.say(R.string.playback_speed_unavailable)
                }
            }
        }
    }
}

/** The playback speed as a button with a menu, for the remote's card. It shows the speed when it isn't normal */
@Composable
fun SpeedMenu(state: PlayerState, viewModel: PlayerViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val choose = rememberSpeedChooser(state, viewModel)
    Box {
        IconButton(onClick = { expanded = true }) {
            if (state.isAt(1.0)) Icon(Icons.Rounded.Speed, stringResource(R.string.playback_speed))
            else Text(speedLabel(state.tempo), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                      color = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SPEEDS.forEach { speed ->
                DropdownMenuItem(
                    text = { Text(if (speed == 1.0) stringResource(R.string.playback_speed_normal) else speedLabel(speed)) },
                    leadingIcon = { RadioButton(selected = state.isAt(speed), onClick = null) },
                    onClick = { expanded = false; choose(speed) },
                )
            }
        }
    }
}

/** The playback speeds side by side, for the full player */
@Composable
fun SpeedPicker(state: PlayerState, viewModel: PlayerViewModel) {
    val choose = rememberSpeedChooser(state, viewModel)
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.playback_speed), style = MaterialTheme.typography.titleSmall,
             modifier = Modifier.padding(bottom = 8.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SPEEDS.forEachIndexed { index, speed ->
                SegmentedButton(
                    selected = state.isAt(speed),
                    onClick = { choose(speed) },
                    shape = SegmentedButtonDefaults.itemShape(index, SPEEDS.size),
                    // Five in a row leave no room for the check mark
                    icon = {},
                    label = { Text(speedLabel(speed), maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}
