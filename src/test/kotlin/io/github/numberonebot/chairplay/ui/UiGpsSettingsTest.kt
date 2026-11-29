package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.SettingsFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GPS output's own settings: only its coordinator writes them, never a page's settings save (A0 §3). */
class UiGpsSettingsTest : UiControllerFixture() {
    @Test
    fun `a page's save cannot change the GPS method, switch or prepared iPhone`() {
        val saved = mutableListOf<Map<String, String>>()
        val ui = controller(onSaved = { saved += it })

        val result = ui.saveSettings(mapOf("gps.method" to "usb", "gps.enabled" to "true", "gps.usb.device" to "X"))

        assertEquals(setOf("gps.method", "gps.enabled", "gps.usb.device"), result.errors.keys)
        // Not written: the file's own lines have none of them.
        val values = io.github.numberonebot.chairplay.config.readPlain(file, "x")
        assertTrue(values["gps.method"] == null && values["gps.enabled"] == null && values["gps.usb.device"] == null)
        assertEquals(emptyList<Map<String, String>>(), saved)
    }

    @Test
    fun `the coordinator's save writes them and tells the app`() {
        val saved = mutableListOf<Map<String, String>>()
        val ui = controller(onSaved = { saved += it })

        val result = ui.saveGps(mapOf("gps.method" to "usb", "gps.enabled" to "true", "gps.usb.device" to "00008110-000A"))

        assertEquals(emptyMap<String, String>(), result.errors)
        val values = SettingsFile(file).read()
        assertEquals("usb", values["gps.method"])
        assertEquals("true", values["gps.enabled"])
        assertEquals("00008110-000A", values["gps.usb.device"])
        assertEquals(listOf(mapOf("gps.method" to "usb", "gps.enabled" to "true", "gps.usb.device" to "00008110-000A")), saved)
    }

    // D8: a method chosen waits for the next connection, marked as any reconnect setting is.
    @Test
    fun `a method chosen waits for the next connection`() {
        val ui = controller(gpsApplied = { "carplay" })
        ui.saveGps(mapOf("gps.method" to "carplay", "gps.enabled" to "true"))
        ui.connected(SettingsFile(file).read())

        ui.saveGps(mapOf("gps.method" to "usb"))

        assertEquals(listOf("gps.method"), ui.state()["reconnectPending"])
        ui.saveGps(mapOf("gps.method" to "carplay"))
        assertEquals(emptyList<String>(), ui.state()["reconnectPending"])
    }

    // The owner's case: connected with the simulation off, USB turned on by its switch (in force at once), then CarPlay
    // chosen. The coordinator keeps USB in force until the next connection, so the method waits.
    @Test
    fun `a method chosen waits while another is in force, whatever the connection was made with`() {
        val inForce = "usb"
        val ui = controller(gpsApplied = { inForce })
        ui.saveGps(mapOf("gps.method" to "usb", "gps.enabled" to "false"))
        ui.connected(SettingsFile(file).read())
        ui.saveGps(mapOf("gps.enabled" to "true"))

        ui.saveGps(mapOf("gps.method" to "carplay"))

        assertEquals(listOf("gps.method"), ui.state()["reconnectPending"])
    }

    // The coordinator puts the chosen method in force (at once with the switch off, or at a connection): its mark goes.
    @Test
    fun `the method's mark goes once the coordinator puts it in force`() {
        var inForce = "carplay"
        val ui = controller(gpsApplied = { inForce })
        ui.saveGps(mapOf("gps.method" to "carplay", "gps.enabled" to "true"))
        ui.connected(SettingsFile(file).read())
        ui.saveGps(mapOf("gps.method" to "usb"))
        assertEquals(listOf("gps.method"), ui.state()["reconnectPending"])

        inForce = "usb"
        ui.gpsChanged()

        assertEquals(emptyList<String>(), ui.state()["reconnectPending"])
    }

    // D4: the switch waits for a reconnect only where CarPlay identifies with the GPS; USB's acts at once.
    @Test
    fun `the switch waits for a reconnect with CarPlay's method only`() {
        val ui = controller()
        ui.saveGps(mapOf("gps.method" to "carplay", "gps.enabled" to "false"))
        ui.connected(SettingsFile(file).read())
        ui.saveGps(mapOf("gps.enabled" to "true"))
        assertEquals(listOf("gps.enabled"), ui.state()["reconnectPending"])

        ui.saveGps(mapOf("gps.method" to "usb", "gps.enabled" to "false"))
        ui.connected(SettingsFile(file).read())
        ui.saveGps(mapOf("gps.enabled" to "true"))
        assertEquals(emptyList<String>(), ui.state()["reconnectPending"])
    }

    // The switch turned off with a new method chosen: the switch waits (CarPlay identified with the GPS); the method
    // does not, as nothing sends whatever the method.
    @Test
    fun `the switch turned off waits, and a method chosen with it off does not`() {
        var inForce = "carplay"
        val ui = controller(gpsApplied = { inForce })
        ui.saveGps(mapOf("gps.method" to "carplay", "gps.enabled" to "true"))
        ui.connected(SettingsFile(file).read())

        ui.saveGps(mapOf("gps.method" to "usb"))
        ui.saveGps(mapOf("gps.enabled" to "false"))
        inForce = "usb"
        ui.gpsChanged()

        assertEquals(listOf("gps.enabled"), ui.state()["reconnectPending"])
    }

    @Test
    fun `with the simulation off a method chosen needs no reconnect`() {
        var inForce = "carplay"
        val ui = controller(gpsApplied = { inForce })
        ui.saveGps(mapOf("gps.method" to "carplay", "gps.enabled" to "false"))
        ui.connected(SettingsFile(file).read())

        ui.saveGps(mapOf("gps.method" to "usb"))
        inForce = "usb"
        ui.gpsChanged()

        assertEquals(emptyList<String>(), ui.state()["reconnectPending"])
    }

    @Test
    fun `the coordinator's save still refuses a method the app does not know`() {
        val ui = controller()

        assertEquals(setOf("gps.method"), ui.saveGps(mapOf("gps.method" to "bluetooth")).errors.keys)
        assertEquals(setOf("gps.enabled"), ui.saveGps(mapOf("gps.enabled" to "yes")).errors.keys)
    }
}
