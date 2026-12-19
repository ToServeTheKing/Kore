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
package org.xbmc.kore.ui.compose.remote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.isSpecified
import kotlinx.coroutines.launch
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import org.xbmc.kore.R

/**
 * A touchpad for the remote: swipe to move, tap to select, hold for the context menu, and swipe with two fingers
 * to seek. Ported from the swipe keypad in xbmc/Kore#1076 by Christian Thackston
 */
@Composable
internal fun Touchpad(modifier: Modifier, dispatch: (RemoteAction) -> Boolean) {
    val handle by rememberUpdatedState(dispatch)
    // Feedback, so it's clear the pad understood without looking at the TV: a trail under the finger, the edge
    // swiped toward lighting up, and a ripple where tapped
    val scope = rememberCoroutineScope()
    val trail = remember { mutableStateListOf<Offset>() }
    val trailAlpha = remember { Animatable(1f) }
    var lastTouch by remember { mutableStateOf(Offset.Unspecified) }
    var flashed by remember { mutableStateOf<RemoteAction?>(null) }
    val flash = remember { Animatable(0f) }
    var ripplePoint by remember { mutableStateOf(Offset.Unspecified) }
    var rippleLong by remember { mutableStateOf(false) }
    val ripple = remember { Animatable(1f) }
    val send: (RemoteAction) -> Unit = { action ->
        if (handle(action)) when (action) {
            RemoteAction.SELECT, RemoteAction.CONTEXT -> {
                ripplePoint = lastTouch
                rippleLong = action == RemoteAction.CONTEXT
                scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(if (rippleLong) 600 else 400)) }
            }
            else -> {
                flashed = action
                scope.launch { flash.snapTo(1f); flash.animateTo(0f, tween(380)) }
            }
        }
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val enabled = lifecycle == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused
    val name = stringResource(R.string.remote_touchpad)
    val select = stringResource(R.string.select)
    val context = stringResource(R.string.remote_context)
    val actions = listOf(
        CustomAccessibilityAction(stringResource(R.string.left)) { send(RemoteAction.LEFT); true },
        CustomAccessibilityAction(stringResource(R.string.right)) { send(RemoteAction.RIGHT); true },
        CustomAccessibilityAction(stringResource(R.string.up)) { send(RemoteAction.UP); true },
        CustomAccessibilityAction(stringResource(R.string.down)) { send(RemoteAction.DOWN); true }
    )
    var touch by remember { mutableStateOf<Offset?>(null) }
    val idle by remember { derivedStateOf { touch == null } }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(36.dp)
    val padColor = colors.surfaceContainer
    BoxWithConstraints(modifier.clip(shape)
        .background(Brush.verticalGradient(listOf(lerp(padColor, colors.primary, .07f), padColor)))
        .border(1.dp, colors.outline.copy(alpha = .28f), shape)
        .clearAndSetSemantics {
            contentDescription = name
            role = Role.Button
            onClick(select) { send(RemoteAction.SELECT); true }
            onLongClick(context) { send(RemoteAction.CONTEXT); true }
            customActions = actions
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectRemoteGestures(onPosition = { point ->
                touch = point
                if (point != null) {
                    lastTouch = point
                    if (trail.isEmpty()) scope.launch { trailAlpha.snapTo(1f) }
                    trail.add(point)
                    if (trail.size > 16) trail.removeAt(0)
                } else {
                    scope.launch {
                        trailAlpha.animateTo(0f, tween(250))
                        trail.clear()
                    }
                }
            }, send = { send(it) })
        }, contentAlignment = Alignment.Center
    ) {
        PadSurface { touch }
        PadFeedback(trail, { trailAlpha.value }, { flashed }, { flash.value }, { ripplePoint }, { rippleLong },
                    { ripple.value })
        if (idle) {
            val textHeight = maxHeight / LocalDensity.current.fontScale
            Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (textHeight > 168.dp) {
                    SwipeMark(colors.primary)
                    Spacer(Modifier.height(14.dp))
                }
                if (textHeight > 40.dp) {
                    Text(stringResource(R.string.remote_swipe), style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface, textAlign = TextAlign.Center)
                }
                if (textHeight > 98.dp) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.remote_hint), style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private suspend fun PointerInputScope.detectRemoteGestures(
    onPosition: (Offset?) -> Unit,
    send: (RemoteAction) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onPosition(down.position)
        val start = SystemClock.uptimeMillis()
        val gesture = RemoteGesture(
            size.width / density, size.height / density,
            down.position.x / density, down.position.y / density,
            viewConfiguration.longPressTimeoutMillis, viewConfiguration.touchSlop / density
        )
        try {
            while (!gesture.done) {
                val deadline = gesture.deadline
                val event = if (deadline == null) awaitPointerEvent() else
                    withTimeoutOrNull((deadline - (SystemClock.uptimeMillis() - start)).coerceAtLeast(1)) {
                        awaitPointerEvent()
                    }
                if (event == null) {
                    gesture.timeout(SystemClock.uptimeMillis() - start)?.let(send)
                    continue
                }
                if (event.changes.any { it.isConsumed }) break
                val active = event.changes.filter { it.pressed }
                event.changes.forEach { it.consume() }
                if (active.isEmpty()) {
                    // Some devices coalesce the last movement into the up event.
                    val up = event.changes.singleOrNull()
                    if (up != null) {
                        gesture.move(up.position.x / density, up.position.y / density,
                            up.uptimeMillis - down.uptimeMillis)?.let(send)
                    }
                    gesture.release()?.let(send)
                    break
                }
                val center = active.fold(Offset.Zero) { p, change ->
                    p + change.position
                } / active.size.toFloat()
                onPosition(center)
                gesture.move(center.x / density, center.y / density,
                    active.first().uptimeMillis - down.uptimeMillis, active.size)?.let(send)
            }
        } finally {
            onPosition(null)
        }
    }
}

