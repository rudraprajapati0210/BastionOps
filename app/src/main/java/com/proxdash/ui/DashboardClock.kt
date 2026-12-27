package com.proxdash.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import com.proxdash.data.PaletteChoice
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun DashboardClock(palette: PaletteChoice) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000L - now % 1_000L)
        }
    }
    val matrix = palette == PaletteChoice.MATRIX
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { SimpleDateFormat("EEE, MMM d", locale) }
    val time = remember(locale) { SimpleDateFormat("HH:mm:ss", locale) }
    androidx.compose.foundation.layout.BoxWithConstraints {
        val width = maxWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale
        val style = MaterialTheme.typography.headlineLarge.copy(
            fontSize = (width / 11.5f).coerceIn(17f, 32f).sp, lineHeight = 36.sp,
            fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(time.format(Date(now)), style = style, maxLines = 1,
                fontFamily = if (matrix) FontFamily.Monospace else FontFamily.Default,
                color = MaterialTheme.colorScheme.primary)
            if (width >= 210) Text(date.format(Date(now)), style = style, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface)
        }
        if (width < 210) Text(date.format(Date(now)), style = MaterialTheme.typography.titleMedium,
            modifier = androidx.compose.ui.Modifier.padding(top = 34.dp), maxLines = 1)
    }
}
