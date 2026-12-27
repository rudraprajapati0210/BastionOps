package com.proxdash.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import android.content.res.Configuration
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proxdash.data.AppSettings
import com.proxdash.data.ConnectionStore
import com.proxdash.data.LinuxSample
import com.proxdash.data.LinuxSsh
import com.proxdash.data.ServerConfig
import com.proxdash.data.ThemeChoice
import com.proxdash.data.OrientationChoice
import com.proxdash.data.PaletteChoice
import com.proxdash.data.EffectsTier
import com.proxdash.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import androidx.compose.runtime.rememberCoroutineScope
import java.util.Locale
import android.os.SystemClock

private enum class LinuxTab { OVERVIEW, STORAGE, PROCESSES, APPS }
private enum class ProcessView { PROCESSES, DOCKER, TERMINAL }

@Composable
fun LinuxHome(config: ServerConfig, store: ConnectionStore, settings: AppSettings,
    visible: Boolean, onEdit: () -> Unit, repository: SettingsRepository, effectsTier: EffectsTier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ssh = remember { LinuxSsh(context) }
    val windows = config.kind == com.proxdash.data.ServerKind.WINDOWS
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var sample by remember(config.localAddress, config.username) { mutableStateOf<LinuxSample?>(null) }
    var previous by remember(config.localAddress, config.username) { mutableStateOf<LinuxSample?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(LinuxTab.OVERVIEW) }
    var loading by remember { mutableStateOf(true) }
    var sampledAt by remember { mutableStateOf(0L) }
    var previousAt by remember { mutableStateOf(0L) }
    var searchOpen by remember { mutableStateOf(false) }
    var processQuery by remember { mutableStateOf("") }
    var processView by remember { mutableStateOf(ProcessView.PROCESSES) }
    var showSettings by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf<String?>(null) }
    var launchStatus by remember { mutableStateOf<String?>(null) }
    var showPower by remember { mutableStateOf(false) }
    var editingTiles by remember { mutableStateOf(false) }
    BackHandler(showSettings) { showSettings = false }
    var powerBusy by remember { mutableStateOf(false) }
    var powerMessage by remember { mutableStateOf<String?>(null) }
    var temperatures by remember(config.localAddress) { mutableStateOf<List<Double?>>(emptyList()) }
    var recentSamples by remember(config.localAddress) { mutableStateOf<List<LinuxSample>>(emptyList()) }
    var times by remember(config.localAddress) { mutableStateOf<List<Long>>(emptyList()) }
    var powerSamples by remember(config.localAddress) { mutableStateOf<List<Double?>>(emptyList()) }
    LaunchedEffect(config, settings.refreshSeconds, visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            try {
                val secret = store.secretFor(config).orEmpty()
                val next = ssh.sample(config, secret)
                val now = SystemClock.elapsedRealtime()
                times = (times + System.currentTimeMillis()).takeLast(60)
                powerSamples = (powerSamples + next.cpuPowerWatts(sample, (now - sampledAt) / 1000.0)).takeLast(60)
                previous = sample
                previousAt = sampledAt
                sample = next
                recentSamples = (recentSamples + next).takeLast(60)
                temperatures = (temperatures + next.temperatureC).takeLast(60)
                sampledAt = now
                error = null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message ?: "SSH refresh failed." }
            loading = false
            delay(settings.refreshSeconds.coerceAtLeast(2) * 1000L)
        }
    }
    Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground) { Box(Modifier.fillMaxSize()) {
        LiveBackground(com.proxdash.data.backgroundBudget(settings.background,
            effectsTier, settings.animations, LocalMotionPolicy.current.durationMs > 0), visible, settings.palette)
        LazyColumn(Modifier.fillMaxSize().wipe(tab), state = remember(tab) { androidx.compose.foundation.lazy.LazyListState() }, contentPadding = PaddingValues(
            start = if (landscape) 84.dp else 16.dp, top = 16.dp, end = 16.dp,
            bottom = if (landscape) 16.dp else 84.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                val compact = LocalConfiguration.current.screenWidthDp < 620
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            DashboardClock(settings.palette)
                            Text("${config.displayName} / ${config.kind.label}", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!compact) MachineMenu()
                        if (tab == LinuxTab.OVERVIEW) TileEditButton(editingTiles, onClick = { editingTiles = !editingTiles })
                        if (!windows) LinuxPowerIcon { powerMessage = null; showPower = true }
                        LinuxSettingsIcon { showSettings = true }
                    }
                    if (compact) MachineMenu()
                }
            }
            if (loading && sample == null) item { LinuxCard {
                Text("Connecting securely…")
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Verifying the SSH host and collecting the first sample.")
            } }
            error?.let { problem -> item { LinuxCard { Text(if (sample == null) problem else "Last known data · $problem", color = MaterialTheme.colorScheme.error) } } }
            val current = sample
            if (current != null) when (tab) {
                LinuxTab.OVERVIEW -> {
                    val elapsed = (sampledAt - previousAt) / 1000.0
                    val rates = current.networkRates(previous, elapsed).associateBy { it.first }
                    val cpuRates = recentSamples.zipWithNext().mapNotNull { (a, b) -> b.cpuPercent(a) }
                    val tempValues = temperatures.filterNotNull()
                    val watts = current.cpuPowerWatts(previous, elapsed)
                    val validPower = powerSamples.filterNotNull()
                    val coreHistory = recentSamples.zipWithNext().flatMap { (a,b) -> b.corePercents(a) }.groupBy { it.first }
                    val coreDetails = current.corePercents(previous).map { (name, value) ->
                        val history = coreHistory[name].orEmpty().mapNotNull { it.second }
                        name to (value?.let { "${fmt(it)}%" } ?: "Collecting…") +
                            (history.takeIf { it.isNotEmpty() }?.let {
                                " · avg ${fmt(it.average())}% · peak ${fmt(it.max())}%"
                            } ?: "")
                    }
                    val sensorDetails = current.sensors.map { sensor ->
                        val history = recentSamples.mapNotNull { observed ->
                            observed.sensors.firstOrNull { it.name == sensor.name }?.temperatureC
                        }
                        sensor.name to ("${fmt(sensor.temperatureC)} °C" +
                            (history.takeIf { it.isNotEmpty() }?.let {
                                " · avg ${fmt(it.average())} · low ${fmt(it.min())} · peak ${fmt(it.max())} °C"
                            } ?: ""))
                    }
                    val rx = rates.values.sumOf { it.second.first }.takeIf { rates.isNotEmpty() }
                    val tx = rates.values.sumOf { it.second.second }.takeIf { rates.isNotEmpty() }
                    val tiles = gamingTiles(current, recentSamples, times) + listOf(
                        MetricTile("cpu", "CPU", current.cpuPercent(previous)?.let { "${fmt(it)}%" } ?: "Collecting…",
                            (if (windows) listOf("Model" to current.cpuModel.orEmpty(),
                                "Threads" to current.cpuCores.toString(), "OS" to current.kernel,
                                "Uptime" to "${current.uptimeSeconds / 60} min") else listOf("Model" to (current.cpuModel ?: "Unavailable"),
                                "Cores" to (current.cpuCores?.toString() ?: "Unavailable"),
                                "Average · observed" to (cpuRates.takeIf { it.isNotEmpty() }?.average()?.let { "${fmt(it)}%" } ?: "Unavailable"),
                                "Peak · observed" to (cpuRates.maxOrNull()?.let { "${fmt(it)}%" } ?: "Unavailable"),
                                "Power · RAPL" to (watts?.let { "${fmt(it)} W" } ?: "Sensor unavailable"),
                                "Power average · observed" to (validPower.takeIf { it.isNotEmpty() }
                                    ?.average()?.let { "${fmt(it)} W" } ?: "Unavailable"),
                                "Power peak · observed" to (validPower.maxOrNull()?.let { "${fmt(it)} W" }
                                    ?: "Unavailable")) +
                                (if (coreDetails.isEmpty()) listOf("Per-core usage" to "Unavailable from /proc/stat")
                                else coreDetails) + listOf("Kernel" to current.kernel, "Uptime" to "${current.uptimeSeconds / 60} min", "Load" to (current.load ?: "Unavailable"))),
                            detailGraph = { MiniGraph(recentSamples.zipWithNext().mapIndexed { i, (a,b) -> times[i + 1] to b.cpuPercent(a)?.div(100) }) }),
                        MetricTile("ram", "RAM", "${bytes(current.memoryTotal - current.memoryAvailable)} / ${bytes(current.memoryTotal)}",
                            listOf("Used" to bytes(current.memoryTotal - current.memoryAvailable),
                                "Available" to bytes(current.memoryAvailable),
                                "Allocated" to bytes(current.memoryTotal), "Usage" to "${fmt(100.0 * (current.memoryTotal - current.memoryAvailable) / current.memoryTotal.coerceAtLeast(1))}%"),
                            detailGraph = { MiniGraph(recentSamples.mapIndexed { i, a -> times[i] to
                                a.memoryTotal.takeIf { it > 0 }?.let { 1.0 - a.memoryAvailable.toDouble() / it } }) }),
                        MetricTile("temperature", "Temperature",
                            current.temperatureC?.let { "${fmt(it)} °C" } ?: "Unavailable",
                            listOf("Current · hottest observed sensor" to (current.temperatureC?.let { "${fmt(it)} °C" } ?: "Unavailable"),
                                "Average · observed" to (tempValues.takeIf { it.isNotEmpty() }?.average()?.let { "${fmt(it)} °C" } ?: "Unavailable"),
                                "Peak · observed" to (tempValues.maxOrNull()?.let { "${fmt(it)} °C" } ?: "Unavailable"),
                                "Low · observed" to (tempValues.minOrNull()?.let { "${fmt(it)} °C" } ?: "Unavailable"),
                                "Sensor count" to current.sensors.size.toString()) +
                                (if (sensorDetails.isEmpty()) listOf("Per-device sensors" to "No readable sensors")
                                else sensorDetails),
                            detailGraph = { if (tempValues.size >= 2) TemperatureGraph(temperatures) else Text("Waiting for two sensor readings") }),
                        MetricTile("storage", "Storage", if (current.disks.size == 1) "1 mount" else "${current.disks.size} mounts",
                            current.drives.map { it.name to "${it.model.orEmpty()} · ${bytes(it.size)}" },
                            drives = current.disks.map { disk ->
                                val device = disk.source.substringAfterLast('/')
                                val sensor = current.sensors.filter { it.device != null &&
                                    (device == it.device || device.matches(Regex(Regex.escape(it.device) + "(n[0-9]+)?p?[0-9]+"))) }
                                    .maxOfOrNull { it.temperatureC }
                                DriveUsage("${disk.source} · ${disk.mount}", disk.used, disk.size, sensor)
                            }),
                        MetricTile("network", "Network", rx?.let(::rateBytes) ?: if (current.network.isEmpty()) "Unavailable" else "Collecting…",
                            listOf("Receive" to (rx?.let(::rateBytes) ?: "Unavailable"),
                                "Transmit" to (tx?.let(::rateBytes) ?: "Unavailable")) +
                                current.network.map { it.name to "↓ ${bytes(it.received)}  ↑ ${bytes(it.sent)}" }),
                    )
                    item { MetricTileGrid(tiles, settings.tileSizes, editingTiles, repository, settings.order,
                        onResize = { id, size -> scope.launch { repository.setTileSize(id, size) } }) }
                }
                LinuxTab.STORAGE -> {
                    items(current.drives) { drive -> LinuxCard {
                        Text("${drive.name}  ·  ${drive.model ?: "Drive"}", style = MaterialTheme.typography.titleMedium)
                        Text("${bytes(drive.size)}  ·  ${drive.transport ?: "unknown bus"}  ·  ${when (drive.rotational) { false -> "SSD / flash"; true -> "rotational"; null -> "type unknown" }}")
                    } }
                    items(current.disks) { disk ->
                        LinuxMetric("${disk.source}  ·  ${disk.mount}", "${bytes(disk.used)} / ${bytes(disk.size)}",
                            if (disk.size > 0) disk.used.toDouble() / disk.size else null)
                    }
                }
                LinuxTab.PROCESSES -> {
                    item { Row(Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProcessView.entries.filter { !windows || it == ProcessView.PROCESSES }.forEach { choice -> FilterChip(selected = processView == choice,
                            onClick = { processView = choice }, label = { Text(choice.name.lowercase()
                                .replaceFirstChar { it.uppercase() }) }) }
                    } }
                    when (processView) {
                    ProcessView.PROCESSES -> {
                        item { Row(Modifier.fillMaxWidth().animateContentSize()) {
                            if (searchOpen) OutlinedTextField(processQuery, onValueChange = { processQuery = it },
                                label = { Text("Find process") }, modifier = Modifier.weight(1f), singleLine = true)
                            TextButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) processQuery = "" }) {
                                Text(if (searchOpen) "Close" else "Search")
                            }
                        } }
                        items(current.processes.filter { processQuery.isBlank() ||
                            it.name.contains(processQuery, ignoreCase = true) || it.pid.toString().contains(processQuery) }) { process ->
                            LinuxCard {
                                Text("${process.name}  #${process.pid}", fontWeight = FontWeight.SemiBold)
                                Text("CPU ${fmt(process.cpu)}%   RAM ${fmt(process.memory)}%")
                            }
                        }
                    }
                    ProcessView.DOCKER -> {
                    if (current.containers.isEmpty()) item { LinuxCard {
                        Text(current.dockerError ?: "No running Docker containers.")
                    } }
                    items(current.containers) { container -> LinuxCard {
                        Text(container.name, style = MaterialTheme.typography.titleMedium)
                        Text("${container.image}  ·  ${container.status}")
                        if (container.ports.isNotBlank()) Text(container.ports)
                        if (!container.cpu.isNullOrBlank() || !container.memory.isNullOrBlank())
                            Text("CPU ${container.cpu ?: "—"}   RAM ${container.memory ?: "—"}")
                    } }
                    }
                    ProcessView.TERMINAL -> item { LinuxCard {
                        Text("Read-only system console", style = MaterialTheme.typography.titleMedium)
                        Text("$ hostname\n${current.hostname}\n$ uname -r\n${current.kernel}\n$ uptime\n${current.uptimeSeconds / 3600} hours\n$ docker ps\n${current.containers.size} running",
                            fontFamily = FontFamily.Monospace)
                        Text("Live values are gathered through pinned SSH. This view does not execute typed commands.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                    }
                }
                LinuxTab.APPS -> {
                    if (windows) {
                        item { Text("Taskbar · ${current.hostname}", style = MaterialTheme.typography.titleLarge) }
                        if (current.gaming?.apps.isNullOrEmpty()) item { LinuxCard {
                            Text(if (current.gaming?.desktop == true) "No supported taskbar apps found."
                                else "Run WindowsMetrics.ps1 -Publish in the signed-in Windows 11 desktop to show taskbar apps.")
                        } }
                        launchStatus?.let { item { Text(it) } }
                        items(current.gaming?.apps.orEmpty(), key = { it.id }) { app ->
                            LinuxCard {
                                TextButton(enabled = opening == null && error == null, onClick = {
                                    opening = app.id
                                    launchStatus = null
                                    scope.launch {
                                        try {
                                            ssh.openApp(config, store.secretFor(config).orEmpty(), app.id)
                                            launchStatus = "Sent ${app.name} to ${current.hostname}"
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (failure: Exception) { launchStatus = failure.message ?: "Launch failed" }
                                        finally { opening = null }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(app.name, modifier = Modifier.weight(1f))
                                    Text(if (opening == app.id) "Opening…" else "Open on PC ↗")
                                }
                            }
                        }
                    } else {
                    item { Text("Running Docker apps", style = MaterialTheme.typography.titleLarge) }
                    if (current.containers.isEmpty()) item { LinuxCard {
                        Text(current.dockerError ?: "No running containers found.")
                    } }
                    items(current.containers) { container -> LinuxCard {
                        Text(container.name, style = MaterialTheme.typography.titleMedium)
                        Text(container.image)
                        val url = container.webUrl(config.localAddress)
                        if (url == null) Text("No published web port; cannot open from this device.")
                        else TextButton(onClick = { uriHandler.openUri(url) }) { Text("Open $url") }
                    } }
                    }
                }
            }
        }
        FloatingDock(LinuxTab.entries, tab, vertical = landscape,
            label = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
            icon = { LinuxDockGlyph(it, it == tab) }, onSelect = { tab = it },
            modifier = Modifier.align(if (landscape) Alignment.CenterStart else Alignment.BottomCenter)
                .padding(8.dp))
        if (showSettings) Surface(Modifier.fillMaxSize().wipe("settings"), color = MaterialTheme.colorScheme.background) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    TextButton(onClick = { showSettings = false }) { Text("Done") }
                } }
                item { SettingsCard("${config.kind.label} connection", config.displayName) {
                    TextButton(onClick = { showSettings = false; onEdit() }) { Text("Edit connection") }
                } }
                item { SharedSettings(settings, repository, effectsTier) }
            }
        }
        BackHandler(showPower) { if (!powerBusy) showPower = false }
        if (showPower) {
            Surface(Modifier.fillMaxSize().wipe("shutdown"), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Power off ${sample?.hostname ?: config.displayName}?",
                        style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(18.dp))
                    Text("Hold for 3 seconds. The SSH connection will end when the server powers off.")
                    Spacer(Modifier.height(28.dp))
                    if (powerMessage == null) LinuxHoldPowerButton(!powerBusy) {
                        powerBusy = true
                        scope.launch {
                            powerMessage = try {
                                ssh.shutdown(config.localAddress, config.username,
                                    store.secretFor(config).orEmpty(), config.sshFingerprint)
                                "Shutdown request sent. The server may disconnect now."
                            } catch (failure: Exception) {
                                failure.message ?: "Shutdown could not be sent."
                            }
                            powerBusy = false
                        }
                    }
                    if (powerBusy) LinearProgressIndicator(Modifier.width(220.dp))
                    powerMessage?.let { Text(it, modifier = Modifier.padding(top = 18.dp)) }
                    Spacer(Modifier.height(18.dp))
                    TextButton(onClick = { if (!powerBusy) showPower = false }, enabled = !powerBusy) {
                        Text(if (powerMessage == null) "Cancel" else "Close")
                    }
                }
            }
        }
    } }
}

