package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

// A profile is a set of bindings in input.<name>.properties; Default is input.properties' own (owner, 2026-12-11).
class InputProfilesTest {
    private val dir: Path = Files.createTempDirectory("chairplay-profiles")
    private val profiles = InputProfiles(dir)

    private fun make(vararg names: String) = names.forEach { Files.writeString(dir.resolve("input.$it.properties"), "") }

    @Test
    fun `lists Default first, then the profiles' files by name`() {
        make("my wheel", "ETS2", "bad.name")
        Files.writeString(dir.resolve("input.properties"), "")
        Files.writeString(dir.resolve("input.properties.saving"), "")

        assertEquals(listOf("Default", "ETS2", "my wheel"), profiles.names())
        assertTrue(profiles.exists("ets2"))
        assertTrue(profiles.exists("Default"))
        assertFalse(profiles.exists("ATS"))
    }

    @Test
    // Owner 2026-12-13: Latin only, 15 characters, so a name fits a 16-byte telemetry field with its zero.
    fun `a name is 1 to 15 Latin letters, digits, spaces, hyphens and underscores, not Default, not another's`() {
        make("ETS2")
        for (good in listOf("My wheel", "Euro-truck_2", "A", "a".repeat(15))) assertNull(good, profiles.problem(good))
        for (bad in listOf("", "   ", "a".repeat(16), "Евро", "a/b", "a.b", "..", "Default", "default", "ets2")) assertNotNull(bad, profiles.problem(bad))
        assertNull("renaming to itself in another case", profiles.problem("ets2", except = "ETS2"))
    }

    // A copy is numbered, a copy's copy too: ETS2_2's copy is ETS2_3, not ETS2_2_2 (owner, 2026-12-11).
    @Test
    fun `a copy takes the first free number after its base`() {
        make("ETS2", "ETS2_2")
        assertEquals("ETS2_3", profiles.copyName("ETS2"))
        assertEquals("ETS2_3", profiles.copyName("ETS2_2"))
        assertEquals("Default_2", profiles.copyName("Default"))
        assertEquals(15, profiles.copyName("b".repeat(15)).length)
        assertNull(profiles.problem(profiles.copyName("b".repeat(15))))
    }
}
