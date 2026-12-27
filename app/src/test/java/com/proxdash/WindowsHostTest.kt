package com.proxdash

import com.proxdash.data.WindowsHost
import org.junit.Assert.*
import org.junit.Test

class WindowsHostTest {
    @Test fun requestHeaderAlwaysPrecedesScript() {
        val id = "0123456789abcdef0123456789abcdef"
        assertEquals("\n", String(com.proxdash.data.windowsRequestHeader(null)))
        assertEquals("$id\n", String(com.proxdash.data.windowsRequestHeader(id)))
        assertTrue(runCatching { com.proxdash.data.windowsRequestHeader("$id\n") }.isFailure)
    }

    @Test fun registryIsolationPreservesLegacyApps() {
        assertEquals("registered_apps", com.proxdash.data.registryName("default"))
        assertNotEquals(com.proxdash.data.registryName("a"), com.proxdash.data.registryName("b"))
    }

    private val base = """"hostname":"pc","os":"Windows","uptime":25,"total":10000,"free":2500"""

    @Test fun noHelperDoesNotInventSensors() {
        val sample = WindowsHost.parse("{$base}")
        assertNull(sample.temperatureC)
        assertNull(sample.cpuPercent(null))
        assertNull(sample.gaming?.fps)
        assertEquals(7500L, sample.memoryTotal - sample.memoryAvailable)
        assertFalse(sample.gaming!!.desktop)
    }

    @Test fun sensorAndTaskbarFiltering() {
        val sample = WindowsHost.parse("""{$base,"cpu":13,"desktop":true,
            "apps":[{"id":"0123456789abcdef0123456789abcdef","name":"Game"},{"id":"bad","name":"Other"}],
            "sensors":[{"name":"Framerate","value":140,"unit":"FPS"},
            {"name":"Power","value":170,"unit":"W"},{"name":"GPU temperature","value":65},
            {"name":"CPU temperature","value":3.4028235e38},{"name":"Fan speed","value":0}]}""")
        assertEquals(13.0, sample.cpuPercent(null))
        assertEquals(65.0, sample.temperatureC)
        val gaming = sample.gaming!!
        assertEquals(140.0, gaming.fps)
        assertEquals(170.0, gaming.watts.single().value, 0.001)
        assertEquals(0.0, gaming.find("Fan speed")?.value)
        assertEquals("Game", gaming.apps.single().name)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectInvalidMemory() { WindowsHost.parse("{" + base.replace("2500", "12000") + "}") }
}
