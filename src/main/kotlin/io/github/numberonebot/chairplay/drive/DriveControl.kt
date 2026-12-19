package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.InputBinding
import io.github.numberonebot.chairplay.input.InputNames
import io.github.numberonebot.chairplay.input.JoyAxis
import io.github.numberonebot.chairplay.input.KeyBinding
import io.github.numberonebot.chairplay.input.PadAxis
import org.lwjgl.glfw.GLFW.GLFW_RELEASE
import org.lwjgl.glfw.GLFW.GLFW_REPEAT
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.sign

/**
 * Ramps key-held pedals and steering in and out, as a foot or hand would.
 *
 * Each goes all the way in over [PRESS_SECONDS] held, and back over [RELEASE_SECONDS] released.
 */
class DriveKeys(private val nanoTime: () -> Long = System::nanoTime) {
    private var throttle = 0.0
    private var brake = 0.0
    private var steer = 0.0
    private var lastNanos: Long? = null

    /** Moves the pedals and wheel toward where the [pressed] actions aim them, by the time since the last call. */
    fun input(pressed: Collection<ControlAction>): CarInput {
        val now = nanoTime()
        // A stalled loop's gap counts as no more than a short press.
        val seconds = lastNanos?.let { ((now - it) / 1e9).coerceIn(0.0, MAX_GAP_SECONDS) } ?: 0.0
        lastNanos = now
        fun aim(action: ControlAction) = if (action in pressed) 1.0 else 0.0
        throttle = toward(throttle, aim(ControlAction.THROTTLE), seconds)
        brake = toward(brake, aim(ControlAction.BRAKE), seconds)
        steer = toward(steer, aim(ControlAction.STEER_RIGHT) - aim(ControlAction.STEER_LEFT), seconds)
        return CarInput(throttle, brake, steer)
    }

    /** Releases everything at once when drive mode ends; time until it restarts is not counted. */
    fun release() {
        lastNanos = null
        throttle = 0.0
        brake = 0.0
        steer = 0.0
    }

    // Away from rest at the press pace, back toward it at the release pace.
    private fun toward(value: Double, aim: Double, seconds: Double): Double {
        val pace = if (abs(aim) > abs(value)) PRESS_SECONDS else RELEASE_SECONDS
        val step = seconds / pace
        val moved = value + (aim - value).coerceIn(-step, step)
        // Snap to the aim so clock rounding never leaves it a hair short.
        return if (abs(aim - moved) < 1e-6) aim else moved
    }

    companion object {
        const val PRESS_SECONDS = 0.3
        const val RELEASE_SECONDS = 0.15
        private const val MAX_GAP_SECONDS = 0.5
    }
}

/**
 * Turns bound axes into pedals and steering.
 *
 * [axes] hold each binding's value from [io.github.numberonebot.chairplay.input.axisProgress].
 *  - THROTTLE or BRAKE: presses the pedal as far as the axis goes;
 *  - STEERING: a whole axis steers from -1 to 1, a one-sided direction toward its own side.
 * Small dead zones keep a resting trigger or centred stick from pressing or steering.
 */
fun axisInput(axes: Map<InputBinding, Float>, bindings: Map<InputBinding, ControlAction>): CarInput {
    var throttle = 0.0
    var brake = 0.0
    var steer = 0.0
    fun pedal(value: Float) = value.toDouble().takeIf { it > TRIGGER_DEAD_ZONE }?.coerceAtMost(1.0) ?: 0.0
    for ((binding, action) in bindings) {
        val value = axes[binding] ?: continue
        when (action) {
            ControlAction.THROTTLE -> throttle = maxOf(throttle, pedal(value))
            ControlAction.BRAKE -> brake = maxOf(brake, pedal(value))
            ControlAction.STEERING -> {
                val side = (binding as? PadAxis)?.sign ?: (binding as? JoyAxis)?.sign ?: 0
                val x = value.toDouble() * (if (side == 0) 1 else side)
                if (abs(x) > STICK_DEAD_ZONE) steer += sign(x) * ((abs(x) - STICK_DEAD_ZONE) / (1 - STICK_DEAD_ZONE)).coerceAtMost(1.0)
            }
            else -> {}
        }
    }
    return CarInput(throttle, brake, steer.coerceIn(-1.0, 1.0))
}

/** Merges two inputs: each pedal as far as either presses it, steering summed. */
fun combined(a: CarInput, b: CarInput) = CarInput(
    throttle = maxOf(a.throttle, b.throttle),
    brake = maxOf(a.brake, b.brake),
    steer = (a.steer + b.steer).coerceIn(-1.0, 1.0),
)

