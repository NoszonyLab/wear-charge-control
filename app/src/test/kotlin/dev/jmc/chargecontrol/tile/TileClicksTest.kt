package dev.jmc.chargecontrol.tile

import dev.jmc.chargecontrol.backend.ChargeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TileClicksTest {
    private val config = ChargeConfig(enabled = true, limit = 90)

    @Test
    fun `toggle flips the cap`() {
        val action = TileClicks.actionFor(TileClicks.toggleId("a1"), lastHandled = null)!!
        assertEquals(ChargeConfig(false, 90), action(config))
    }

    @Test
    fun `limit ids set one of the four limits`() {
        val action = TileClicks.actionFor(TileClicks.limitId(85, "a1"), lastHandled = null)!!
        assertEquals(ChargeConfig(true, 85), action(config))
        assertNull(TileClicks.actionFor(TileClicks.limitId(87, "a1"), lastHandled = null))
    }

    @Test
    fun `a repeated id is ignored`() {
        val id = TileClicks.toggleId("a1")
        assertNull(TileClicks.actionFor(id, lastHandled = id))
    }

    @Test
    fun `empty, unstamped and unknown ids are ignored`() {
        assertNull(TileClicks.actionFor("", lastHandled = null))
        assertNull(TileClicks.actionFor("toggle", lastHandled = null))
        assertNull(TileClicks.actionFor("open@a1", lastHandled = null))
    }

    @Test
    fun `nonces differ between renderings`() {
        assertNotEquals(TileClicks.newNonce(1_000), TileClicks.newNonce(1_001))
    }
}
