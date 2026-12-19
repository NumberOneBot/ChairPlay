package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.JoyAxis
import io.github.numberonebot.chairplay.input.JoyButton
import io.github.numberonebot.chairplay.input.PadAxis
import io.github.numberonebot.chairplay.input.axisProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_KEY_A
import org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN
import org.lwjgl.glfw.GLFW.GLFW_KEY_UP
import org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL
import org.lwjgl.glfw.GLFW.GLFW_PRESS
import org.lwjgl.glfw.GLFW.GLFW_RELEASE
import org.lwjgl.glfw.GLFW.GLFW_REPEAT

class DriveControlTest {
    private val kyiv = GeoPoint(50.4501, 30.5234)
    private var now = 0L
    private val defaults = ControlsConfig.DEFAULT

    // GLFW's gamepad axes: left stick X and Y, right stick X and Y, left and right trigger (-1 released, 1 pressed).
    private fun pad(steer: Float = 0f, brake: Float = -1f, throttle: Float = -1f) = floatArrayOf(steer, 0f, 0f, 0f, brake, throttle)

    private val drive = Drive(CarSpec(), kyiv, 0.0) { now }

    private fun control(config: ControlsConfig = defaults) = DriveControl(drive, { config }, nanoTime = { now })

    private fun DriveControl.frames(count: Int) = repeat(count) { now += 16_666_667L; pass() }

    // The drive actions press the pedals and turn the wheel smoothly: all the way over a moment held, back sooner let go.
    @Test
    fun `the pressed actions press the pedals and turn the wheel smoothly`() {
        val keys = DriveKeys { now }
        fun at(seconds: Double) {
            now = (seconds * 1e9).toLong()
        }
        val pressed = setOf(ControlAction.THROTTLE, ControlAction.STEER_LEFT)
        assertEquals(CarInput(), keys.input(pressed))
        at(DriveKeys.PRESS_SECONDS / 2)
        val half = keys.input(pressed)
        assertEquals(0.5, half.throttle, 1e-6)
        assertEquals(-0.5, half.steer, 1e-6)
        at(DriveKeys.PRESS_SECONDS)
        assertEquals(CarInput(throttle = 1.0, steer = -1.0), keys.input(pressed))
        at(DriveKeys.PRESS_SECONDS + DriveKeys.RELEASE_SECONDS / 2)
        assertEquals(0.5, keys.input(emptySet()).throttle, 1e-6)
        at(DriveKeys.PRESS_SECONDS + DriveKeys.RELEASE_SECONDS)
        assertEquals(CarInput(), keys.input(emptySet()))
        at(2 * DriveKeys.PRESS_SECONDS + DriveKeys.RELEASE_SECONDS)
        assertEquals(CarInput(brake = 1.0, steer = 1.0), keys.input(setOf(ControlAction.BRAKE, ControlAction.STEER_RIGHT)))
        keys.release()
        assertEquals(CarInput(), keys.input(emptySet()))
    }

    // The triggers press the pedals at once as far as they go; a stick within a tenth of the middle steers nothing.
    @Test
    fun `the gamepad's triggers are the pedals and its stick the wheel`() {
        fun car(axes: FloatArray) = axisInput(padAxes(axes), defaults.driveBindings)
        assertEquals(CarInput(), car(pad()))
        assertEquals(CarInput(throttle = 1.0, brake = 0.5, steer = 1.0), car(pad(steer = 1f, brake = 0f, throttle = 1f)))
        assertEquals(0.0, car(pad(steer = 0.09f)).steer, 0.0)
        assertTrue(car(pad(steer = 0.13f)).steer > 0.0)
        assertEquals(-0.5, car(pad(steer = -0.55f)).steer, 1e-6)
    }

    @Test
    fun `the inputs together press as far as either`() {
        assertEquals(
            CarInput(throttle = 1.0, brake = 0.3, steer = 1.0),
            combined(CarInput(throttle = 1.0, steer = 0.6), CarInput(throttle = 0.4, brake = 0.3, steer = 0.7)),
        )
    }

    // A pedal on a joystick's axis: its progress from rest is the throttle, so a pedal at the middle presses half.
    @Test
    fun `a pedal axis is the throttle`() {
        val pedal = JoyAxis("wheel", 1, 1, -1f)
        val control = control(ControlsConfig.parse("key.throttle = ${io.github.numberonebot.chairplay.input.InputNames.name(pedal)}"))
        control.toggleKeyboard()
        control.axes = mapOf(pedal to axisProgress(0f, -1f, 1))
        control.pass()
        assertEquals(0.5, drive.input.throttle, 1e-6)
    }

    // A direction of an axis steers toward its own side by its progress; a whole axis steers both ways.
    @Test
    fun `a signed axis steers toward its side and a whole axis both ways`() {
        val left = JoyAxis("wheel", 0, -1, 0f)
        val config = ControlsConfig.parse("key.steering = ${io.github.numberonebot.chairplay.input.InputNames.name(left)}, Pad LeftX")
        assertEquals(-0.5, axisInput(mapOf(left to 0.55f), config.driveBindings).steer, 1e-6)
        assertEquals(0.5, axisInput(mapOf(PadAxis(0, 0) to 0.55f), config.driveBindings).steer, 1e-6)
    }