@Composable private fun LinuxDockGlyph(tab: LinuxTab, selected: Boolean) {
    val ink = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(25.dp)) {
            val u = size.width / 24f
            val stroke = 2.2f * u
            when (tab) {
                LinuxTab.OVERVIEW -> for (x in listOf(2f, 13f)) for (y in listOf(2f, 13f))
                    drawRoundRect(ink, Offset(x * u, y * u), Size(9 * u, 9 * u),
                        androidx.compose.ui.geometry.CornerRadius(2 * u))
                LinuxTab.STORAGE -> {
                    for (y in listOf(3f, 13f)) {
                        drawRoundRect(ink, Offset(2 * u, y * u), Size(20 * u, 8 * u),
                            androidx.compose.ui.geometry.CornerRadius(2 * u), style = Stroke(stroke))
                        drawCircle(ink, 1.2f * u, Offset(6 * u, (y + 4) * u))
                    }
                }
                LinuxTab.PROCESSES -> {
                    for (y in listOf(5f, 11f, 17f)) {
                        drawCircle(ink, 1.5f * u, Offset(4 * u, y * u))
                        drawLine(ink, Offset(8 * u, y * u), Offset(22 * u, y * u), stroke)
                    }
                }
                LinuxTab.APPS -> for (x in listOf(2f, 13f)) for (y in listOf(2f, 13f))
                    drawRoundRect(ink, Offset(x * u, y * u), Size(9 * u, 9 * u),
                        androidx.compose.ui.geometry.CornerRadius(2 * u), style = Stroke(stroke))
            }
    }
}

