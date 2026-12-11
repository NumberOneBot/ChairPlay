package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

// Saves go to the profile in force; the Input page copies, renames, and deletes profiles (owner, 2026-12-11).
class ControlsFileProfilesTest {
    private val dir: Path = Files.createTempDirectory("chairplay-profile-file")
    private var held: String? = null
    private val controls = ControlsFile(dir) { held }

    private fun write(name: String, text: String) = Files.writeString(dir.resolve(name), text)
    private fun plain(name: String): Map<String, String> =
        Properties().apply { Files.newBufferedReader(dir.resolve(name)).use(::load) }.let { p -> p.stringPropertyNames().associateWith(p::getProperty) }
    private fun saved(result: ControlsSave) = result as? ControlsSave.Saved ?: error("refused: ${(result as ControlsSave.Refused).message}")
    private fun refused(result: ControlsSave) = result as? ControlsSave.Refused ?: error("saved")

    @Test
    fun `a binding goes to the chosen profile's file, a setting to input properties`() {
        write("input.properties", "input.profile=ETS2\nkey.siri=F6\n")
        write("input.ETS2.properties", "")

        saved(controls.save(mapOf("key.siri" to "Insert", "wheel.invert" to "true")))

        assertEquals(mapOf("key.siri" to "Insert"), plain("input.ETS2.properties"))
        assertEquals(mapOf("input.profile" to "ETS2", "key.siri" to "F6", "wheel.invert" to "true"), plain("input.properties"))
    }

    @Test
    fun `a binding goes to the profile another app holds`() {
        write("input.ETS2.properties", "")
        held = "ETS2"

        assertEquals("ETS2", saved(controls.save(mapOf("key.siri" to "Insert"))).config.profile)

        assertEquals(mapOf("key.siri" to "Insert"), plain("input.ETS2.properties"))
    }

    @Test
    fun `only a profile that is there can be chosen`() {
        assertEquals(ControlsConfig.PROFILE, refused(controls.save(mapOf("input.profile" to "Nope"))).key)
        write("input.ETS2.properties", "")
        assertEquals("ETS2", saved(controls.save(mapOf("input.profile" to "ets2"))).config.profile)
    }

    @Test
    fun `a copy takes the keys alone, by the next free number, and is chosen`() {
        write("input.properties", "key.siri=F6\nwheel.invert=true\n")

        val copied = saved(controls.copy("Default"))

        assertEquals("Default_2", copied.config.profile)
        assertEquals(mapOf("key.siri" to "F6"), plain("input.Default_2.properties"))
        assertEquals("Default_3", saved(controls.copy("Default_2")).config.profile)
    }

    @Test
    fun `a rename moves the file and the choice, not onto a name in use, nor Default's`() {
        write("input.properties", "input.profile=ETS2\n")
        write("input.ETS2.properties", "key.siri=Insert\n")
        write("input.ATS.properties", "")

        assertEquals(ControlsConfig.PROFILE, refused(controls.rename("ETS2", "ats")).key)
        refused(controls.rename("Default", "Mine"))
        assertEquals("Trucks", saved(controls.rename("ETS2", "Trucks")).config.profile)
        assertEquals(mapOf("key.siri" to "Insert"), plain("input.Trucks.properties"))
        assertEquals("trucks", saved(controls.rename("Trucks", "trucks")).config.profile)
        assertEquals(listOf("Default", "ATS", "trucks"), InputProfiles(dir).names())
    }

    @Test
    fun `a delete takes the choice back to Default, but not while another app holds the profile`() {
        write("input.properties", "input.profile=ETS2\n")
        write("input.ETS2.properties", "")
        held = "ets2"
        refused(controls.delete("ETS2"))
        refused(controls.rename("ETS2", "Other"))
        held = null
        refused(controls.delete("Default"))

        assertEquals("Default", saved(controls.delete("ETS2")).config.profile)

        assertFalse(Files.exists(dir.resolve("input.ETS2.properties")))
        assertTrue(InputProfiles.isDefault(plain("input.properties")["input.profile"] ?: "Default"))
    }
}
