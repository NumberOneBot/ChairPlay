package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import io.github.numberonebot.chairplay.phone.MediaKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

class ControlsConfigTest {
    private fun dirWith(vararg lines: String): Path = Files.createTempDirectory("chairplay-controls").also {
        if (lines.isNotEmpty()) Files.writeString(it.resolve(ControlsConfig.FILE), lines.joinToString("") { line -> "$line\n" })
    }

    private fun plainOf(dir: Path): Map<String, String> = Properties().apply {
        Files.newBufferedReader(dir.resolve(ControlsConfig.FILE)).use(::load)
    }.let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } }

    // The first start writes every action commented at its default, so the file still lists them (owner, 2026-11-29).
    @Test
    fun `a missing file is written with every action commented at its default`() {
        val dir = dirWith()

        val loaded = ControlsConfig.load(dir)

        val text = Files.readString(dir.resolve(ControlsConfig.FILE))
        for (action in ControlAction.entries.filter { !it.game }) assertTrue("${action.key} missing", "\n#${action.key}=" in text)
        assertEquals(emptyMap<String, String>(), plainOf(dir))
        assertEquals(ControlsConfig.DEFAULT.bindings, loaded.bindings)
        assertEquals(ControlsConfig.DEFAULT.bindings, ControlsConfig.load(dir).bindings)
        assertEquals(ControlAction.KNOB_PREVIOUS, loaded.bindings[KeyBinding(GLFW_KEY_TAB, GLFW_MOD_SHIFT)])
    }

    // The bindings moved to input.properties: an older controls.properties is not read, nor touched (owner, 2026-11-30).
    @Test
    fun `the bindings file is input properties and an old controls file is not read`() {
        val dir = dirWith()
        Files.writeString(dir.resolve("controls.properties"), "key.siri=F6\n")

        val loaded = ControlsConfig.load(dir)

        assertEquals("input.properties", ControlsConfig.FILE)
        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_S, 0)])
        assertNull(loaded.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        assertTrue(Files.exists(dir.resolve("input.properties")))
        assertEquals("key.siri=F6\n", Files.readString(dir.resolve("controls.properties")))
    }

    // The user's line always wins: an action he never changed gives up a default key he bound elsewhere, so a
    // changed default can never stop the start (owner, 2026-11-29).
    @Test
    fun `a default gives up a key the file binds elsewhere`() {
        val loaded = ControlsConfig.load(dirWith("key.siri = Home"))

        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_HOME, 0)])
        assertEquals(emptyList<String>(), loaded.keys(ControlAction.HOME))
    }

    // A start writes the file anew when it is stale: a written default becomes a comment, a change stays.
    @Test
    fun `the start rewrites a stale file`() {
        val dir = dirWith("key.siri=S", "key.home=Home, F2")

        ControlsConfig.load(dir)

        assertEquals(mapOf("key.home" to "Home, F2"), plainOf(dir))
    }

    // The controls window labels each button with its first key, as the file names it: what is bound, never the windows'
    // own Enter and Escape (owner, 2026-12-11).
    @Test
    fun `each action's first key is kept for the buttons' labels`() {
        assertEquals("Backspace", ControlsConfig.DEFAULT.firstKey(ControlAction.BACK))
        assertEquals("Space", ControlsConfig.DEFAULT.firstKey(ControlAction.SELECT))
        assertEquals("Ctrl+Up", ControlsConfig.DEFAULT.firstKey(ControlAction.VOLUME_UP))
        val loaded = ControlsConfig.load(dirWith("key.home = F6, Home", "key.siri ="))
        assertEquals("F6", loaded.firstKey(ControlAction.HOME))
        assertNull(loaded.firstKey(ControlAction.SIRI))
    }

    @Test
    fun `keys are named with modifiers, raw codes, or left empty to disable`() {
        val loaded = ControlsConfig.load(dirWith("key.siri = Ctrl+S, f6", "key.home =", "key.media.next = #290", "key.select = kp_enter"))

        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_S, GLFW_MOD_CONTROL)])
        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        assertNull(loaded.bindings[KeyBinding(GLFW_KEY_S, 0)])
        assertTrue(ControlAction.HOME !in loaded.bindings.values)
        assertEquals(ControlAction.MEDIA_NEXT, loaded.bindings[KeyBinding(GLFW_KEY_F1, 0)])
        assertEquals(ControlAction.SELECT, loaded.bindings[KeyBinding(GLFW_KEY_KP_ENTER, 0)])
        assertNull("a listed action loses its other defaults", loaded.bindings[KeyBinding(GLFW_KEY_SPACE, 0)])
    }

    // Num Enter is a key of its own, free by default: a game can keep Enter while Num Enter works CarPlay (owner, 2026-12-11).
    @Test
    fun `Num Enter is a key of its own`() {
        assertNull(ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_KP_ENTER, 0)])

        val bound = ControlsConfig.load(dirWith("key.home = KP_Enter"))
        assertEquals(ControlAction.HOME, bound.bindings[KeyBinding(GLFW_KEY_KP_ENTER, 0)])
    }

    // Enter and Escape are keys as any other: free by default, bound in a file to any action; ChairPlay's windows select
    // and go back with them whatever the bindings say (KeyControls) (owner, 2026-12-11).
    @Test
    fun `Enter and Escape are free keys`() {
        assertNull(ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_ENTER, 0)])
        assertNull(ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_ESCAPE, 0)])

        val loaded = ControlsConfig.load(dirWith("key.siri = Enter", "key.select = Escape"))
        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_ENTER, 0)])
        assertEquals(ControlAction.SELECT, loaded.bindings[KeyBinding(GLFW_KEY_ESCAPE, 0)])
        assertEquals(emptyList<String>(), loaded.fixedKeys(ControlAction.SELECT))
        assertEquals(emptyList<String>(), loaded.fixedKeys(ControlAction.BACK))
    }

    // The keyboard's own media keys work whatever the file says, after the keys it names (owner, 2026-11-13).
    @Test
    fun `the media keys always play their actions`() {
        val loaded = ControlsConfig.load(dirWith("key.media.next = F5", "key.media.previous =", "key.media.playpause = MediaPlayPause, F2"))

        assertEquals(ControlAction.MEDIA_NEXT, loaded.bindings[KeyBinding(MediaKeys.NEXT, 0)])
        assertEquals(ControlAction.MEDIA_PREVIOUS, loaded.bindings[KeyBinding(MediaKeys.PREVIOUS, 0)])
        assertEquals(ControlAction.MEDIA_PLAY_PAUSE, loaded.bindings[KeyBinding(MediaKeys.PLAY_PAUSE, 0)])
        // First in the list, as Escape and Enter; the buttons' labels keep the key the user presses.
        assertEquals(listOf("MediaNext", "F5"), loaded.keys(ControlAction.MEDIA_NEXT))
        assertEquals("F5", loaded.firstKey(ControlAction.MEDIA_NEXT))
        assertEquals(listOf("MediaPrevious"), loaded.keys(ControlAction.MEDIA_PREVIOUS))
        assertNull(loaded.firstKey(ControlAction.MEDIA_PREVIOUS))
        assertEquals(listOf("MediaPlayPause", "F2"), loaded.keys(ControlAction.MEDIA_PLAY_PAUSE))
        assertEquals(listOf("MediaNext"), loaded.fixedKeys(ControlAction.MEDIA_NEXT))
        assertEquals("F9", ControlsConfig.DEFAULT.firstKey(ControlAction.MEDIA_NEXT))
        assertEquals(listOf("MediaNext", "F9"), ControlsConfig.DEFAULT.keys(ControlAction.MEDIA_NEXT))
        assertEquals(listOf("MediaNext", "F9"), ControlsConfig.load(dirWith("key.media.next = F9")).keys(ControlAction.MEDIA_NEXT))
        assertEquals(Control.Media(MediaKey.NEXT), KeyControls(loaded).key(MediaKeys.NEXT, GLFW_PRESS, 0))
    }

    @Test
    fun `a file that binds a track key to another action is refused, naming the setting`() {
        for (line in listOf("key.home = MediaPrevious", "key.siri = F2, MediaNext")) {
            val message = runCatching { ControlsConfig.load(dirWith(line)) }.exceptionOrNull()?.message.orEmpty()
            assertTrue(message, line.substringBefore(" =") in message)
        }
    }

    @Test
    fun `mistakes stop the start with the setting named`() {
        val cases = mapOf(
            "key.siri = Hyper+S" to "key.siri",
            "key.siri = Banana" to "key.siri",
            // Two lines the user wrote with one key: neither is a default to give way.
            "key.siri = F8\nkey.home = F8" to "F8",
            "wheel.action = zoom" to "wheel.action",
            "wheel.invert = maybe" to "wheel.invert",
            "wheel.notches.per.step = 0" to "wheel.notches.per.step",
            "key.repeat.every = -1" to "key.repeat.every",
        )
        for ((line, named) in cases) {
            val error = runCatching { ControlsConfig.load(dirWith(line)) }.exceptionOrNull()
            assertTrue("$line was accepted", error is IllegalArgumentException)
            assertTrue("$line: ${error?.message}", named in error!!.message!!)
        }
    }

    // A setting the app doesn't know, as one of an action taken out since, is ignored and named in the log (owner, 2026-12-11).
    @Test
    fun `an unknown setting is ignored`() {
        val loaded = ControlsConfig.load(dirWith("key.flyaway = Q", "key.siri = F6"))

        assertEquals(listOf("key.flyaway"), loaded.ignored)
        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        val warned = mutableListOf<String>()
        loaded.report({}, warned::add)
        assertTrue(warned.toString(), warned.single().contains("key.flyaway"))
        ControlsConfig.DEFAULT.report({}, warned::add)
        assertEquals(1, warned.size)
    }

    @Test
    fun `the wheel can be inverted, slowed or turned off`() {
        val inverted = KeyControls(ControlsConfig.load(dirWith("wheel.invert = true")))
        assertEquals(Control.Knob(KnobInput(wheel = 1), true), inverted.scroll(1.0))

        val slow = KeyControls(ControlsConfig.load(dirWith("wheel.notches.per.step = 2")))
        assertNull(slow.scroll(-1.0))
        assertEquals(Control.Knob(KnobInput(wheel = 1), true), slow.scroll(-1.0))

        val off = KeyControls(ControlsConfig.load(dirWith("wheel.action = none")))
        assertNull(off.scroll(-3.0))
    }

    // A modifier let go before the key must not leave the knob tilted or the button held.
    @Test
    fun `a key released after its modifier still releases`() {
        val controls = KeyControls(ControlsConfig.load(dirWith("key.home = Shift+H")))

        assertEquals(Control.Knob(KnobInput(home = true), false), controls.key(GLFW_KEY_H, GLFW_PRESS, GLFW_MOD_SHIFT))
        assertEquals(Control.Knob(KnobInput(), false), controls.key(GLFW_KEY_H, GLFW_RELEASE, 0))
        assertNull(controls.key(GLFW_KEY_H, GLFW_PRESS, 0))
    }

    @Test
    fun `the repeat interval is configurable`() {
        val controls = KeyControls(ControlsConfig.load(dirWith("key.repeat.every = 1")))
        val sent = listOf(controls.key(GLFW_KEY_TAB, GLFW_PRESS, 0)) + (1..3).map { controls.key(GLFW_KEY_TAB, GLFW_REPEAT, 0) }
        assertEquals(listOf(true, true, true, true), sent.map { it != null })
    }

    // Zero gives one zoom step a press, as the zoom buttons on many steering wheels.
    @Test
    fun `the zoom repeat is configurable and zero turns it off`() {
        val controls = KeyControls(ControlsConfig.load(dirWith("key.zoom.repeat.every=0")))
        assertEquals(Control.MapZoom(1), controls.key(GLFW_KEY_KP_ADD, GLFW_PRESS, 0))
        assertTrue((1..40).all { controls.key(GLFW_KEY_KP_ADD, GLFW_REPEAT, 0) == null })
        assertEquals(10, ControlsConfig.DEFAULT.zoomRepeatEvery)
    }

    // A file written before an action existed may give its default key to another: the file's binding stays, and the
    // new action has no key until the file gives it one, rather than the start stopping.
    @Test
    fun `a default key the file gives to another action stays with it`() {
        val loaded = ControlsConfig.load(dirWith("key.siri = F10"))

        assertEquals(ControlAction.SIRI, loaded.bindings[KeyBinding(GLFW_KEY_F10, 0)])
        assertTrue(ControlAction.GAUGES_SHOW !in loaded.bindings.values)
        assertEquals(emptyList<String>(), loaded.keys(ControlAction.GAUGES_SHOW))
    }

    @Test
    fun `gamepad defaults are bindings`() {
        assertEquals(ControlAction.SELECT, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_A)])
        assertEquals(ControlAction.ALTSCREEN_ZOOM_IN, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)])
        assertEquals(ControlAction.GAUGES, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_BACK)])
        assertEquals(ControlAction.THROTTLE, ControlsConfig.DEFAULT.driveBindings[PadAxis(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER, 1)])
        assertEquals(ControlAction.STEERING, ControlsConfig.DEFAULT.driveBindings[PadAxis(GLFW_GAMEPAD_AXIS_LEFT_X, 0)])
    }

    @Test
    fun `a drive action shares the arrows with the knob`() {
        val up = KeyBinding(GLFW_KEY_UP, 0)

        assertEquals(ControlAction.KNOB_UP, ControlsConfig.DEFAULT.bindings[up])
        assertEquals(ControlAction.THROTTLE, ControlsConfig.DEFAULT.driveBindings[up])
        assertEquals(ControlAction.DRIVE, ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_F2, 0)])
    }

    @Test
    fun `steering takes only an axis`() {
        val error = runCatching { ControlsConfig.load(dirWith("key.steering = Space")) }.exceptionOrNull()

        assertTrue(error?.message.orEmpty(), "key.steering" in error?.message.orEmpty())
        val sign0 = runCatching { ControlsConfig.load(dirWith("key.throttle = Pad LeftX")) }.exceptionOrNull()
        assertTrue(sign0?.message.orEmpty(), "key.throttle" in sign0?.message.orEmpty())
    }

    // A game's cockpit cursor (owner, 2026-12-12): its inputs come from a game's profile, none by default; Move takes a
    // whole stick, both its axes in one input.
    @Test
    fun `the cockpit cursor's actions load from a game's profile`() {
        val loaded = ControlsConfig.load(
            dirWith("key.cursor = Mouse Right, Pad RB", "key.cursor.tap = Pad RS", "key.cursor.move = Pad RightStick"),
        )

        assertEquals(ControlAction.CURSOR, loaded.bindings[MouseButton(GLFW_MOUSE_BUTTON_RIGHT)])
        assertEquals(ControlAction.CURSOR, loaded.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)])
        assertEquals(ControlAction.CURSOR_TAP, loaded.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_THUMB)])
        assertEquals(ControlAction.CURSOR_MOVE, loaded.bindings[PadStick(PadStick.RIGHT)])
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.cursor.move = Pad A")) }.isFailure)
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.select = Pad RightStick")) }.isFailure)
        for (action in listOf(ControlAction.CURSOR, ControlAction.CURSOR_TAP, ControlAction.CURSOR_MOVE)) {
            assertEquals(emptyList<String>(), ControlsConfig.DEFAULT.keys(action))
        }
    }

    // A game's actions are a profile's, not Default's: input.properties leaves them out (owner, 2026-12-12).
    @Test
    fun `a game's actions are written in a profile's file, not in input_properties`() {
        val keys = { template: io.github.numberonebot.chairplay.config.ConfigTemplate -> template.blocks.flatMap { it.entries.map { (key) -> key } } }
        assertTrue("key.cursor" !in keys(CONTROLS_TEMPLATE))
        assertTrue(listOf("key.cursor", "key.cursor.tap", "key.cursor.move").all { it in keys(PROFILE_TEMPLATE) })
        assertTrue("key.select" in keys(PROFILE_TEMPLATE))
    }

    @Test
    fun `a wheel's names load`() {
        val guid = "030000006d04000072c2000000000000"
        val loaded = ControlsConfig.load(dirWith("key.select = Joy $guid Button 5", "key.steering = Joy $guid Axis 0 rest 0"))

        assertEquals(ControlAction.SELECT, loaded.bindings[JoyButton(guid, 5)])
        assertEquals(ControlAction.STEERING, loaded.driveBindings[JoyAxis(guid, 0, 0, 0f)])
    }

    @Test
    fun `one input twice in one map stops the start but not across the two`() {
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.throttle = Pad RT", "key.brake = Pad RT")) }.isFailure)
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.siri = Pad X", "key.home = Pad X")) }.isFailure)
        val loaded = ControlsConfig.load(dirWith("key.siri = Pad X", "key.throttle = Pad X"))
        assertEquals(ControlAction.THROTTLE, loaded.driveBindings[PadButton(GLFW_GAMEPAD_BUTTON_X)])
    }

    @Test
    fun `the gauges and car screen actions press their controls, the drive inputs none`() {
        assertEquals(Control.GaugesShow, pressControl(ControlAction.GAUGES_SHOW))
        assertEquals(Control.CarScreenToggle, pressControl(ControlAction.CAR_SCREEN))
        assertNull(pressControl(ControlAction.THROTTLE))
    }
}