@Composable private fun LinuxPowerIcon(onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.error
    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        RoundedCornerShape(16.dp)).semantics { contentDescription = "Power off server" }
        .cleanTap(onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(25.dp)) {
            drawArc(ink, 135f, 270f, false, style = Stroke(2.5.dp.toPx()))
            drawLine(ink, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.53f),
                2.5.dp.toPx())
        }
    }
}

@Composable private fun LinuxSettingsIcon(onClick: () -> Unit) {
    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        RoundedCornerShape(16.dp)).semantics { contentDescription = "Settings" }
        .cleanTap(onClick), contentAlignment = Alignment.Center) {
        Text("⚙", style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable private fun LinuxHoldPowerButton(enabled: Boolean, onConfirmed: () -> Unit) {
    var fill by remember { mutableStateOf(0f) }
    Box(Modifier.background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(22.dp))
        .semantics { contentDescription = "Hold for 3 seconds to power off server" }
        .pointerInput(enabled) {
            detectTapGestures(onPress = {
                if (enabled) coroutineScope {
                    val job = launch {
                        val start = SystemClock.elapsedRealtime()
                        while (SystemClock.elapsedRealtime() - start < 3000L) {
                            fill = (SystemClock.elapsedRealtime() - start) / 3000f
                            delay(25)
                        }
                        onConfirmed()
                    }
                    tryAwaitRelease()
                    job.cancel()
                    fill = 0f
                }
            })
        }.padding(horizontal = 26.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Hold to power off", color = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { fill }, modifier = Modifier.width(190.dp))
        }
    }
}

@Composable private fun TemperatureGraph(samples: List<Double?>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().padding(vertical = 12.dp).then(Modifier.height(140.dp))) {
        val valid = samples.filterNotNull()
        if (valid.size < 2) return@Canvas
        val low = (valid.minOrNull() ?: 0.0) - 2.0
        val span = ((valid.maxOrNull() ?: 1.0) - low + 2.0).coerceAtLeast(4.0)
        val path = Path()
        var drawing = false
        samples.forEachIndexed { index, value ->
            if (value == null) { drawing = false; return@forEachIndexed }
            val x = size.width * index / (samples.size - 1).coerceAtLeast(1)
            val y = size.height * (1f - ((value - low) / span).toFloat())
            if (!drawing) path.moveTo(x, y) else path.lineTo(x, y)
            drawing = true
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
    }
}

@Composable private fun LinuxMetric(label: String, value: String, fraction: Double?) {
    val duration = LocalMotionPolicy.current.durationMs
    LinuxCard {
        Text(label, style = MaterialTheme.typography.titleMedium)
        AnimatedContent(value, transitionSpec = {
            (androidx.compose.animation.fadeIn(tween(duration)) + slideInVertically(tween(duration)) { it / 3 }) togetherWith
                (androidx.compose.animation.fadeOut(tween(duration)) + slideOutVertically(tween(duration)) { -it / 3 })
        }, label = "metric") { Text(it, style = MaterialTheme.typography.headlineSmall) }
        fraction?.let { LinearProgressIndicator(progress = { it.coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth()) }
    }
}

@Composable private fun LinuxCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(modifier = Modifier.glass(RoundedCornerShape(24.dp)), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (LocalGlassEnabled.current) 0.5f else 0.68f)),
        border = if (LocalGlassEnabled.current) BorderStroke(1.dp,
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)) else null) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