    // The drive actions' inputs work the car only in drive mode; outside it they stay what the other actions make of them.
    @Test
    fun `drive mode takes the arrows from the knob`() {
        val control = control()
        assertFalse(control.key(GLFW_KEY_UP, GLFW_PRESS))
        assertTrue(control.toggleKeyboard())
        assertTrue(control.key(GLFW_KEY_UP, GLFW_PRESS))
        assertTrue(control.key(GLFW_KEY_UP, GLFW_REPEAT))
        control.frames(30)
        assertEquals(1.0, drive.input.throttle, 0.0)
        assertTrue(control.key(GLFW_KEY_UP, GLFW_RELEASE))
        // Ctrl+Up stays the volume, and a key no drive action holds stays the app's.
        assertFalse(control.key(GLFW_KEY_UP, GLFW_PRESS, GLFW_MOD_CONTROL))
        assertFalse(control.key(GLFW_KEY_A, GLFW_PRESS))
        assertFalse(control.toggleKeyboard())
        assertFalse(control.key(GLFW_KEY_UP, GLFW_PRESS))
    }

    // A joystick button works the same way: drive mode takes it when a drive action holds it.
    @Test
    fun `a bound joystick button drives in drive mode only`() {
        val button = JoyButton("wheel", 3)
        val control = control(ControlsConfig.parse("key.brake = Joy wheel Button 3"))
        assertFalse(control.input(button, true))
        control.input(button, false)
        control.toggleKeyboard()
        assertTrue(control.input(button, true))
        control.frames(30)
        assertEquals(1.0, drive.input.brake, 0.0)
        assertTrue(control.input(button, false))
        assertFalse(control.input(button, false))
    }

    // Drive mode ending lets go of the car at once, and the release of what was held reaches the knob as nothing.
    @Test
    fun `drive mode off lets go of the car and the knob`() {
        val control = control()
        control.toggleKeyboard()
        control.key(GLFW_KEY_UP, GLFW_PRESS)
        control.frames(30)
        assertEquals(1.0, drive.input.throttle, 0.0)
        control.toggleKeyboard()
        now += 16_666_667L
        control.pass()
        assertEquals(CarInput(), drive.input)
        // The release drive mode did not take reaches the knob as nothing, and drive mode on again finds no key down.
        assertFalse(control.key(GLFW_KEY_UP, GLFW_RELEASE))
        control.toggleKeyboard()
        // At once, with no time passed: the ramp let go with drive mode, not a frame later.
        control.pass()
        assertEquals(CarInput(), drive.input)
        control.frames(30)
        assertEquals(CarInput(), drive.input)
        control.toggleKeyboard()
        // An arrow pressed as the knob before drive mode began: its release goes on to the knob.
        control.key(GLFW_KEY_DOWN, GLFW_PRESS)
        control.toggleKeyboard()
        assertFalse(control.key(GLFW_KEY_DOWN, GLFW_RELEASE))
    }

    // An arrow held as the knob when drive mode begins: its repeats and its release go on to the knob, and nothing drives.
    @Test
    fun `a key pressed before drive mode keeps its repeats on the knob`() {
        val control = control()
        assertFalse(control.key(GLFW_KEY_UP, GLFW_PRESS))
        control.toggleKeyboard()
        assertFalse(control.key(GLFW_KEY_UP, GLFW_REPEAT))
        control.frames(30)
        assertEquals(CarInput(), drive.input)
        assertFalse(control.key(GLFW_KEY_UP, GLFW_RELEASE))
    }

    @Test
    fun `the triggers do not drive outside drive mode`() {
        val control = DriveControl(drive, { defaults }, nanoTime = { now })
        control.axes = padAxes(pad(throttle = 1f, steer = 1f))
        repeat(120) { now += 16_666_667L; assertNull(control.pass()) }
        assertEquals(CarInput(), drive.input)
        assertEquals(0.0, drive.snapshot().car.speed, 0.0)
        control.toggleKeyboard()
        control.frames(120)
        assertTrue(drive.snapshot().car.speed > 5.0)
    }

    // Driving: the loop runs at frame pace, and the car comes to a stop when the brake is pulled.
    @Test
    fun `a pass moves the car and says how soon the next is due`() {
        val stops = mutableListOf<DriveSnapshot>()
        val control = DriveControl(drive, { defaults }, onStopped = { stops += it }, nanoTime = { now })
        assertNull(control.pass())
        control.toggleKeyboard()
        control.axes = padAxes(pad(throttle = 1f))
        repeat(180) { now += 16_666_667L; assertEquals(DriveControl.FRAME_SECONDS, control.pass()) }
        assertTrue(drive.snapshot().car.speed > 5.0)
        control.axes = padAxes(pad(brake = 1f))
        control.frames(240)
        assertEquals(1, stops.size)
    }

    // An experiment's script presses the pedals and turns the wheel, as the inputs would, until it lets go.
    @Test
    fun `a script drives the car until it lets go`() {
        val control = DriveControl(drive, { defaults })
        control.scripted = CarInput(throttle = 1.0, steer = 0.5)
        repeat(120) { now += 16_666_667L; assertEquals(DriveControl.FRAME_SECONDS, control.pass()) }
        assertEquals(CarInput(throttle = 1.0, steer = 0.5), drive.input)
        assertTrue(drive.snapshot().car.speed > 5.0)
        control.scripted = CarInput()
        now += 16_666_667L
        control.pass()
        assertEquals(CarInput(), drive.input)
    }
}
