package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*

/**
 * One joystick as GLFW reports it; a mapped gamepad is listed twice, mapped and raw.
 *
 * A [gamepad] entry is GLFW's mapped state: [buttons] by GLFW_GAMEPAD_BUTTON_*, [axes] by GLFW_GAMEPAD_AXIS_*, no hats.
 * Any other entry holds the device's raw buttons, hats and axes.
 */
class Joystick(val guid: String, val name: String, val gamepad: Boolean, val buttons: BooleanArray, val hats: IntArray, val axes: FloatArray)

/** How far a raw axis must move from its first value to count as moved, above noise. */
private const val AXIS_MOVED = 0.05f

fun interface JoystickSource {
    fun present(): List<Joystick>
}

/** What GLFW sees now, read on the main thread while GLFW runs. */
object GlfwJoysticks : JoystickSource {
    private val state by lazy { org.lwjgl.glfw.GLFWGamepadState.create() }

    /** How many of a device's raw buttons are real, by its GUID ([realButtons]); null keeps them all. Set at start. */
    var realButtons: (String) -> Int? = { null }
    // Read once per device: its descriptor doesn't change while it is plugged in.
    private val buttonCounts = HashMap<String, Int?>()

    override fun present(): List<Joystick> = (GLFW_JOYSTICK_1..GLFW_JOYSTICK_LAST).filter(::glfwJoystickPresent).flatMap { jid ->
        val guid = glfwGetJoystickGUID(jid) ?: return@flatMap emptyList()
        val name = glfwGetJoystickName(jid) ?: guid
        // GLFW frees its buffers when a later call finds the device gone: copy each at once; a null means it is gone.
        // Buttons past the real ones are the device's own, never the user's, so they are left out.
        // Not getOrPut: it asks again for a null, and an XInput gamepad's count is always null.
        if (guid !in buttonCounts) buttonCounts[guid] = realButtons(guid)
        val real = buttonCounts[guid]
        val buttons = glfwGetJoystickButtons(jid)
            ?.let { b -> BooleanArray(minOf(b.remaining(), real ?: Int.MAX_VALUE)) { b.get(it).toInt() == GLFW_PRESS } }
            ?: return@flatMap emptyList()
        val hats = glfwGetJoystickHats(jid)?.let { h -> IntArray(h.remaining()) { h.get(it).toInt() } } ?: return@flatMap emptyList()
        val axes = glfwGetJoystickAxes(jid)?.let { a -> FloatArray(a.remaining()) { a.get(it) } } ?: return@flatMap emptyList()
        val raw = Joystick(guid, name, false, buttons, hats, axes)
        if (glfwJoystickIsGamepad(jid) && glfwGetGamepadState(jid, state)) {
            listOf(Joystick(guid, name, true,
                BooleanArray(GLFW_GAMEPAD_BUTTON_LAST + 1) { state.buttons(it).toInt() == GLFW_PRESS },
                IntArray(0), FloatArray(GLFW_GAMEPAD_AXIS_LAST + 1) { state.axes(it) }), raw)
        } else listOf(raw)
    }
}

/**
 * Every joystick's inputs as the bindings name them, polled on the main thread.
 *
 *  - `Pad …` comes from each mapped gamepad's state; `Joy <guid> …` from each device's raw buttons, hats and axes.
 *  - An input is down while any device holds it, so two gamepads pressing A are one press until both let go.
 *  - Each [pass] gives what changed since the last; a joystick that went away lets go of what it held.
 *  - An axis acts as a button only for the bindings [used] names; a raw axis's rest is part of its binding.
 */
class JoystickInputs(private val source: JoystickSource = GlfwJoysticks, private val used: () -> Collection<InputBinding> = { emptyList() }) {
    data class Inputs(val changes: List<Pair<InputBinding, Boolean>>, val axes: Map<InputBinding, Float>)

    private var down = emptySet<InputBinding>()
    private val axisButtons = HashMap<InputBinding, AxisButton>()
    private val axisDown = HashSet<InputBinding>()
    @Volatile private var names = emptyMap<String, String>()
    @Volatile var any = false
        private set

