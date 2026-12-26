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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (LocalConfiguration.current.screenWidthDp >= 490) Text(SimpleDateFormat("EEE, MMM d", locale).format(Date(now)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(SimpleDateFormat("HH:mm:ss", locale).format(Date(now)),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = if (matrix) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (matrix) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary)
    }
}
