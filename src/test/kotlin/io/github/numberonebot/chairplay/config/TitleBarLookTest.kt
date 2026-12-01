package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.platform.TitleBarLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The main window's title bar follows the settings page's look: light where the page is (owner, 2026-12-02). */
class TitleBarLookTest {
    @Test
    fun `Classic's white tint gives a light title bar, every other tint a dark one`() {
        assertEquals(false, titleBarLook(mapOf("ui.skin" to "classic", "ui.tint" to "white")).followsSystem)
        assertNotNull(titleBarLook(mapOf("ui.tint" to "white")).ground)
        for (tint in listOf("black", "graphite", "slate", "teal", "dracula", "")) {
            assertEquals(tint, TitleBarLook.DARK, titleBarLook(mapOf("ui.skin" to "classic", "ui.tint" to tint)))
        }
    }

    @Test
    fun `Fluent's theme decides, whatever the tint, and system follows Windows`() {
        val fluent = mapOf("ui.skin" to "fluent", "ui.tint" to "white")
        assertEquals(TitleBarLook.DARK, titleBarLook(fluent + ("ui.theme" to "dark")))
        val light = titleBarLook(fluent + ("ui.theme" to "light"))
        assertNotNull(light.ground)
        assertEquals(false, light.followsSystem)
        val system = titleBarLook(mapOf("ui.skin" to "fluent", "ui.tint" to "black"))
        assertEquals(light.ground, system.ground)
        assertEquals(true, system.followsSystem)
        assertNull(TitleBarLook.DARK.ground)
    }
}
