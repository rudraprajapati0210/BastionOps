package com.proxdash.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

@Composable
internal fun Modifier.cleanTap(action: () -> Unit) = clickable(
    interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = action)

@Composable
internal fun Modifier.glass(shape: Shape): Modifier {
    if (!LocalGlassEnabled.current) return this
    val colors = MaterialTheme.colorScheme
    val edge = Brush.linearGradient(listOf(Color.White.copy(.72f), colors.primary.copy(.13f),
        Color.White.copy(.14f), colors.primary.copy(.55f)))
    val sheen = Brush.linearGradient(listOf(Color.White.copy(.19f), colors.primary.copy(.065f),
        Color.Transparent, colors.secondary.copy(.14f)))
    return clip(shape).border(1.dp, edge, shape)
        .drawWithContent { drawRect(sheen); drawContent() }
}

@Composable
internal fun Modifier.wipe(page: Any, center: Offset = Offset.Unspecified): Modifier {
    val duration = LocalMotionPolicy.current.durationMs
    if (duration == 0) return this
    val progress = remember(page) { Animatable(0f) }
    LaunchedEffect(page) { progress.animateTo(1f, tween(duration, easing = FastOutSlowInEasing)) }
    return drawWithContent {
        if (progress.value >= 1f) drawContent() else {
            val point = if (center.isSpecified) center else Offset(size.width, 0f)
            val radius = hypot(maxOf(point.x, size.width - point.x), maxOf(point.y, size.height - point.y))
            clipPath(Path().apply { addOval(Rect(point, radius * progress.value)) }) {
                this@drawWithContent.drawContent()
            }
        }
    }
}
