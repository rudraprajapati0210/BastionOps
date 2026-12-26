package com.proxdash.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A compact dock whose selection follows a drag and settles at the chosen icon. */
@Composable
internal fun <T> FloatingDock(items: List<T>, selected: T, vertical: Boolean,
    label: (T) -> String, icon: @Composable (T) -> Unit, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val available = if (vertical) config.screenHeightDp else config.screenWidthDp
    val itemDp = (((available - 40) / items.size) - 4).coerceIn(30, 50).dp
    val pitch = itemDp + 4.dp
    val pitchPx = with(density) { pitch.toPx() }
    val selectedIndex = items.indexOf(selected).coerceAtLeast(0)
    val choose by rememberUpdatedState(onSelect)
    var dragging by remember { mutableStateOf(false) }
    var draggedPx by remember { mutableFloatStateOf(0f) }
    val settled by animateDpAsState(pitch * selectedIndex, tween(LocalMotionPolicy.current.durationMs),
        label = "dock selection")
    val position = if (dragging) with(density) { draggedPx.toDp() } else settled
    val glass = LocalGlassEnabled.current
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.glass(RoundedCornerShape(32.dp)).pointerInput(items, vertical, pitchPx) {
        detectDragGestures(onDragStart = {
            dragging = true
            draggedPx = ((if (vertical) it.y else it.x) - pitchPx / 2).coerceIn(0f, items.lastIndex * pitchPx)
        }, onDragEnd = {
            val index = (draggedPx / pitchPx).roundToInt().coerceIn(items.indices)
            dragging = false
            choose(items[index])
        }, onDragCancel = { dragging = false }) { change, amount ->
            change.consume()
            draggedPx = (draggedPx + if (vertical) amount.y else amount.x)
                .coerceIn(0f, (items.lastIndex) * pitchPx)
        }
    }, shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = if (glass) 0.37f else 0.94f),
        border = if (glass) BorderStroke(1.dp, scheme.onSurface.copy(alpha = 0.32f)) else null,
        shadowElevation = if (glass) 12.dp else 5.dp) {
        Box(Modifier.padding(6.dp)) {
            Box(Modifier.offset(x = if (vertical) 0.dp else position,
                y = if (vertical) position else 0.dp).size(itemDp)
                .background(scheme.primaryContainer.copy(alpha = if (glass) 0.83f else 1f),
                    RoundedCornerShape(22.dp)))
            if (vertical) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item -> DockSlot(itemDp, label(item), { icon(item) }) { onSelect(item) } }
            } else Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item -> DockSlot(itemDp, label(item), { icon(item) }) { onSelect(item) } }
            }
        }
    }
}

@Composable
private fun DockSlot(size: androidx.compose.ui.unit.Dp, label: String,
    icon: @Composable () -> Unit, onClick: () -> Unit) {
    Box(Modifier.size(size).semantics { contentDescription = label }.cleanTap(onClick),
        contentAlignment = Alignment.Center) { icon() }
}
