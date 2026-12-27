package com.proxdash.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint
import android.graphics.Typeface
import com.proxdash.data.BackgroundBudget
import com.proxdash.data.PaletteChoice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

/** A single draw surface; animation state is read only by Canvas, not the Compose tree. */
@Composable
internal fun LiveBackground(budget: BackgroundBudget, visible: Boolean, palette: PaletteChoice,
                            modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val base = scheme.background
    val dark = base.luminance() < 0.20f
    // Native interpretations of CSS Mesh's "dreamy" (light) and "twilightDark" (dark).
    val colors = when {
        palette == PaletteChoice.VERY_PERI && !dark -> listOf(
            Color(0xFFFFAFCB), Color(0xFFB9A8F1), Color(0xFFFFC7A7))
        palette == PaletteChoice.VERY_PERI && dark -> listOf(
            Color(0xFF7655A8), Color(0xFF34477D), Color(0xFF9D4E77))
        palette == PaletteChoice.CLASSIC_BLUE && dark -> listOf(
            Color(0xFF497BA9), Color(0xFF284776), Color(0xFF786A9F))
        dark -> listOf(scheme.primary, scheme.primaryContainer, scheme.secondary)
        else -> listOf(lerp(scheme.primary, Color.White, 0.50f),
            lerp(scheme.secondary, Color.White, 0.48f),
            lerp(scheme.primaryContainer, Color.White, 0.25f))
    }
    val tint = if (dark) 0.24f else 0.42f
    val rainPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = 18f
    } }
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(budget.framesPerSecond, visible) {
        if (!visible || budget.framesPerSecond == 0) return@LaunchedEffect
        val start = SystemClock.elapsedRealtime()
        val offset = seconds
        while (isActive) {
            seconds = offset + (SystemClock.elapsedRealtime() - start) / 1000f
            delay(1000L / budget.framesPerSecond)
        }
    }
    Canvas(modifier.fillMaxSize()) {
        drawRect(base)
        if (budget.layers == 0) return@Canvas
        if (palette == PaletteChoice.MATRIX) {
            val columns = (size.width / 30f).toInt().coerceIn(8, 48)
            val rows = (size.height / 32f).toInt().coerceIn(8, 36)
            val glyphs = "01ABCDEF[]{}<>/"
            for (column in 0 until columns) {
                val position = seconds * (2.4f + column % 7 * .45f) + column * 7.31f
                val head = position.toInt()
                val step = size.height / rows
                for (distance in 0..minOf(9, rows - 1)) {
                    val row = (head - distance + rows) % rows
                    rainPaint.color = android.graphics.Color.argb(
                        if (distance == 0) 152 else 92 - distance * 9, 75, 236, 113)
                    val char = glyphs[(column * 17 + row * 13 + head / rows) % glyphs.length].toString()
                    val y = (row + position - head) * step
                    val x = column * size.width / columns
                    drawContext.canvas.nativeCanvas.drawText(char, x, y, rainPaint)
                    if (row == 0) drawContext.canvas.nativeCanvas.drawText(char, x, y + size.height, rainPaint)
                }
            }
            return@Canvas
        }
        val time = seconds
        val span = maxOf(size.width, size.height)
        repeat(budget.layers) { index ->
            val phase = index * 2.15f
            val x = size.width * (0.16f + index * 0.34f + sin(time * 0.29f + phase) * 0.18f)
            val y = size.height * (0.28f + (index % 2) * 0.38f + cos(time * 0.37f + phase) * 0.22f)
            drawRect(Brush.radialGradient(
                colors = listOf(colors[index].copy(alpha = tint), Color.Transparent),
                center = Offset(x, y), radius = span * 0.72f,
            ))
        }
        // Staggered points follow two soft waves, with continuous edge wrapping.
        repeat(18 * budget.layers) { i ->
            val t = (i * .618034f + time * (.014f + i % 4 * .006f)) % 1f
            val y = .5f + .26f * sin(t * 6.28f + time * .48f + i % 2 * 2f) +
                .16f * cos(i * 5.7f + time * .32f)
            val alpha = (.22f + .11f * sin(i + time * 1.4f)) * sin(t * 3.14159f)
            drawCircle(scheme.primary.copy(alpha = alpha.coerceIn(0f, 1f)),
                (.75f + i % 3 * .45f) * density, Offset(size.width * t, size.height * y))
        }
    }
}
