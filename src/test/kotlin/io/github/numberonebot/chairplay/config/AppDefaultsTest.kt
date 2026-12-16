package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.input.ControlsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AppDefaultsTest {
    // deploy writes these into the app folder, so the Wi-Fi can be filled in before the first start.
    @Test
    fun `writes the default settings and controls into an empty folder`() {
        val dir = Files.createTempDirectory("chairplay-defaults")

        val written = writeAppDefaults(dir)

        // The car icon comes with the app's image (owner, 2026-12-16), so it is not among them.
        assertEquals(listOf("settings.properties", "input.properties"), written)
        val settings = Files.readString(dir.resolve("settings.properties"))
        for (key in DesktopConfig.SETTING_KEYS) assertTrue("$key missing", Regex("(?m)^#${Regex.escape(key)}=").containsMatchIn(settings))
        assertTrue(Files.readString(dir.resolve(ControlsConfig.FILE)).contains("\n#key.siri=S\n"))
    }

    @Test
    fun `leaves files that are already there`() {
        val dir = Files.createTempDirectory("chairplay-defaults")
        Files.writeString(dir.resolve("settings.properties"), "wifi.ssid=Home\n")
        Files.writeString(dir.resolve(ControlsConfig.FILE), "key.siri = F10\n")

        val written = writeAppDefaults(dir)

        assertEquals(emptyList<String>(), written)
        assertEquals("wifi.ssid=Home\n", Files.readString(dir.resolve("settings.properties")))
        assertEquals("key.siri = F10\n", Files.readString(dir.resolve(ControlsConfig.FILE)))
    }
}
