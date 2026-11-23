package dev.jmc.chargecontrol.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleStatusTest {
    @Test
    fun `parses a running status`() {
        assertEquals(
            ModuleStatus(running = true, enabled = true, limit = 90, resume = 85, slate = 1),
            ModuleStatus.parse("enabled=1 limit=90 resume=85 slate=1\n"),
        )
    }

    @Test
    fun `parses a stopped status`() {
        assertEquals(
            ModuleStatus(running = false, enabled = null, limit = null, resume = null, slate = 0),
            ModuleStatus.parse("stopped slate=0"),
        )
    }

    @Test
    fun `blank means no status`() {
        assertNull(ModuleStatus.parse(null))
        assertNull(ModuleStatus.parse("  \n"))
    }
}
