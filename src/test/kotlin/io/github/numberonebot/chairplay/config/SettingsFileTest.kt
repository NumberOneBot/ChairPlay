package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.ui.BuildInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class SettingsFileTest {
    private val dir: Path = Files.createTempDirectory("chairplay-settings")
    private val file: Path = dir.resolve("settings.properties")

    private fun plain(): Map<String, String> = readPlain(file, "delete it")

    // An older file wrote every default plainly; its first start with this version keeps its own values and turns
    // the defaults into comments, with no conversion code (owner, 2026-11-30).
    @Test
    fun `an old file keeps its values and comments its defaults`() {
        val lines = SETTINGS_TEMPLATE.defaults + mapOf("wifi.ssid" to "Garage", "altscreen.enabled" to "true")
        Files.writeString(file, lines.entries.joinToString("") { (key, value) -> "$key=$value\r\n" })

        val effective = startSettings(file, SETTINGS_TEMPLATE, "delete it")

        assertEquals(mapOf("wifi.ssid" to "Garage", "altscreen.enabled" to "true"), plain())
        assertEquals(SETTINGS_TEMPLATE.defaults.keys, effective.stringPropertyNames().intersect(SETTINGS_TEMPLATE.defaults.keys))
        assertEquals("1280", effective.getProperty("display.width"))
    }

    // One source of defaults: a commented log.level is the template's, a release build's warnings.
    @Test
    fun `a release build's log level is the template's`() {
        val effective = startSettings(file, SETTINGS_TEMPLATE, "delete it")

        assertEquals(defaultLogLevel(BuildInfo.load().version), effective.getProperty("log.level"))
    }

    // The page saving a setting back to its default: the line is a comment again, and the value still reads.
    @Test
    fun `saving a setting back to its default comments it and reads it back`() {
        val settings = SettingsFile(file)

        settings.write(mapOf("gps.units" to "imperial"))
        assertEquals("imperial", plain()["gps.units"])
        settings.write(mapOf("gps.units" to "metric"))

        assertEquals(null, plain()["gps.units"])
        assertEquals("metric", settings.read()["gps.units"])
    }

    // A file saved in an ANSI editor reads its odd bytes as U+FFFD, as loadProperties does, and never stops the start.
    @Test
    fun `a file that is not UTF-8 still starts`() {
        Files.write(file, "wifi.ssid=Гараж\n".toByteArray(charset("windows-1251")))

        val effective = startSettings(file, SETTINGS_TEMPLATE, "delete it")

        assertTrue(effective.getProperty("wifi.ssid").isNotEmpty())
    }

    @Test
    fun `a start writes nothing when the file is current`() {
        startSettings(file, SETTINGS_TEMPLATE, "delete it")
        val written = Files.getLastModifiedTime(file)
        Thread.sleep(20)

        startSettings(file, SETTINGS_TEMPLATE, "delete it")

        assertEquals(written, Files.getLastModifiedTime(file))
    }

    // Properties reads a backslash as an escape and drops leading spaces: what is written must read back the same.
    @Test
    fun `values read back exactly as given`() {
        val settings = SettingsFile(file)
        for (value in listOf("C:\\Users\\dark", "  leading spaces", "pa=ss:wo#rd!", "Гараж", "trailing \\", "tab\there")) {
            settings.write(mapOf("wifi.passphrase" to value))
            assertEquals(value, settings.read()["wifi.passphrase"])
        }
    }

    @Test
    fun `a line break in a value is refused`() {
        assertThrows(IllegalArgumentException::class.java) { SettingsFile(file).write(mapOf("wifi.ssid" to "a\nb=c")) }
    }

    @Test
    fun `a save leaves no temporary file behind`() {
        SettingsFile(file).write(mapOf("wifi.ssid" to "Home"))

        assertEquals(mapOf("wifi.ssid" to "Home"), plain())
        assertTrue("a temporary file was left behind", Files.list(dir).use { it.count() } == 1L)
    }
}
