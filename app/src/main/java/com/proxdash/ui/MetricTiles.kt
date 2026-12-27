package com.proxdash.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.compose.ui.zIndex
import com.proxdash.data.SettingsRepository
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proxdash.data.TileSize

internal data class MetricTile(
    val id: String,
    val title: String,
    val value: String,
    val detail: List<Pair<String, String>>,
    val drives: List<DriveUsage> = emptyList(),
    val detailGraph: (@Composable () -> Unit)? = null,
)

@Composable
internal fun TileEditButton(editing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).semantics { contentDescription = if (editing) "Finish tile editing" else "Edit tiles" }
        .cleanTap(onClick), contentAlignment = Alignment.Center) {
        Text(if (editing) "✓" else "✎", style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetricTileGrid(tiles: List<MetricTile>, sizes: Map<String, TileSize>,
    editing: Boolean, repository: SettingsRepository, order: List<String>, onResize: (String, TileSize) -> Unit) {
    val scope = rememberCoroutineScope()
    val sorted = tiles.sortedBy { order.indexOf(it.id).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
    val positions = remember { mutableMapOf<String, LayoutCoordinates>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val duration = LocalMotionPolicy.current.durationMs
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.value / 106).toInt().coerceIn(2, 6)
        val gap = 8.dp
        val unit = (maxWidth - gap * (columns - 1)) / columns - 0.5.dp
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            sorted.forEach { tile -> key(tile.id) {
                val size = sizes[tile.id] ?: TileSize.SMALL
                val width = if (size == TileSize.SMALL) unit else unit * 2 + gap
                val shape = RoundedCornerShape(22.dp)
                val lifted = dragging == tile.id
                val stretch = remember { Animatable(1f) }
                var previousSize by remember { mutableStateOf(size) }
                LaunchedEffect(size, duration) {
                    val changed = previousSize != size
                    previousSize = size
                    stretch.snapTo(if (changed && duration > 0) .98f else 1f)
                    if (changed && duration > 0) stretch.animateTo(1f, androidx.compose.animation.core.tween(duration))
                }
                val ids = sorted.map { it.id }
                val drag = if (!editing) Modifier else Modifier.pointerInput(ids, tile.id) {
                    detectDragGestures(onDragStart = { dragging = tile.id; shift = Offset.Zero },
                        onDragCancel = { dragging = null }, onDragEnd = {
                            val source = positions[tile.id]?.takeIf { it.isAttached }?.boundsInRoot()
                            if (source != null) {
                                val drop = source.center + shift
                                val target = ids.minByOrNull { id ->
                                    positions[id]?.takeIf { it.isAttached }?.boundsInRoot()?.let {
                                        if (it.contains(drop)) 0f else (it.center - drop).getDistance()
                                    } ?: Float.MAX_VALUE
                                }
                                if (target != null && target != tile.id) {
                                    val result = ids.toMutableList()
                                    result.remove(tile.id)
                                    result.add(ids.indexOf(target), tile.id)
                                    scope.launch { repository.reorder(result) }
                                }
                            }
                            dragging = null
                        }) { change, delta -> change.consume(); shift += delta }
                }
                val colors = MaterialTheme.colorScheme
                Column(Modifier.width(width).heightIn(min = when (size) {
                    TileSize.SMALL -> 76.dp
                    TileSize.SQUARE -> width
                    TileSize.WIDE -> 100.dp
                }).onGloballyPositioned { positions[tile.id] = it }.zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        translationX = if (lifted) shift.x else 0f
                        translationY = if (lifted) shift.y else 0f
                        scaleX = if (lifted) 1.02f else stretch.value
                        scaleY = if (lifted) 1.02f else 2f - stretch.value
                    }.glass(shape).background(colors.surfaceContainer, shape).then(drag).cleanTap {
                        if (editing) onResize(tile.id, TileSize.entries[(size.ordinal + 1) % 3])
                        else {
                            origin = positions[tile.id]?.boundsInRoot()?.center ?: Offset.Zero
                            selectedId = tile.id
                        }
                    }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tile.title, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    Text(tile.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (editing) Text("↔  " + size.name.lowercase(), style = MaterialTheme.typography.labelSmall)
                    else if (size != TileSize.SMALL) tile.detail.take(if (size == TileSize.WIDE) 1 else 3).forEach {
                        Text(it.first + " · " + it.second, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } }
        }
    }
    val selected = tiles.firstOrNull { it.id == selectedId } ?: return
    Dialog(onDismissRequest = { selectedId = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize().wipe(selected.id, origin), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selectedId = null }) { Text("‹ Back") }
                    Text(selected.title, style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(selected.value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    selected.detailGraph?.invoke()
                    selected.drives.forEach { DriveCard(it) }
                    selected.detail.forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(label, Modifier.weight(.42f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, Modifier.weight(.58f))
                        }
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
            }
        }
    }
}

internal data class DriveUsage(val name: String, val used: Long?, val total: Long?, val temp: Double? = null)

@Composable private fun DriveCard(drive: DriveUsage) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val total = drive.total
    val used = drive.used
    val ratio = if (total != null && total > 0 && used != null && used in 0..total) used.toFloat() / total else null
    Row(Modifier.fillMaxWidth().glass(shape).background(colors.surfaceContainer, shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (ratio != null) Canvas(Modifier.size(72.dp)) {
            drawCircle(colors.primary.copy(.16f))
            drawArc(colors.primary, -90f, ratio * 360f, true)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(drive.name, style = MaterialTheme.typography.titleMedium)
            Text(if (ratio == null) "Usage unavailable" else "${(ratio * 100).toInt()}% used · " + usageText(used, total))
            Text(drive.temp?.let { "$it °C" } ?: "Temperature unavailable", color = colors.onSurfaceVariant)
        }
    }
}
