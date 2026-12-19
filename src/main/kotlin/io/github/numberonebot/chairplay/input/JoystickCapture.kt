package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Names the next fresh joystick press for the settings page, so the user can bind it.
 *
 * A press is a button or hat going down, or an axis whose progress passes 0.5 from below.
 * An input already down when the wait starts counts only after it is let go and pressed again.
 * A mapped gamepad is named only as `Pad …`, its raw device ignored, so one button has one name.
 * [request] and [cancel] come from any thread; [pass] runs on the window loop.
 */
internal class JoystickCapture {
    private val current = AtomicReference<CompletableFuture<String?>?>()
    private var armed: CompletableFuture<String?>? = null
    private var held = emptySet<String>()
    private val rests = HashMap<String, Float>()
    private val last = HashMap<String, Float>()
    private val calm = HashMap<String, Int>()

    /** Starts a wait, ending a wait there was with no name; completed by [pass]. */
    fun request(): CompletableFuture<String?> = CompletableFuture<String?>().also { current.getAndSet(it)?.complete(null) }

    fun cancel() {
        current.getAndSet(null)?.complete(null)
    }

    /** True while the pass must hold back: a wait is on, or ended in this very pass. */
    fun pass(present: List<Joystick>): Boolean {
        val wait = current.get()?.takeIf { !it.isDone }
        if (wait == null) return (armed != null).also { armed = null }
        val progress = progress(present, fresh = wait !== armed)
        if (wait !== armed) {
            armed = wait
            held = progress.filterValues { it > 0.5f }.keys
            return true
        }
        val pressed = progress.filterValues { it > 0.5f }.keys - held
        held = held.filter { (progress[it] ?: 0f) >= 0.4f }.toSet()
        if (pressed.isNotEmpty()) {
            current.compareAndSet(wait, null)
            wait.complete(pressed.sorted().first())
            held = progress.filterValues { it >= 0.4f }.keys
        }
        return true
    }

    /** Every input's name with how far it is pressed, 0..1. [fresh] reads the rests anew. */
    private fun progress(present: List<Joystick>, fresh: Boolean): Map<String, Float> {
        if (fresh) {
            rests.clear()
            last.clear()
            calm.clear()
        }
        val mapped = present.filter { it.gamepad }.map { it.guid }.toSet()
        val result = HashMap<String, Float>()
        fun put(binding: InputBinding, value: Float) {
            // The Guide button has no name: it cannot be bound.
            val name = runCatching { InputNames.name(binding) }.getOrNull() ?: return
            result[name] = maxOf(result[name] ?: 0f, value)
        }
        for (joy in present) {
            if (!joy.gamepad && joy.guid in mapped) continue
            joy.buttons.forEachIndexed { i, on -> put(if (joy.gamepad) PadButton(i) else JoyButton(joy.guid, i), if (on) 1f else 0f) }
            joy.hats.forEachIndexed { h, mask ->
                for (direction in listOf(GLFW_HAT_UP, GLFW_HAT_RIGHT, GLFW_HAT_DOWN, GLFW_HAT_LEFT)) {
                    put(JoyHat(joy.guid, h, direction), if (mask and direction != 0) 1f else 0f)
                }
            }
            joy.axes.forEachIndexed { a, value ->
                val rest = if (joy.gamepad) (if (a == GLFW_GAMEPAD_AXIS_LEFT_TRIGGER || a == GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) -1f else 0f)
                else settledRest("${joy.guid}/$a", value) ?: return@forEachIndexed
                // An axis resting at one end, as a trigger does, moves in one direction only.
                val signs = if (rest == 0f) listOf(1, -1) else listOf(if (rest < 0f) 1 else -1)
                for (sign in signs) put(if (joy.gamepad) PadAxis(a, sign) else JoyAxis(joy.guid, a, sign, rest), axisProgress(value, rest, sign))
            }
        }
        return result
    }

    /**
     * A raw axis's rest: the nearest of -1, 0 and +1, once it has settled there; null while we wait.
     *
     * Settled means within 0.02 of the previous poll, 3 polls in a row.
     * Pedals rest at -1, or at +1 as a Logitech G29's do; sticks rest at 0.
     * An axis settled farther off, such as a pedal held part way, is not at rest yet.
     * A pedal held to its end as the wait starts takes that end for its rest.
     */
    private fun settledRest(key: String, value: Float): Float? {
        calm[key] = if (abs(value - (last[key] ?: Float.NaN)) <= 0.02f) (calm[key] ?: 0) + 1 else 0
        last[key] = value
        rests[key]?.let { return it }
        if ((calm[key] ?: 0) < 3) return null
        return listOf(-1f, 0f, 1f).minBy { abs(it - value) }.takeIf { abs(it - value) <= 0.25f }?.also { rests[key] = it }
    }
}
