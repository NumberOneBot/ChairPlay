package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.configWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.StandardOpenOption

class SettingsAppliesTest {
    private val told = mutableListOf<String>()

    @Test
    fun `a settings file that cannot be read gives no reading and says why`() {
        val config = configWith()
        Files.writeString(config.dir.resolve("settings.properties"), "display.fps=90\n", StandardOpenOption.APPEND)

        assertNull(config.nowOrNull { told += it })

        assertTrue(told.single(), "display.fps" in told.single())
    }

    @Test
    fun `a readable settings file is read as it is now, with nothing to say`() {
        val config = configWith()
        Files.writeString(config.dir.resolve("settings.properties"), "display.fps=30\n", StandardOpenOption.APPEND)

        assertEquals(30, config.nowOrNull { told += it }?.screen?.fps)

        assertEquals(emptyList<String>(), told)
    }

    // The title's timer and the alerts take the switches from here, so none of them reads the file.
    @Test
    fun `the windows' switches follow a save, and stay as they were when the file cannot be read`() {
        val config = configWith()
        val windows = AppWindows(config.dir, config, "test")
        assertFalse(windows.behavior.titleBattery)
        Files.writeString(config.dir.resolve("settings.properties"), "window.title.battery=true\n", StandardOpenOption.APPEND)
        assertFalse(windows.behavior.titleBattery)

        windows.saved(mapOf("window.title.battery" to "true"), config.now())
        assertTrue(windows.behavior.titleBattery)

        windows.saved(mapOf("window.title.battery" to "false"), null)
        assertTrue(windows.behavior.titleBattery)
    }
}
