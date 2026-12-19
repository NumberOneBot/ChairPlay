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
 * The drive actions held in drive mode: throttle and brake and the wheel each pressed in smoothly, all the way over
 * [PRESS_SECONDS] held and back over [RELEASE_SECONDS] let go, as a foot or a hand would.
 */
class DriveKeys(private val nanoTime: () -> Long = System::nanoTime) {
    private var throttle = 0.0
    private var brake = 0.0
    private var steer = 0.0
    private var lastNanos: Long? = null

    /** The pedals and the wheel now, each moved on toward where the [held] actions put it since the last call. */
    fun input(held: Collection<ControlAction>): CarInput {
        val now = nanoTime()
        // A stalled loop's gap counts as no more than a short press.
        val seconds = lastNanos?.let { ((now - it) / 1e9).coerceIn(0.0, MAX_GAP_SECONDS) } ?: 0.0
        lastNanos = now
        fun aim(action: ControlAction) = if (action in held) 1.0 else 0.0
        throttle = toward(throttle, aim(ControlAction.THROTTLE), seconds)
        brake = toward(brake, aim(ControlAction.BRAKE), seconds)
        steer = toward(steer, aim(ControlAction.STEER_RIGHT) - aim(ControlAction.STEER_LEFT), seconds)
        return CarInput(throttle, brake, steer)
    }

    /** Lets go of everything at once, as drive mode ends; the time until it starts again counts for nothing. */
    fun release() {
        lastNanos = null
        throttle = 0.0
        brake = 0.0
        steer = 0.0
    }

    // Further from the middle at the pressing pace, back toward it at the letting-go one.
    private fun toward(value: Double, aim: Double, seconds: Double): Double {
        val pace = if (abs(aim) > abs(value)) PRESS_SECONDS else RELEASE_SECONDS
        val step = seconds / pace
        val moved = value + (aim - value).coerceIn(-step, step)
        // A hair short, from a clock's rounding, is there.
        return if (abs(aim - moved) < 1e-6) aim else moved
    }

    companion object {
        const val PRESS_SECONDS = 0.3
        const val RELEASE_SECONDS = 0.15
        private const val MAX_GAP_SECONDS = 0.5
    }
}

/**
 * The bound axes of the drive actions in [axes] (each binding's value as [io.github.numberonebot.chairplay.input.axisProgress]
 * gives it): an axis on THROTTLE or BRAKE presses the pedal as far as its progress, one on STEERING turns the wheel (a
 * whole axis from -1 to 1, a direction toward its own side). A trigger within a few hundredths of rest presses nothing, a
 * stick near the middle steers nothing, and the rest of its travel steers all the way.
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

/** The ramped inputs and the axes together: each pedal as far as either presses it, the wheel turned by both. */
fun combined(a: CarInput, b: CarInput) = CarInput(
    throttle = maxOf(a.throttle, b.throttle),
    brake = maxOf(a.brake, b.brake),
    steer = (a.steer + b.steer).coerceIn(-1.0, 1.0),
)

private const val STICK_DEAD_ZONE = 0.1
private const val TRIGGER_DEAD_ZONE = 0.02

/**
 * Drives [drive] from the window loop, on its (the main) thread: each [pass] takes the drive inputs held and the [axes]
 * of the drive bindings in force ([config]), only in drive mode ([keyboard], F2 or the GPS page), sets the car's input and
 * moves it on. [onStopped] hears each time the car comes to a stop.
 */
class DriveControl(
    private val drive: Drive,
    private val config: () -> ControlsConfig = { ControlsConfig.DEFAULT },
    private val onStopped: (DriveSnapshot) -> Unit = {},
    nanoTime: () -> Long = System::nanoTime,
) {
    private val keys = DriveKeys(nanoTime)
    // What each held input started, by the key's code or the joystick input; null when an axis presses its pedal itself.
    private val held = HashMap<Any, ControlAction?>()
    private var wasMoving = false
    // Drive mode as another thread (the GPS page's) asks for it, put in force on the next pass.
    private val keyboardRequest = AtomicReference<Boolean?>()

    /** Drive mode: the drive inputs work the car instead of what they do otherwise, and the gauges show. */
    @Volatile var keyboard = false
        private set

    /** An experiment's script on the pedals and the wheel, on top of the inputs; at rest lets go. */
    @Volatile var scripted = CarInput()

    /** The bound axes' values as the last joystick pass read them ([io.github.numberonebot.chairplay.input.JoystickInputs]). */
    @Volatile var axes: Map<InputBinding, Float> = emptyMap()

    /** Whether any joystick is present, for the GPS page. */
    @Volatile var gamepad = false

    /** Turns drive mode on or off, and says which; off lets go of every input. On the main thread, as F2 does. */
    fun toggleKeyboard(): Boolean {
        keyboard = !keyboard
        if (!keyboard) {
            held.clear()
            keys.release()
        }
        return keyboard
    }

    /** Asks for drive mode [on] or off from any thread; the next [pass] puts it in force. */
    fun requestKeyboard(on: Boolean) = keyboardRequest.set(on)

    /**
     * Puts the drive mode last asked for in force, on the main thread: each [pass] does, and a game's telemetry driving
     * instead of it.
     */
    fun takeKeyboardRequest() {
        keyboardRequest.getAndSet(null)?.let { on -> if (on != keyboard) toggleKeyboard() }
    }

    /** Takes a key in drive mode when a drive action holds it; false leaves it to the app. */
    fun key(key: Int, action: Int, mods: Int = 0): Boolean = when (action) {
        // A repeat is drive mode's only if it took the press: an arrow held as the knob before drive mode keeps repeating there.
        GLFW_REPEAT -> keyboard && held.containsKey(key)
        else -> take(key, KeyBinding(key, mods and InputNames.MOD_MASK), action != GLFW_RELEASE)
    }

    /** Takes a joystick input in drive mode when a drive action holds it; false leaves it to its other action. */
    fun input(binding: InputBinding, down: Boolean): Boolean = take(binding, binding, down)

    // A release is the drive mode's only if it took the press, so one held before drive mode began goes on to the knob.
    private fun take(id: Any, binding: InputBinding, down: Boolean): Boolean {
        if (!keyboard) return false
        if (!down) return held.containsKey(id).also { held.remove(id) }
        if (held.containsKey(id)) return true
        val action = config().driveBindings[binding] ?: return false
        val axisPedal = binding is PadAxis || binding is JoyAxis
        held[id] = action.takeUnless { axisPedal && (action == ControlAction.THROTTLE || action == ControlAction.BRAKE) }
        return true
    }

    /**
     * One pass of the window loop: moves the car on while it is driven or moving. Returns how soon the next pass is
     * due: at frame pace then, else null to wait for the next event.
     */
    fun pass(): Double? {
        takeKeyboardRequest()
        val input = if (keyboard) combined(keys.input(held.values.filterNotNull()), axisInput(axes, config().driveBindings)) else CarInput()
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
        /** A joystick lying still is looked at twenty times a second, quick enough for a trigger pulled. */
        const val GAMEPAD_POLL_SECONDS = 0.05
    }
}
