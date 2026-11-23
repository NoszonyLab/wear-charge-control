package dev.jmc.chargecontrol.backend

import org.junit.Assert.assertEquals
import org.junit.Test

class ChargeLimitsTest {
    @Test
    fun `nearest snaps to the four values`() {
        assertEquals(listOf(80, 85, 90, 95), ChargeLimits.VALUES)
        assertEquals(80, ChargeLimits.nearest(0))
        assertEquals(80, ChargeLimits.nearest(82))
        assertEquals(85, ChargeLimits.nearest(83))
        assertEquals(90, ChargeLimits.nearest(88))
        assertEquals(95, ChargeLimits.nearest(200))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `config rejects a limit outside the four values`() {
        ChargeConfig(true, 87)
    }
}
