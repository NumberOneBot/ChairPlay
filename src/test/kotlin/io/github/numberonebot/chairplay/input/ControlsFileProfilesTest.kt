package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_Y
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_X
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

// Saves go to the profile in force; the Input page copies, renames, and deletes profiles.
class ControlsFileProfilesTest {
    private val dir: Path = Files.createTempDirectory("chairplay-profile-file")
    private var gameProfile: String? = null
    private val controls = ControlsFile(dir, gameProfile = { gameProfile })

    private fun write(name: String, text: String) = Files.writeString(dir.resolve(name), text)
    private fun plain(name: String): Map<String, String> =
        Properties().apply { Files.newBufferedReader(dir.resolve(name)).use(::load) }
            .let { p -> p.stringPropertyNames().associateWith(p::getProperty) }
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
        gameProfile = "ETS2"

        assertEquals("ETS2", saved(controls.save(mapOf("key.siri" to "Insert"))).config.profile)

        assertEquals(mapOf("key.siri" to "Insert"), plain("input.ETS2.properties"))
    }

    @Test
    fun `a binding goes to the profile the page shows, not the one another app holds`() {
        write("input.ETS2.properties", "key.siri=F6\n")
        write("input.Desk.properties", "")
        gameProfile = "ETS2"

        val result = saved(controls.save(mapOf("key.siri" to "Insert"), shown = "Desk"))

        assertEquals("the held one stays in force", "ETS2", result.config.profile)
        assertEquals(mapOf("key.siri" to "Insert"), plain("input.Desk.properties"))
        assertEquals(mapOf("key.siri" to "F6"), plain("input.ETS2.properties"))
        assertEquals("Desk", controls.read("Desk").profile)
        assertEquals("ETS2", controls.read().profile)
        assertEquals(listOf("ETS2"), controls.held())
        refused(controls.save(mapOf("key.siri" to "F7"), shown = "Gone"))
    }

    @Test
    fun `the page shows another profile only while an app holds one, and a save still goes where the page showed`() {
        write("input.ETS2.properties", "")

        assertEquals("Default", controls.read("ETS2").profile)
        saved(controls.save(mapOf("key.siri" to "Insert"), shown = "ETS2"))

        assertEquals(mapOf("key.siri" to "Insert"), plain("input.ETS2.properties"))
    }

    @Test
    fun `a copy made while another app holds a profile is not chosen`() {
        write("input.properties", "input.profile=Desk\n")
        write("input.Desk.properties", "")
        write("input.ETS2.properties", "")
        gameProfile = "ETS2"

        saved(controls.copy("ETS2"))

        assertTrue(Files.exists(dir.resolve("input.ETS2_2.properties")))
        assertEquals("Desk", plain("input.properties")["input.profile"])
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
        gameProfile = "ets2"
        refused(controls.delete("ETS2"))
        refused(controls.rename("ETS2", "Other"))
        gameProfile = null
        refused(controls.delete("Default"))

        assertEquals("Default", saved(controls.delete("ETS2")).config.profile)

        assertFalse(Files.exists(dir.resolve("input.ETS2.properties")))
        assertTrue(InputProfiles.isDefault(plain("input.properties")["input.profile"] ?: "Default"))
    }

    // With a cursor's profile held over a game's, a save puts both in force again, and neither moves.
    @Test
    fun `a save while a profile is held over another keeps the one under in force, and neither can be renamed or deleted`() {
        write("input.ETS2.properties", "key.siri=Pad Y\n")
        write("input.ETS2 Cursor.properties", "key.cursor=Pad RB\n")
        val file = ControlsFile(dir)
        try {
            GameProfile.select("ETS2", "ETS2 Cursor", dir, {}) {}

            val config = saved(file.save(mapOf("key.cursor.tap" to "Pad X"))).config

            assertEquals(ControlAction.SIRI, config.bindings[PadButton(GLFW_GAMEPAD_BUTTON_Y)])
            assertEquals(ControlAction.CURSOR_TAP, config.bindings[PadButton(GLFW_GAMEPAD_BUTTON_X)])
            assertEquals("ETS2 Cursor", file.read().profile)
            for (name in listOf("ETS2", "ETS2 Cursor")) {
                refused(file.rename(name, "Other"))
                refused(file.delete(name))
            }
        } finally {
            GameProfile.select(null, null, dir, {}) {}
        }
    }
}
