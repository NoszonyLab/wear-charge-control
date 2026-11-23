package dev.jmc.chargecontrol.backend

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelSysfsBackendTest {
    private class MemoryStore(var config: ChargeConfig = ChargeConfig.DEFAULT) : ConfigStore {
        var saves = 0
        override fun load() = config
        override fun save(config: ChargeConfig) {
            this.config = config
            saves++
        }
    }

    /** A fake device: keeps the two nodes, runs the echo lines of the write script, answers reads. */
    private class FakeKernel(
        var fullCapacity: Int = 100,
        var hyst: Int = 2,
        val capacity: Int = 82,
        val status: String = "Not charging",
        val misc: Long = 16777216,
        val hasNode: Boolean = true,
        val rejectLimit: Boolean = false,
    ) {
        val scripts = mutableListOf<String>()

        fun run(script: String): RootShell.Outcome {
            scripts += script
            Regex("""echo (\d+) > (\S+)""").findAll(script).forEach { m ->
                val value = m.groupValues[1].toInt()
                when (m.groupValues[2]) {
                    KernelSysfsBackend.FULL_CAPACITY_HYST -> hyst = value
                    KernelSysfsBackend.FULL_CAPACITY -> if (!rejectLimit) fullCapacity = value
                }
            }
            val out = buildString {
                if (hasNode) append("full_capacity=$fullCapacity\nhyst=$hyst\n")
                append("capacity=$capacity\nstatus=$status\nmisc=$misc\nplugged=1\n")
            }
            return RootShell.Outcome.Done(0, out, "")
        }
    }

    private fun backend(store: ConfigStore, kernel: FakeKernel) = KernelSysfsBackend(store) { kernel.run(it) }

    @Test
    fun `kernel value for a config`() {
        assertEquals(80, KernelSysfsBackend.kernelLimit(ChargeConfig(true, 80)))
        assertEquals(100, KernelSysfsBackend.kernelLimit(ChargeConfig(false, 80)))
    }

    @Test
    fun `matches needs the limit and hysteresis 5, or no limit when off`() {
        val on = ChargeConfig(true, 85)
        assertTrue(KernelSysfsBackend.matches(on, 85, 5))
        assertFalse(KernelSysfsBackend.matches(on, 85, 2))
        assertFalse(KernelSysfsBackend.matches(on, 100, 5))
        val off = ChargeConfig(false, 85)
        assertTrue(KernelSysfsBackend.matches(off, 100, 2))
        assertTrue(KernelSysfsBackend.matches(off, 0, 2))
        assertFalse(KernelSysfsBackend.matches(off, 85, 5))
    }

    @Test
    fun `read reports the stored setting and whether the kernel has it`() {
        val kernel = FakeKernel(fullCapacity = 100, hyst = 2)
        val state = (runBlocking { backend(MemoryStore(ChargeConfig(true, 80)), kernel).read() } as BackendResult.Ok).value
        assertEquals(ChargeConfig(true, 80), state.config)
        assertFalse(state.applied)
        assertEquals(BatteryInfo(capacity = 82, status = "Not charging", miscEvent = 16777216, plugged = true), state.battery)
        assertFalse(Regex("""echo \d+ >""").containsMatchIn(kernel.scripts.single()))
    }

    @Test
    fun `update writes hysteresis then the limit and stores the setting`() {
        val store = MemoryStore(ChargeConfig(true, 90))
        val kernel = FakeKernel()
        val result = runBlocking { backend(store, kernel).update { it.copy(limit = 80) } }
        val state = (result as BackendResult.Ok).value
        assertTrue(state.applied)
        assertEquals(ChargeConfig(true, 80), store.config)
        assertEquals(80, kernel.fullCapacity)
        assertEquals(5, kernel.hyst)
        val script = kernel.scripts.single()
        assertTrue(script.indexOf("batt_full_capacity_hyst") < script.indexOf("echo 80 > ${KernelSysfsBackend.FULL_CAPACITY}\n"))
    }

    @Test
    fun `switching off writes 100`() {
        val store = MemoryStore(ChargeConfig(true, 80))
        val kernel = FakeKernel(fullCapacity = 80, hyst = 5)
        runBlocking { backend(store, kernel).update { it.copy(enabled = false) } }
        assertEquals(100, kernel.fullCapacity)
        assertEquals(ChargeConfig(false, 80), store.config)
    }

    @Test
    fun `apply writes the stored setting again`() {
        val kernel = FakeKernel(fullCapacity = 100, hyst = 2)
        val result = runBlocking { backend(MemoryStore(ChargeConfig(true, 85)), kernel).apply() }
        assertTrue((result as BackendResult.Ok).value.applied)
        assertEquals(85, kernel.fullCapacity)
    }

    @Test
    fun `a value the kernel refuses is a failure and is not stored`() {
        val store = MemoryStore(ChargeConfig(true, 90))
        val result = runBlocking { backend(store, FakeKernel(rejectLimit = true)).update { it.copy(limit = 80) } }
        assertTrue(result is BackendResult.Failed)
        assertEquals(ChargeConfig(true, 90), store.config)
        assertEquals(0, store.saves)
    }

    @Test
    fun `no node means not installed, no root is reported, nothing stored`() {
        val store = MemoryStore()
        assertEquals(BackendResult.NotInstalled, runBlocking { backend(store, FakeKernel(hasNode = false)).read() })
        val noRoot = KernelSysfsBackend(store) { RootShell.Outcome.NoRoot }
        assertEquals(BackendResult.NoRoot, runBlocking { noRoot.update { it.copy(limit = 80) } })
        assertEquals(0, store.saves)
    }

    @Test
    fun `paused only with the full-capacity bit`() {
        assertTrue(BatteryInfo(80, "Not charging", 0x01000000, true).paused)
        assertTrue(BatteryInfo(80, "Not charging", 0x01000004, true).paused)
        assertFalse(BatteryInfo(80, "Not charging", 0x4, true).paused)
        assertFalse(BatteryInfo(80, "Charging", null, true).paused)
    }

    @Test
    fun `parse ignores junk and empty values`() {
        val state = KernelSysfsBackend.parseProbe("garbage\nfull_capacity=\nhyst=x\ncapacity=\nstatus=\n", ChargeConfig.DEFAULT)!!
        assertFalse(state.applied)
        assertNull(state.battery.capacity)
        assertNull(state.battery.status)
        assertNull(state.battery.miscEvent)
    }
}
