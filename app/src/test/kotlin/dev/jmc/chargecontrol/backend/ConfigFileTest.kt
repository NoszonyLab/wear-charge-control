package dev.jmc.chargecontrol.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigFileTest {
    @Test
    fun `missing file means the module defaults`() {
        assertEquals(ChargeConfig(enabled = true, limit = 90), ConfigFile.parse(null))
        assertEquals(ChargeConfig(enabled = true, limit = 90), ConfigFile.parse(""))
    }

    @Test
    fun `reads enabled and limit`() {
        assertEquals(ChargeConfig(false, 85), ConfigFile.parse("ENABLED=0\nLIMIT=85\n"))
    }

    @Test
    fun `last occurrence wins and whitespace is allowed`() {
        assertEquals(ChargeConfig(true, 95), ConfigFile.parse("LIMIT=80\n  LIMIT = 95  \n"))
    }

    @Test
    fun `values that are not plain numbers count as missing`() {
        assertEquals(ChargeConfig(true, 90), ConfigFile.parse("ENABLED=no\nLIMIT=85%\nLIMIT=-80"))
        assertNull(ConfigFile.rawValue("LIMIT=8 5", "LIMIT"))
    }

    @Test
    fun `enabled is off only for the exact string 0, as in service sh`() {
        assertFalse(ConfigFile.parse("ENABLED=0").enabled)
        assertTrue(ConfigFile.parse("ENABLED=00").enabled)
        assertTrue(ConfigFile.parse("ENABLED=2").enabled)
    }

    @Test
    fun `other limits snap to the nearest of the four`() {
        assertEquals(80, ConfigFile.parse("LIMIT=82").limit)
        assertEquals(85, ConfigFile.parse("LIMIT=83").limit)
        assertEquals(85, ConfigFile.parse("LIMIT=87").limit)
        assertEquals(90, ConfigFile.parse("LIMIT=88").limit)
        assertEquals(95, ConfigFile.parse("LIMIT=93").limit)
    }

    @Test
    fun `out of range limits are clamped like the module does`() {
        assertEquals(80, ConfigFile.parse("LIMIT=50").limit)
        assertEquals(95, ConfigFile.parse("LIMIT=100").limit)
        assertEquals(95, ConfigFile.parse("LIMIT=99999999999999999999").limit)
    }

    @Test
    fun `nearest and next cover the four values`() {
        assertEquals(listOf(80, 85, 90, 95), ChargeLimits.VALUES)
        assertEquals(80, ChargeLimits.nearest(0))
        assertEquals(95, ChargeLimits.nearest(200))
        assertEquals(85, ChargeLimits.next(80))
        assertEquals(80, ChargeLimits.next(95))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `config rejects a limit outside the four values`() {
        ChargeConfig(true, 87)
    }

    @Test
    fun `render writes a new file`() {
        assertEquals("ENABLED=1\nLIMIT=85\n", ConfigFile.render(null, ChargeConfig(true, 85)))
    }

    @Test
    fun `render replaces our keys and keeps other lines`() {
        val old = "# note\nENABLED=1\nLIMIT=90\nLIMIT=95\nFOO=bar\n"
        assertEquals("# note\nFOO=bar\nENABLED=0\nLIMIT=90\n", ConfigFile.render(old, ChargeConfig(false, 90)))
    }

    @Test
    fun `render keeps an explicit resume below the new limit`() {
        assertEquals(
            "ENABLED=1\nLIMIT=90\nRESUME=70\n",
            ConfigFile.render("LIMIT=95\nRESUME=70\n", ChargeConfig(true, 90)),
        )
    }

    @Test
    fun `render drops a resume that would not be below the new limit`() {
        assertEquals("ENABLED=1\nLIMIT=80\n", ConfigFile.render("RESUME=85\n", ChargeConfig(true, 80)))
        assertEquals("ENABLED=1\nLIMIT=80\n", ConfigFile.render("RESUME=80\n", ChargeConfig(true, 80)))
    }

    @Test
    fun `render drops the here-document terminator`() {
        val old = "${ConfigFile.HEREDOC_END}\nX=1\n"
        assertEquals("X=1\nENABLED=1\nLIMIT=90\n", ConfigFile.render(old, ChargeConfig(true, 90)))
    }

    @Test
    fun `render then parse round trips`() {
        for (enabled in listOf(true, false)) for (limit in ChargeLimits.VALUES) {
            val config = ChargeConfig(enabled, limit)
            assertEquals(config, ConfigFile.parse(ConfigFile.render("LIMIT=91\nRESUME=60\n", config)))
        }
    }
}
