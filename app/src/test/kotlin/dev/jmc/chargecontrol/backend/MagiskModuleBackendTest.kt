package dev.jmc.chargecontrol.backend

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagiskModuleBackendTest {
    private fun probeOutput(
        config: String?,
        module: String = "",
        status: String = "enabled=1 limit=90 resume=85 slate=0",
    ) = buildString {
        append("@@charge-control:module\n")
        if (module.isNotEmpty()) append("$module\n")
        if (config != null) append("@@charge-control:config\n$config\n\n")
        append("@@charge-control:status\n$status\n")
        append("@@charge-control:battery\ncapacity=84\nstatus=Discharging\nslate=1\nplugged=1\n")
    }

    @Test
    fun `parses the probe`() {
        val (state, text) = MagiskModuleBackend.parseProbe(probeOutput("ENABLED=1\nLIMIT=87"))!!
        assertEquals(ChargeConfig(true, 85), state.config)
        assertTrue(text!!.startsWith("ENABLED=1\nLIMIT=87"))
        assertTrue(state.moduleActive)
        assertEquals(90, state.status?.limit)
        assertEquals(BatteryInfo(capacity = 84, status = "Discharging", slate = 1, plugged = true), state.battery)
        assertTrue(state.battery.paused)
    }

    @Test
    fun `module flags and missing config`() {
        val (state, text) = MagiskModuleBackend.parseProbe(probeOutput(null, module = "disable", status = ""))!!
        assertEquals(ChargeConfig.DEFAULT, state.config)
        assertNull(text)
        assertFalse(state.moduleActive)
        assertNull(state.status)
    }

    @Test
    fun `slate on without a charger is not a pause`() {
        assertFalse(BatteryInfo(capacity = 90, status = "Discharging", slate = 1, plugged = false).paused)
    }

    @Test
    fun `no module section means not installed`() {
        assertNull(MagiskModuleBackend.parseProbe("@@charge-control:status\n"))
        val backend = MagiskModuleBackend { RootShell.Outcome.Done(0, "@@charge-control:status\n", "") }
        assertEquals(BackendResult.NotInstalled, runBlocking { backend.read() })
    }

    @Test
    fun `no root is reported`() {
        val backend = MagiskModuleBackend { RootShell.Outcome.NoRoot }
        assertEquals(BackendResult.NoRoot, runBlocking { backend.read() })
        assertEquals(BackendResult.NoRoot, runBlocking { backend.update { it } })
    }

    @Test
    fun `update writes through a temp file and a rename`() {
        val scripts = mutableListOf<String>()
        val backend = MagiskModuleBackend { script ->
            scripts += script
            if (scripts.size == 1) RootShell.Outcome.Done(0, probeOutput("# keep\nENABLED=1\nLIMIT=90"), "")
            else RootShell.Outcome.Done(0, "@@charge-control:written\n", "")
        }
        val result = runBlocking { backend.update { it.copy(enabled = false) } }
        assertEquals(ChargeConfig(false, 90), (result as BackendResult.Ok).value.config)
        assertEquals(84, result.value.battery.capacity)
        val write = scripts[1]
        val body = write.substringAfter("<<'${ConfigFile.HEREDOC_END}'\n").substringBefore("${ConfigFile.HEREDOC_END}\n")
        assertEquals("# keep\nENABLED=0\nLIMIT=90\n", body)
        assertTrue(write.contains("mv -f \"\$T\" /data/adb/charge-limit/config"))
        assertTrue(write.indexOf("cat > \"\$T\"") < write.indexOf("mv -f"))
    }

    @Test
    fun `failed write is reported`() {
        var calls = 0
        val backend = MagiskModuleBackend {
            if (calls++ == 0) RootShell.Outcome.Done(0, probeOutput(null), "")
            else RootShell.Outcome.Done(1, "", "mv: read-only")
        }
        assertEquals(BackendResult.Failed("mv: read-only"), runBlocking { backend.update { it } })
    }
}
