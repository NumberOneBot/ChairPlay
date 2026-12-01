package io.github.numberonebot.chairplay.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ui.skin, ui.theme and ui.accent: the look the Application page chooses (owner, 2026-12-01). */
class SkinSettingsTest {
    private fun accepted(key: String, value: String) = EditableSettings.validate(mapOf(key to value), emptyMap()).isEmpty()

    @Test
    fun `the skin is classic or fluent and applies at once`() {
        for (skin in listOf("classic", "fluent")) assertTrue(skin, accepted("ui.skin", skin))
        assertTrue(!accepted("ui.skin", "aqua"))
        assertEquals(Applies.NOW, EditableSettings.applies("ui.skin"))
    }

    @Test
    fun `fluent's theme is system, light or dark and applies at once`() {
        for (theme in listOf("system", "light", "dark")) assertTrue(theme, accepted("ui.theme", theme))
        assertTrue(!accepted("ui.theme", "slate"))
        assertEquals(Applies.NOW, EditableSettings.applies("ui.theme"))
    }

    // The HUD and the gauges take the accent as they start (Main.kt), so a new one waits for a restart.
    @Test
    fun `the accent is a colour written #rrggbb and applies after restart`() {
        for (accent in listOf("#ff9f0a", "#52C4FF")) assertTrue(accent, accepted("ui.accent", accent))
        for (bad in listOf("blue", "#0a84f", "0a84ff", "#ff9f0a0")) assertTrue(bad, !accepted("ui.accent", bad))
        assertEquals(Applies.RESTART, EditableSettings.applies("ui.accent"))
    }

    @Test
    fun `a skin or theme typed by hand falls back to classic and system`() {
        assertEquals("fluent", skinOf(" Fluent "))
        assertEquals("classic", skinOf("aqua"))
        assertEquals("classic", skinOf(null))
        assertEquals("dark", themeOf("DARK"))
        assertEquals("system", themeOf("slate"))
        assertEquals("system", themeOf(null))
    }
}
