package com.proxdash.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.proxdash.data.AnimationChoice
import com.proxdash.data.AppSettings
import com.proxdash.data.BackgroundChoice
import com.proxdash.data.EffectsChoice
import com.proxdash.data.EffectsTier
import com.proxdash.data.OrientationChoice
import com.proxdash.data.PaletteChoice
import com.proxdash.data.SettingsRepository
import com.proxdash.data.ThemeChoice
import kotlinx.coroutines.launch

/** The same display controls are used for Proxmox and Linux connections. */
@Composable
internal fun SharedSettings(settings: AppSettings, repository: SettingsRepository, effectsTier: EffectsTier) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ChoiceCard("Orientation", "Choose how BastionOps sits on your screen.",
            OrientationChoice.entries.map { it to it.displayName() }, settings.orientation,
            onChoose = { scope.launch { repository.setOrientation(it) } })
        ToggleCard("Keep screen on", "Prevent the display from timing out while BastionOps is open.",
            settings.keepScreenOn) { scope.launch { repository.setKeepScreenOn(it) } }
        ChoiceCard("Dim after inactivity", "Lower brightness after no touch activity; the screen stays on.",
            listOf(0 to "Off", 1 to "1 min", 5 to "5 min", 10 to "10 min", 30 to "30 min"),
            settings.dimAfterMinutes, onChoose = { scope.launch { repository.setDimAfterMinutes(it) } })
        ToggleCard("Immersive full screen", "Hide system bars; swipe from an edge to reveal them.",
            settings.immersive) { scope.launch { repository.setImmersive(it) } }
        ChoiceCard("Theme", "Choose the display brightness and system behavior.",
            ThemeChoice.entries.map { it to it.displayName() }, settings.theme,
            onChoose = { scope.launch { repository.setTheme(it) } })
        ChoiceCard("Colour palette", "Pantone-inspired tones, or your Android system colours.",
            PaletteChoice.entries.filter { it != PaletteChoice.MATERIAL_YOU || Build.VERSION.SDK_INT >= 31 }
                .map { it to it.displayName() }, settings.palette,
            onChoose = { scope.launch { repository.setPalette(it) } })
        ToggleCard("Liquid glass", "Translucent, theme-aware panels and dock.",
            settings.glassEnabled) { scope.launch { repository.setGlassEnabled(it) } }
        ChoiceCard("Live background", "Soft palette colours drift behind the dashboard.",
            BackgroundChoice.entries.map { it to it.displayName() }, settings.background,
            onChoose = { scope.launch { repository.setBackground(it) } })
        ChoiceCard("Effects quality", "Auto adapts to memory, battery and frame times. Current: ${effectsTier.name.lowercase()}.",
            EffectsChoice.entries.map { it to it.displayName() }, settings.effects,
            onChoose = { scope.launch { repository.setEffects(it) } })
        ChoiceCard("Animations", "Off also follows Android's remove-animations setting.",
            AnimationChoice.entries.map { it to it.displayName() }, settings.animations,
            onChoose = { scope.launch { repository.setAnimations(it) } })
        ChoiceCard("Refresh interval", "How often live data updates.",
            listOf(2 to "2 s", 5 to "5 s", 10 to "10 s", 30 to "30 s", 60 to "60 s"),
            settings.refreshSeconds, onChoose = { scope.launch { repository.setRefreshSeconds(it) } })
        Text("The same display settings apply to every connection.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
