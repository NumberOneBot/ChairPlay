package io.github.numberonebot.chairplay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

// The Input page's profiles through the controls' API: listed with the one in force; chosen, copied, renamed, and
// deleted as saves of their own keys (owner, 2026-12-11).
class UiProfilesTest : UiControllerFixture() {
    @Test
    fun `the controls name the profiles and the one in force`() {
        Files.writeString(dir.resolve("input.ETS2.properties"), "")
        val ui = controller(bindings = keyboard())

        val controls = ui.controls()!!

        assertEquals(listOf("Default", "ETS2"), controls["profiles"])
        assertEquals("Default", controls["profile"])
        assertEquals(false, controls["held"])
    }

    @Test
    fun `a profile is chosen, copied, renamed, and deleted through the controls' saves`() {
        val ui = controller(bindings = keyboard())

        assertTrue(ui.saveControls(mapOf("profile.copy" to "Default")).errors.isEmpty())
        assertEquals("Default_2", ui.controls()!!["profile"])
        assertTrue(ui.saveControls(mapOf("profile.rename" to "Default_2", "profile.to" to "Trucks")).errors.isEmpty())
        assertEquals("Trucks", ui.controls()!!["profile"])
        assertEquals(setOf("input.profile"), ui.saveControls(mapOf("profile.rename" to "Trucks", "profile.to" to "Default")).errors.keys)
        assertTrue(ui.saveControls(mapOf("input.profile" to "Default")).errors.isEmpty())
        assertEquals("Default", ui.controls()!!["profile"])
        assertTrue(ui.saveControls(mapOf("profile.delete" to "Trucks")).errors.isEmpty())
        assertEquals(listOf("Default"), ui.controls()!!["profiles"])
    }
}