    /** The joysticks present at the last pass, GUID to name; read from any thread. */
    fun devices(): Map<String, String> = names

    private val capture = JoystickCapture()

    /** Waits for the next fresh press of any joystick and gives its name (null when cancelled); completed by [pass]. */
    fun capture(): java.util.concurrent.CompletableFuture<String?> = capture.request()

    fun cancel() = capture.cancel()

    fun pass(): Inputs {
        val present = source.present()
        names = present.associate { it.guid to it.name }
        // A device gone and back starts unmoved again.
        firstAxes.keys.retainAll { it.first in names }
        movedAxes.retainAll { it.first in names }
        any = present.isNotEmpty()
        val capturing = capture.pass(present)
        val now = HashSet<InputBinding>()
        for (joy in present) {
            joy.buttons.forEachIndexed { i, on -> if (on) now += if (joy.gamepad) PadButton(i) else JoyButton(joy.guid, i) }
            joy.hats.forEachIndexed { h, mask ->
                for (direction in listOf(GLFW_HAT_UP, GLFW_HAT_RIGHT, GLFW_HAT_DOWN, GLFW_HAT_LEFT)) {
                    if (mask and direction != 0) now += JoyHat(joy.guid, h, direction)
                }
            }
        }
        val axes = HashMap<InputBinding, Float>()
        val live = HashSet<InputBinding>()
        for (binding in used()) {
            val value = axisValue(present, binding) ?: continue
            axes[binding] = value
            val sign = (binding as? PadAxis)?.sign ?: (binding as JoyAxis).sign
            if (sign == 0) continue
            live += binding
            when (axisButtons.getOrPut(binding, ::AxisButton).update(value)) {
                true -> axisDown += binding
                false -> axisDown -= binding
                null -> {}
            }
        }
        axisButtons.keys.retainAll(live)
        axisDown.retainAll(live)
        now += axisDown
        if (capturing) {
            // Nothing acts while a press is awaited: held actions are let go, and what is held now is no press later.
            return Inputs((down - now).map { it to false }, emptyMap()).also { down = now }
        }
        // Releases first: a D-pad rolled from one side to the next in one poll never tilts the knob both ways.
        val changes = (down - now).map { it to false } + (now - down).map { it to true }
        down = now
        return Inputs(changes, axes)
    }

    /**
     * The axis binding's value on the device that moved it most; null when no device has it.
     * A direction gives its progress, a whole axis -1..1.
     */
    private fun axisValue(present: List<Joystick>, binding: InputBinding): Float? {
        val values = present.mapNotNull { joy ->
            when {
                binding is PadAxis && joy.gamepad -> joy.axes.getOrNull(binding.axis)?.let { axisProgress(it, padRest(binding.axis), binding.sign) }
                binding is JoyAxis && !joy.gamepad && joy.guid == binding.guid ->
                    joy.axes.getOrNull(binding.axis)?.let {
                        axisProgress(if (moved(joy.guid, binding.axis, it)) it else binding.rest, binding.rest, binding.sign)
                    }
                else -> null
            }
        }
        return values.maxByOrNull { kotlin.math.abs(it) }
    }

    // Each raw axis's value when its device appeared; until it moves, the axis reads as its binding's rest.
    // Windows reports the middle of the range until the device first sends the axis, and a wheel's paddles send nothing
    // until touched. Without this, a paddle resting at -1 would sit half pressed from the start.
    private val firstAxes = HashMap<Pair<String, Int>, Float>()
    private val movedAxes = HashSet<Pair<String, Int>>()

    private fun moved(guid: String, axis: Int, value: Float): Boolean {
        val key = guid to axis
        if (key in movedAxes) return true
        val first = firstAxes.getOrPut(key) { value }
        return (kotlin.math.abs(value - first) > AXIS_MOVED).also { if (it) movedAxes += key }
    }

    /** The triggers rest at -1 in GLFW's gamepad state, the sticks at 0. */
    private fun padRest(axis: Int) = if (axis == GLFW_GAMEPAD_AXIS_LEFT_TRIGGER || axis == GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) -1f else 0f
}
