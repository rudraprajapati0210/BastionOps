package com.proxdash.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proxdash.data.*
import com.proxdash.network.ConnectionTester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private data class Switcher(val profiles: Map<String, ServerConfig>, val current: String,
    val select: (String) -> Unit, val add: () -> Unit)

private val LocalSwitcher = staticCompositionLocalOf<Switcher> { error("No machine directory") }

@Composable
private fun rememberDashboard(store: ConnectionStore, repository: SettingsRepository, visible: Boolean): LiveDashboard {
    val dashboard = remember(store) { LiveDashboard(store, repository) }
    val scope = rememberCoroutineScope()
    DisposableEffect(dashboard, visible) {
        if (visible) dashboard.start(scope)
        onDispose { dashboard.stop() }
    }
    return dashboard
}

@Composable
internal fun MachineRoot(repository: SettingsRepository, runtime: EffectsRuntime) {
    val context = LocalContext.current.applicationContext
    val root = remember { ConnectionStore(context) }
    val directory = root.directory.collectAsState(initial = null).value ?: return
    val stores = remember(directory.ids) { directory.ids.associateWith { ConnectionStore(context, it) } }
    val profiles = stores.mapValues { (_, store) -> store.config.collectAsState(initial = null).value ?: return }
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    val switcher = remember(profiles, directory.active) {
        Switcher(profiles, directory.active, { id -> scope.launch { root.select(id) } },
            { adding = UUID.randomUUID().toString() })
    }
    val id = adding ?: directory.active
    CompositionLocalProvider(LocalSwitcher provides switcher) {
        key(id) {
            if (id == "all") {
                Fleet(stores, repository, runtime)
            } else {
                val store = remember(id) { ConnectionStore(context, id) }
                val tester = remember(store) { ConnectionTester(store::secretFor, store::recordActive) }
                if (adding != null) {
                    val prefs by repository.settings.collectAsState(initial = AppSettings())
                    val tier = resolveEffects(prefs.effects, runtime.inputs)
                    BackHandler { adding = null }
                    SetupWizard(ServerConfig(), repository, store, tester,
                        backgroundBudget(prefs.background, tier, prefs.animations, runtime.systemAnimationsEnabled),
                        runtime.visible, true, { adding = null }, { adding = null })
                } else {
                    val dashboard = rememberDashboard(store, repository, runtime.visible)
                    ProxDashApp(repository, store, tester, dashboard, runtime)
                }
            }
        }
    }
}

@Composable
internal fun MachineMenu() {
    val menu = LocalSwitcher.current
    var open by remember { mutableStateOf(false) }
    val current = menu.profiles[menu.current]
    Box {
        FilledTonalButton(onClick = { open = true },
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .16f),
                contentColor = MaterialTheme.colorScheme.primary),
            contentPadding = PaddingValues(horizontal = 14.dp)) {
            Text(current?.kind?.label ?: "All machines", maxLines = 1)
            Text("  ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false },
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f)) {
            fun choose(id: String) { open = false; menu.select(id) }
            DropdownMenuItem(text = { Text("All machines · ${menu.profiles.size}") }, onClick = { choose("all") })
            HorizontalDivider()
            menu.profiles.forEach { (id, profile) ->
                DropdownMenuItem(text = {
                    Column {
                        Text(profile.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${profile.kind.label} · ${profile.nodeName}", style = MaterialTheme.typography.bodySmall)
                    }
                }, trailingIcon = { if (menu.current == id) Text("✓") }, onClick = { choose(id) })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("+  Add machine", color = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; menu.add() })
        }
    }
}

@Composable
private fun Fleet(stores: Map<String, ConnectionStore>, repository: SettingsRepository, runtime: EffectsRuntime) {
    val prefs by repository.settings.collectAsState(initial = AppSettings())
    val tier = resolveEffects(prefs.effects, runtime.inputs)
    val menu = LocalSwitcher.current
    ProxDashTheme(prefs.theme, prefs.palette, prefs.glassEnabled) {
        Surface(Modifier.fillMaxSize()) {
            LiveBackground(backgroundBudget(prefs.background, tier, prefs.animations, runtime.systemAnimationsEnabled),
                runtime.visible, prefs.palette)
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { DashboardClock(prefs.palette) }
                    MachineMenu()
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = (maxWidth.value / 245).toInt().coerceIn(1, 4)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        stores.entries.chunked(columns).forEach { group ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                group.forEach { (id, store) -> key(id) {
                                    val config = menu.profiles.getValue(id)
                                    Card(Modifier.weight(1f).clickable { menu.select(id) }) {
                                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(config.kind.label, color = MaterialTheme.colorScheme.primary)
                                            Text(config.displayName, style = MaterialTheme.typography.titleLarge,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (config.kind == ServerKind.PROXMOX) {
                                                val state by rememberDashboard(store, repository, runtime.visible).state.collectAsState()
                                                val host = state.snapshot?.host
                                                Text(when {
                                                    state.stale -> "Last known data"
                                                    host != null -> "Connected"
                                                    state.loading -> "Connecting…"
                                                    else -> "Offline"
                                                })
                                                Summary(host?.cpuFraction?.times(100), host?.memory?.used, null)
                                                state.snapshot?.let { Text("${it.runningGuests} guests running") }
                                            } else SshSummary(config, store, runtime.visible, prefs.refreshSeconds)
                                        }
                                    }
                                } }
                                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SshSummary(config: ServerConfig, store: ConnectionStore, visible: Boolean, seconds: Int) {
    val context = LocalContext.current
    var last by remember { mutableStateOf<LinuxSample?>(null) }
    var cpu by remember { mutableStateOf<Double?>(null) }
    var status by remember { mutableStateOf("Connecting…") }
    LaunchedEffect(visible, config, seconds) {
        while (visible) {
            try {
                val next = LinuxSsh(context).sample(config, store.secretFor(config).orEmpty())
                cpu = next.cpuPercent(last)
                last = next
                status = "Connected"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { status = if (last == null) "Offline" else "Last known data" }
            delay(seconds.coerceAtLeast(2) * 1000L)
        }
    }
    Text(status)
    Summary(cpu, last?.let { it.memoryTotal - it.memoryAvailable }, last?.gaming?.fps)
    last?.temperatureC?.let { Text("%.1f °C".format(it)) }
}

@Composable
private fun Summary(cpu: Double?, ram: Long?, fps: Double?) {
    Text("CPU " + (cpu?.let { "%.0f%%".format(it) } ?: "—") + "   RAM " +
        (ram?.let { "%.1f GiB".format(it / 1073741824.0) } ?: "—"))
    fps?.let { Text("%.0f FPS".format(it), color = MaterialTheme.colorScheme.primary) }
}
