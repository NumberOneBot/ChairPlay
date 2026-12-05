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

    // The accent colours the settings and the controls window only, which recolour at once; the HUD keeps its blue
    // (owner, 2026-12-01).
    @Test
    fun `the accent is a colour written #rrggbb and applies at once`() {
        for (accent in listOf("#ff9f0a", "#52C4FF")) assertTrue(accent, accepted("ui.accent", accent))
        for (bad in listOf("blue", "#0a84f", "0a84ff", "#ff9f0a0")) assertTrue(bad, !accepted("ui.accent", bad))
        assertEquals(Applies.NOW, EditableSettings.applies("ui.accent"))
    }

    @Test
    fun `an accent typed by hand falls back to the palette's blue`() {
        assertEquals("#30d158", accentOf(" #30D158 "))
        assertEquals("#52c4ff", accentOf("blue"))
        assertEquals("#52c4ff", accentOf(null))
    }

    // Fluent is the default since 1.2.3 (owner, 2026-12-05).
    @Test
    fun `a skin or theme typed by hand falls back to fluent and system`() {
        assertEquals("classic", skinOf(" Classic "))
        assertEquals("fluent", skinOf("aqua"))
        assertEquals("fluent", skinOf(null))
        assertEquals("dark", themeOf("DARK"))
        assertEquals("system", themeOf("slate"))
        assertEquals("system", themeOf(null))
    }
}
