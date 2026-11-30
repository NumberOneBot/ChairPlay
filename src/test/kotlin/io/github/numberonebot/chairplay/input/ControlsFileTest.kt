package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path

class ControlsFileTest {
    private val dir: Path = Files.createTempDirectory("chairplay-controls-file")
    private val path: Path = dir.resolve(ControlsConfig.FILE)

    /** The file as the first start writes it, unless [text] is given. */
    private fun file(text: String? = null): ControlsFile {
        if (text == null) ControlsConfig.load(dir) else Files.writeString(path, text)
        return ControlsFile(dir)
    }

    private fun saved(result: ControlsSave) = result as? ControlsSave.Saved ?: error("refused: ${(result as ControlsSave.Refused).message}")

    @Test
    fun `a change edits its own line and leaves the comments and the rest alone`() {
        val controls = file()
        val before = Files.readString(path)

        val result = saved(controls.save(mapOf("key.home" to "Home, F6")))

        val after = Files.readString(path)
        assertEquals(before.replace("#key.home=Home\n", "key.home=Home, F6\n"), after)
        assertEquals(ControlAction.HOME, result.config.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        assertEquals(mapOf("key.home" to "Home, F6"), result.changes)
    }

    // Saving an action back to its defaults takes its line out of the user's: it is a comment again.
    @Test
    fun `saving an action back to its defaults comments its line`() {
        val controls = file()

        saved(controls.save(mapOf("key.siri" to "F6")))
        saved(controls.save(mapOf("key.siri" to "S")))

        assertTrue("\n#key.siri=S\n" in Files.readString(path))
        assertTrue(Regex("(?m)^key\\.siri=").find(Files.readString(path)) == null)
    }

    private fun plain(): Map<String, String> =
        java.util.Properties().apply { Files.newBufferedReader(path).use(::load) }.let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } }

    // A key bound elsewhere moves at once. An action the user never changed stays unchanged, so later defaults still
    // reach it; it just gives the key up (owner, 2026-11-29).
    @Test
    fun `taking a key from an unwritten action leaves it unwritten`() {
        val controls = file()

        val result = saved(controls.save(mapOf("key.home" to "F3")))

        assertEquals(mapOf("key.home" to "F3"), plain())
        assertEquals(ControlAction.HOME, result.config.bindings[KeyBinding(GLFW_KEY_F3, 0)])
        assertEquals(emptyList<String>(), result.config.keys(ControlAction.CALL_ANSWER))
    }

    // An action the user wrote loses the key in the same write, as before.
    @Test
    fun `taking a key from a written action rewrites it`() {
        val controls = file("key.home=Home, F6, F7\n")

        saved(controls.save(mapOf("key.siri" to "F6")))

        assertEquals(mapOf("key.home" to "Home, F7", "key.siri" to "F6"), plain())
    }

    @Test
    fun `an action keeps its other keys when one is taken`() {
        val controls = file()

        val result = saved(controls.save(mapOf("key.siri" to "Space")))

        assertEquals(mapOf("key.siri" to "Space"), result.changes)
        assertEquals(listOf("Enter", "Pad A"), result.config.keys(ControlAction.SELECT))
    }

    @Test
    fun `a save keeps the user's own lines and turns written defaults into comments`() {
        val controls = file("# mine\nkey.home=Home, F6\nkey.back=Escape, Backspace, Pad B\n")

        saved(controls.save(mapOf("key.siri" to "S, F2")))

        val plain = java.util.Properties().apply { Files.newBufferedReader(path).use(::load) }
        assertEquals(mapOf("key.home" to "Home, F6", "key.siri" to "S, F2"), plain.stringPropertyNames().associateWith { plain.getProperty(it) })
    }

    @Test
    fun `a change the start would refuse is refused, and the file stays`() {
        val controls = file()
        val before = Files.readString(path)

        for ((key, value) in listOf("key.home" to "Escape", "key.home" to "Nope", "wheel.action" to "sideways")) {
            val refused = controls.save(mapOf(key to value)) as ControlsSave.Refused
            assertEquals(key, refused.key)
        }
        assertEquals(before, Files.readString(path))
    }

    @Test
    fun `the wheel and the repeat are saved as the others`() {
        val controls = file()

        val result = saved(controls.save(mapOf("wheel.action" to "none", "key.repeat.every" to "5")))

        assertEquals(WheelAction.NONE, result.config.wheel)
        assertEquals(5, result.config.repeatEvery)
    }
}