private fun gamingTiles(current: LinuxSample, history: List<LinuxSample>, times: List<Long>): List<MetricTile> {
    val gaming = current.gaming ?: return emptyList()
    fun com.proxdash.data.Reading?.display() = this?.let { "${fmt(it.value)} ${it.unit}" } ?: "—"
    val fps = history.mapNotNull { it.gaming?.fps }
    val power = gaming.watts
    val gpu = gaming.find("GPU usage", "GPU1 usage")
    val sensors = gaming.readings.map { it.name to it.display() }
    return listOf(
        MetricTile("fps", "Frame rate", gaming.fps?.let { "${fmt(it)} FPS" } ?: "—",
            listOf("Frame time" to gaming.find("Frametime", "Frame time").display(),
                "Average" to (fps.takeIf { it.isNotEmpty() }?.let { "${fmt(it.average())} FPS" } ?: "Enable Afterburner and RTSS")),
            detailGraph = { MiniGraph(history.mapIndexed { i, sample -> times[i] to sample.gaming?.fps?.div(1000) }) }),
        MetricTile("gpu", "GPU", gpu.display(), listOf(
            "VRAM" to gaming.find("Memory usage", "GPU memory usage").display(),
            "Core clock" to gaming.find("Core clock", "GPU clock").display(),
            "Memory clock" to gaming.find("Memory clock").display(),
            "Fan" to gaming.find("Fan speed", "Fan tachometer").display())),
        MetricTile("watts", "Power", power.firstOrNull().display(),
            power.map { it.name to it.display() }.ifEmpty { listOf("Power" to "No wattage sensor available") }),
        MetricTile("sensors", "Afterburner", if (sensors.isEmpty()) "Offline" else "${sensors.size} sensors",
            sensors.ifEmpty { listOf("Monitoring" to "Run WindowsMetrics.ps1 -Publish in your desktop session.") })
    )
}

private fun fmt(value: Double) = String.format(Locale.US, "%.1f", value)
private fun rateBytes(value: Double): String = when {
    value >= 1_048_576 -> "${fmt(value / 1_048_576)} MiB/s"
    value >= 1_024 -> "${fmt(value / 1_024)} KiB/s"
    else -> "${fmt(value)} B/s"
}
private fun bytes(value: Long): String {
    val gib = value / 1_073_741_824.0
    return if (gib >= 1) "${fmt(gib)} GiB" else "${fmt(value / 1_048_576.0)} MiB"
}
