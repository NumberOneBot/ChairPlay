package io.github.numberonebot.chairplay.input

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class GlobalControlsConfigTest {
    @Test fun `global mode saves without replacing any existing bindings`() {
        val dir = Files.createTempDirectory("global-controls")
        val file = ControlsFile(dir)
        val before = file.read()
        for (enabled in listOf("true", "false")) {
            val result = file.save(mapOf("global.enabled" to enabled))
            assertTrue(result is ControlsSave.Saved)
            assertEquals(before.bindings, file.read().bindings)
            assertEquals(enabled == "true", file.read().globalEnabled)
        }
    }

    @Test fun `global joysticks start off and save on and off`() {
        val file = ControlsFile(Files.createTempDirectory("global-joysticks"))
        assertFalse(file.read().globalJoysticks)
        for (enabled in listOf("true", "false")) {
            assertTrue(file.save(mapOf("global.joysticks" to enabled)) is ControlsSave.Saved)
            assertEquals(enabled == "true", file.read().globalJoysticks)
        }
        assertTrue(file.save(mapOf("global.joysticks" to "yes")) is ControlsSave.Refused)
    }

    // Owner 2026-12-16: on by default.
    @Test fun `the held profile's screen lock starts on and saves off and on`() {
        val file = ControlsFile(Files.createTempDirectory("held-screen-lock"))
        assertTrue(file.read().screenLock)
        for (enabled in listOf("false", "true")) {
            assertTrue(file.save(mapOf(ControlsConfig.SCREEN_LOCK to enabled)) is ControlsSave.Saved)
            assertEquals(enabled == "true", file.read().screenLock)
        }
        assertTrue(file.save(mapOf(ControlsConfig.SCREEN_LOCK to "yes")) is ControlsSave.Refused)
    }

    @Test fun `invalid global mode is refused without writing the file`() {
        val dir = Files.createTempDirectory("global-controls-invalid")
        val file = ControlsFile(dir)
        file.read()
        val before = Files.readString(dir.resolve(ControlsConfig.FILE))
        assertTrue(file.save(mapOf("global.enabled" to "yes")) is ControlsSave.Refused)
        assertEquals(before, Files.readString(dir.resolve(ControlsConfig.FILE)))
    }
}
