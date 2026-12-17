package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.atomic.AtomicReference

/** Another app's profile while the cab's screen shows no CarPlay (owner, 2026-12-16). */
class ScreenGateTest {
    private val select = KeyBinding(GLFW_KEY_SPACE, 0)
    private val siri = KeyBinding(GLFW_KEY_S, 0)
    private val screen = KeyBinding(GLFW_KEY_C, 0)
    private val throttle = KeyBinding(GLFW_KEY_UP, 0)

    private fun config(held: Boolean, screenLock: Boolean = true) = ControlsConfig(
        mapOf(select to ControlAction.SELECT, siri to ControlAction.SIRI, screen to ControlAction.CAR_SCREEN),
        mapOf(throttle to ControlAction.THROTTLE),
        held = held, screenLock = screenLock,
    )

    private fun actions(config: ControlsConfig) = (config.bindings.values + config.driveBindings.values).toSet()

    @Test
    fun `a held profile keeps the car-screen and Siri keys on the car's screen and none on a dark one`() {
        val bindings = AtomicReference(ControlsConfig.DEFAULT)
        val gate = ScreenGate(bindings)
        val held = config(held = true)
        gate.set(held)
        assertSame(held, bindings.get())  // CarPlay on the screen: every key

        gate.screen(off = false, car = true)
        assertEquals(setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI), actions(bindings.get()))
        assertEquals(true, bindings.get().held)

        gate.screen(off = true, car = true)
        assertEquals(emptySet<ControlAction>(), actions(bindings.get()))
        gate.screen(off = true, car = false)  // dark whatever ChairPlay would show
        assertEquals(emptySet<ControlAction>(), actions(bindings.get()))

        gate.screen(off = false, car = false)
        assertSame(held, bindings.get())
    }

    @Test
    fun `bindings saved or held while the screen shows no CarPlay are kept to its keys too`() {
        val bindings = AtomicReference(ControlsConfig.DEFAULT)
        val gate = ScreenGate(bindings)
        gate.screen(off = false, car = true)
        gate.set(config(held = true))
        assertEquals(setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI), actions(bindings.get()))
    }

    @Test
    fun `the user's own profile, or the switch off, keeps every key`() {
        for (config in listOf(config(held = false), config(held = true, screenLock = false))) {
            val bindings = AtomicReference(ControlsConfig.DEFAULT)
            val gate = ScreenGate(bindings)
            gate.set(config)
            gate.screen(off = true, car = true)
            assertSame(config, bindings.get())
            assertEquals(false, gate.limited)
        }
    }

    @Test
    fun `limited says whether the held profile is kept to fewer keys, and screen whether that changed`() {
        val gate = ScreenGate(AtomicReference(ControlsConfig.DEFAULT))
        gate.set(config(held = true))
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
