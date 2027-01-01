package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.atomic.AtomicReference

/** Another app's profile while the cab's screen shows no CarPlay. */
class ScreenGateTest {
    private val select = KeyBinding(GLFW_KEY_SPACE, 0)
    private val siri = KeyBinding(GLFW_KEY_S, 0)
    private val screen = KeyBinding(GLFW_KEY_C, 0)
    private val throttle = KeyBinding(GLFW_KEY_UP, 0)
    private val brighter = KeyBinding(GLFW_KEY_B, 0)

    private fun config(fromGame: Boolean, screenLock: Boolean = true) = ControlsConfig(
        mapOf(select to ControlAction.SELECT, siri to ControlAction.SIRI, screen to ControlAction.CAR_SCREEN, brighter to ControlAction.BRIGHTNESS_UP),
        mapOf(throttle to ControlAction.THROTTLE),
        fromGame = fromGame, screenLock = screenLock,
    )

    private fun actions(config: ControlsConfig) = (config.bindings.values + config.driveBindings.values).toSet()

    @Test
    fun `a game's profile keeps the car-screen and Siri keys on the car's screen and none on a dark one`() {
        val bindings = AtomicReference(ControlsConfig.DEFAULT)
        val gate = ScreenGate(bindings)
        val fromGame = config(fromGame = true)
        gate.set(fromGame)
        assertSame(fromGame, bindings.get())  // CarPlay on the screen: every key

        gate.screen(off = false, car = true)
        assertEquals(setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI), actions(bindings.get()))
        assertEquals(true, bindings.get().fromGame)

        gate.screen(off = true, car = true)
        assertEquals(emptySet<ControlAction>(), actions(bindings.get()))
        gate.screen(off = true, car = false)  // dark whatever ChairPlay would show
        assertEquals(emptySet<ControlAction>(), actions(bindings.get()))

        gate.screen(off = false, car = false)
        assertSame(fromGame, bindings.get())
    }

    @Test
    fun `another app's own screen keeps the brightness keys too`() {
        val bindings = AtomicReference(ControlsConfig.DEFAULT)
        val gate = ScreenGate(bindings)
        gate.set(config(fromGame = true))
        for (car in listOf(true, false)) {  // in its turn, and in CarPlay's place with no iPhone
            gate.screen(off = false, car = car, app = true)
            assertEquals(setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI, ControlAction.BRIGHTNESS_UP), actions(bindings.get()))
        }
        gate.screen(off = true, car = true, app = true)
        assertEquals(emptySet<ControlAction>(), actions(bindings.get()))
    }

    @Test
    fun `bindings saved or taken from a game while the screen shows no CarPlay are kept to its keys too`() {
        val bindings = AtomicReference(ControlsConfig.DEFAULT)
        val gate = ScreenGate(bindings)
        gate.screen(off = false, car = true)
        gate.set(config(fromGame = true))
        assertEquals(setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI), actions(bindings.get()))
    }

    @Test
    fun `the user's own profile, or the switch off, keeps every key`() {
        for (config in listOf(config(fromGame = false), config(fromGame = true, screenLock = false))) {
            val bindings = AtomicReference(ControlsConfig.DEFAULT)
            val gate = ScreenGate(bindings)
            gate.set(config)
            gate.screen(off = true, car = true)
            assertSame(config, bindings.get())
            assertEquals(false, gate.limited)
        }
    }

    @Test
    fun `limited says whether the game's profile is kept to fewer keys, and screen whether that changed`() {
        val gate = ScreenGate(AtomicReference(ControlsConfig.DEFAULT))
        gate.set(config(fromGame = true))
        assertEquals(false, gate.limited)
        assertEquals(true, gate.screen(off = false, car = true))
        assertEquals(true, gate.limited)
        assertEquals(false, gate.screen(off = false, car = true))
        assertEquals(false, gate.screen(off = true, car = false))  // none instead of two: limited still
        assertEquals(true, gate.limited)
        assertEquals(true, gate.screen(off = false, car = false))
        assertEquals(false, gate.limited)
    }
}