@Composable
private fun SwipeMark(tint: Color) {
    Canvas(Modifier.size(64.dp, 36.dp)) {
        // A curved swipe trail with a solid fingertip and a fading origin.
        val start = Offset(10.dp.toPx(), 26.dp.toPx())
        val end = Offset(54.dp.toPx(), 10.dp.toPx())
        val trail = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(center.x, start.y, center.x, end.y, end.x, end.y)
        }
        drawPath(trail, Brush.horizontalGradient(listOf(tint.copy(alpha = .15f), tint)),
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(tint.copy(alpha = .4f), 4.dp.toPx(), start)
        drawCircle(tint.copy(alpha = .18f), 11.dp.toPx(), end)
        drawCircle(tint, 6.dp.toPx(), end)
    }
}

@Composable
private fun PadSurface(touch: () -> Offset?) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize()) {
        val point = touch()
        val spacing = 18.dp.toPx()
        val columns = ((size.width / 2 - spacing) / spacing).toInt()
        val rows = ((size.height / 2 - spacing) / spacing).toInt()
        val fadeRadius = 144.dp.toPx()
        for (x in -columns..columns) for (y in -rows..rows) {
            val offset = Offset(x * spacing, y * spacing)
            val fade = if (point != null) 1f else ((offset.getDistance() / fadeRadius - .55f) * 2).coerceIn(0f, 1f)
            if (fade > 0) drawCircle(colors.onSurfaceVariant.copy(alpha = .21f * fade),
                1.dp.toPx(), center + offset)
        }
        if (point != null) {
            drawCircle(Brush.radialGradient(
                listOf(colors.primary.copy(alpha = .32f), Color.Transparent), point, 90.dp.toPx()
            ), 90.dp.toPx(), point)
            drawCircle(colors.primary, 26.dp.toPx(), point, style = Stroke(2.dp.toPx()))
            drawCircle(colors.primary, 5.dp.toPx(), point)
        }
    }
}

/** The swipe trail, the edge flash and the tap ripple, drawn over the pad */
@Composable
private fun PadFeedback(trail: List<Offset>, trailAlpha: () -> Float, flashed: () -> RemoteAction?, flash: () -> Float,
                        ripplePoint: () -> Offset, rippleLong: () -> Boolean, ripple: () -> Float) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize()) {
        // The trail thickens and brightens toward the finger
        val alpha = trailAlpha()
        if (trail.size > 1 && alpha > 0f) {
            for (i in 1 until trail.size) {
                val f = i.toFloat() / trail.size
                drawLine(colors.primary.copy(alpha = 0.5f * f * alpha), trail[i - 1], trail[i],
                         strokeWidth = (2f + 8f * f).dp.toPx(), cap = StrokeCap.Round)
            }
        }
        // The edge the swipe went toward
        val f = flash()
        val action = flashed()
        if (f > 0f && action != null) {
            val band = 56.dp.toPx()
            val color = (if (action == RemoteAction.SEEK_BACK || action == RemoteAction.SEEK_FORWARD) colors.tertiary
                         else colors.primary).copy(alpha = 0.4f * f)
            when (action) {
                RemoteAction.LEFT, RemoteAction.SEEK_BACK -> drawRect(
                    Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, band), size = size.copy(width = band))
                RemoteAction.RIGHT, RemoteAction.SEEK_FORWARD -> drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, color), size.width - band, size.width),
                    topLeft = Offset(size.width - band, 0f), size = size.copy(width = band))
                RemoteAction.UP -> drawRect(
                    Brush.verticalGradient(listOf(color, Color.Transparent), 0f, band), size = size.copy(height = band))
                RemoteAction.DOWN -> drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, color), size.height - band, size.height),
                    topLeft = Offset(0f, size.height - band), size = size.copy(height = band))
                else -> {}
            }
        }
        // A ripple where tapped; a slower, larger one for a long press
        val r = ripple()
        val point = ripplePoint()
        if (r < 1f && point.isSpecified) {
            val max = (if (rippleLong()) 140.dp else 90.dp).toPx()
            drawCircle(colors.primary.copy(alpha = 0.35f * (1f - r)), 20.dp.toPx() + (max - 20.dp.toPx()) * r, point)
            drawCircle(colors.primary.copy(alpha = 0.8f * (1f - r)), 20.dp.toPx() + (max - 20.dp.toPx()) * r, point,
                       style = Stroke(2.dp.toPx()))
        }
    }
}
