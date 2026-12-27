package com.proxdash.data

import org.json.JSONObject

data class Reading(val name: String, val unit: String, val value: Double)
data class TaskbarApp(val id: String, val name: String)
data class Gaming(val cpu: Double?, val readings: List<Reading>, val desktop: Boolean, val apps: List<TaskbarApp>) {
    fun find(vararg labels: String) = labels.firstNotNullOfOrNull { label ->
        readings.firstOrNull { it.name.equals(label, ignoreCase = true) }
    }
    val fps get() = find("Framerate", "FPS", "Frame rate")?.value?.takeIf { it >= 0 }
    val watts get() = readings.filter { it.unit.equals("W", true) }
}

internal fun windowsRequestHeader(appId: String?): ByteArray {
    require(appId == null || appId.matches(Regex("[0-9a-f]{32}")))
    return (appId.orEmpty() + "\n").toByteArray(Charsets.US_ASCII)
}

object WindowsHost {
    fun parse(raw: String): LinuxSample {
        require(raw.trimStart().startsWith("{")) { "No Windows sample. Check PowerShell and CIM access." }
        val root = JSONObject(raw)
        fun rows(key: String): List<JSONObject> {
            val array = root.optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).mapNotNull(array::optJSONObject)
        }
        val total = root.getLong("total")
        val free = root.getLong("free")
        require(total > 0 && free in 0..total && root.getString("hostname").isNotBlank())
        val threads = root.optInt("threads").coerceAtLeast(1)
        val readings = rows("sensors").mapNotNull {
            val name = it.optString("name").trim()
            val value = it.optDouble("value")
            if (name.isBlank() || !value.isFinite() || kotlin.math.abs(value) > 1e30) null
            else Reading(name, it.optString("unit"), value)
        }
        val game = Gaming(root.optDouble("cpu").takeIf { it in 0.0..100.0 }, readings, root.optBoolean("desktop"),
            rows("apps").mapNotNull {
                val id = it.optString("id")
                val name = it.optString("name")
                if (id.matches(Regex("[0-9a-f]{32}")) && name.isNotBlank()) TaskbarApp(id, name) else null
            }.distinctBy { it.id })
        val temps = readings.filter { it.name.contains("temperature", true) && it.value in -100.0..250.0 }
            .map { LinuxSensor(it.name, it.value) }
        val disks = rows("disks").mapNotNull {
            val size = it.optLong("Size", -1)
            val available = it.optLong("FreeSpace", -1)
            if (available !in 0..size) null else LinuxDisk(it.getString("DeviceID"), it.getString("DeviceID"), size, size - available)
        }
        val processes = rows("processes").mapNotNull {
            if (it.isNull("WorkingSetPrivate") || it.isNull("PercentProcessorTime")) null
            else LinuxProcess(it.getInt("IDProcess"), it.getString("Name"),
                it.getDouble("PercentProcessorTime") / threads, it.getDouble("WorkingSetPrivate") * 100 / total)
        }.sortedByDescending { it.cpu }
        return LinuxSample(root.getString("hostname"), root.getString("os"), root.getLong("uptime"),
            0, 0, total, free, temps.maxOfOrNull { it.temperatureC }, disks, processes, emptyList(),
            cpuModel = root.optString("model"), cpuCores = threads, sensors = temps, gaming = game,
            network = rows("net").map { LinuxNetwork(it.getString("Name"), it.getLong("ReceivedBytes"), it.getLong("SentBytes")) })
    }
}
