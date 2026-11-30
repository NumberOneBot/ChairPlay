package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.drive.GpsSettings
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.InputBinding
import io.github.numberonebot.chairplay.input.Joystick
import io.github.numberonebot.chairplay.input.JoystickInputs
import io.github.numberonebot.chairplay.input.JoystickSource
import io.github.numberonebot.chairplay.input.KeyControls
import io.github.numberonebot.chairplay.input.KnobOwners
import io.github.numberonebot.chairplay.input.PadButton
import io.github.numberonebot.chairplay.phone.KnobInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP

class JoystickRoutingTest {
    private val drive = Driving(GpsSettings(false), nanoTime = { 0L }).control
    private val keys = KeyControls(ControlsConfig.DEFAULT)
    private val owners = KnobOwners()
    private val sent = mutableListOf<KnobInput>()

    // The knob states the iPhone gets, through the owners as the touch sender keeps them.
    private fun route(changes: List<Pair<InputBinding, Boolean>>) = routeJoystick(changes, drive, keys) { control, owner ->
        (control as? Control.Knob)?.let { knob -> owners.apply(owner, knob).forEach { sent += it.input } }
    }

    // A gamepad button let go must not let go of an arrow held on the keyboard.
    @Test
    fun `a joystick release keeps a key's knob hold`() {
        owners.apply("local", Control.Knob(KnobInput(y = -127), false))
        route(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to true))
        route(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to false))

        assertEquals(KnobInput(y = -127), sent.last())
    }

    // A D-pad rolled from Up to Right between two polls: the knob ends on Right, never tilted both ways at once.
    @Test
    fun `a D-pad rolled within one poll ends on its new side`() {
        var down = GLFW_GAMEPAD_BUTTON_DPAD_UP
        val pad = JoystickSource { listOf(Joystick("pad", "Pad", true, BooleanArray(15) { it == down }, IntArray(0), FloatArray(6))) }
        val inputs = JoystickInputs(pad)
        route(inputs.pass().changes)
        sent.clear()
        down = GLFW_GAMEPAD_BUTTON_DPAD_RIGHT
        route(inputs.pass().changes)

        assertEquals(KnobInput(x = 127), sent.last())
        assertTrue(sent.none { it.x != 0 && it.y != 0 })
    }
}