private const val STICK_DEAD_ZONE = 0.1
private const val TRIGGER_DEAD_ZONE = 0.02

/**
 * Drives the car from the window loop's (main) thread while drive mode is on.
 *
 * Each [pass] reads held drive keys and bound [axes], sets the car's input and moves it.
 * [onStopped] hears each time the car comes to a stop.
 */
class DriveControl(
    private val drive: Drive,
    private val config: () -> ControlsConfig = { ControlsConfig.DEFAULT },
    private val onStopped: (DriveSnapshot) -> Unit = {},
    nanoTime: () -> Long = System::nanoTime,
) {
    private val keys = DriveKeys(nanoTime)
    // The action each held key or joystick input started; null when an axis presses its pedal itself.
    private val pressed = HashMap<Any, ControlAction?>()
    private var wasMoving = false
    // A drive mode request from another thread (the GPS page), applied on the next pass.
    private val keyboardRequest = AtomicReference<Boolean?>()

    /** Drive mode: drive bindings work the car instead of their usual actions, and the gauges show. */
    @Volatile var keyboard = false
        private set

    /** Scripted pedals and steering added on top of the inputs, for experiments. */
    @Volatile var scripted = CarInput()

    /** Bound axes' values from the last joystick pass ([io.github.numberonebot.chairplay.input.JoystickInputs]). */
    @Volatile var axes: Map<InputBinding, Float> = emptyMap()

    /** True when any joystick is present, for the GPS page. */
    @Volatile var gamepad = false

    /** Toggles drive mode on the main thread and returns the new state; off releases every input. */
    fun toggleKeyboard(): Boolean {
        keyboard = !keyboard
        if (!keyboard) {
            pressed.clear()
            keys.release()
        }
        return keyboard
    }

    /** Requests drive mode from any thread; the next [pass] applies it. */
    fun requestKeyboard(on: Boolean) = keyboardRequest.set(on)

    /** Applies the last drive mode request on the main thread; called by [pass] and while a game drives. */
    fun takeKeyboardRequest() {
        keyboardRequest.getAndSet(null)?.let { on -> if (on != keyboard) toggleKeyboard() }
    }

    /** Takes a key bound to a drive action in drive mode; false leaves it to the app. */
    fun key(key: Int, action: Int, mods: Int = 0): Boolean = when (action) {
        // Only repeats of a press drive mode took, so an arrow held as the knob keeps repeating there.
        GLFW_REPEAT -> keyboard && pressed.containsKey(key)
        else -> claim(key, KeyBinding(key, mods and InputNames.MOD_MASK), action != GLFW_RELEASE)
    }

    /** Takes a joystick input bound to a drive action in drive mode; false leaves it to its other action. */
    fun input(binding: InputBinding, down: Boolean): Boolean = claim(binding, binding, down)

    // Only releases of a press drive mode took, so one held before drive mode began still reaches the knob.
    private fun claim(id: Any, binding: InputBinding, down: Boolean): Boolean {
        if (!keyboard) return false
        if (!down) return pressed.containsKey(id).also { pressed.remove(id) }
        if (pressed.containsKey(id)) return true
        val action = config().driveBindings[binding] ?: return false
        val axisPedal = binding is PadAxis || binding is JoyAxis
        pressed[id] = action.takeUnless { axisPedal && (action == ControlAction.THROTTLE || action == ControlAction.BRAKE) }
        return true
    }

    /**
     * Moves the car while it is driven or moving.
     *
     * Returns [FRAME_SECONDS] while active, else null to wait for the next event.
     */
    fun pass(): Double? {
        takeKeyboardRequest()
        val input = if (keyboard) combined(keys.input(pressed.values.filterNotNull()), axisInput(axes, config().driveBindings)) else CarInput()
        drive.input = combined(input, scripted)
        val active = keyboard || drive.input != CarInput() || drive.moving
        if (active) drive.advance()
        val moving = drive.moving
        if (wasMoving && !moving) onStopped(drive.snapshot())
        wasMoving = moving
        return if (active) FRAME_SECONDS else null
    }

    companion object {
        const val FRAME_SECONDS = 1.0 / 60
        /** Polls an idle joystick twenty times a second, quick enough to catch a trigger pull. */
        const val GAMEPAD_POLL_SECONDS = 0.05
    }
}
