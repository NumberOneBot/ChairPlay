package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.*
import io.github.numberonebot.chairplay.platform.Platforms
import org.lwjgl.glfw.GLFW.*

/**
 * Global shortcuts: the bound keys, caught while another app has the focus.
 *
 * The platform's keyboard hook puts each key in a bounded queue (GlobalKeyRouter).
 * [pass] empties it on the window loop and sends each key on as a window's key would go.
 * A queue that overflows stops the hook until global shortcuts are turned off and on again.
 */
internal class AppGlobalKeys(
    private val config: () -> ControlsConfig,
    private val session: () -> Any?,
    private val send: (Int, Control?, Any?) -> Unit,
    private val drive: (Int, Int, Int) -> Boolean,
    private val changed: () -> Unit,
    private val factory: (GlobalKeyboardCallbacks) -> GlobalKeyboardSource = Platforms.current::globalKeyboard,
) : AutoCloseable {
    private val router = GlobalKeyRouter()
    private val leases = ClientLease()
    val keys = KeyControls(source = config)
    private val pressedByDrive = HashMap<Int, Boolean>()
    private var applied: ControlsConfig? = null
    private var previousSession: Any? = null
    private var source: GlobalKeyboardSource? = null
    @Volatile private var enabled = false
    @Volatile private var ready = false
    @Volatile private var failure: String? = null
    @Volatile private var closed = false
    // Each started source gets the next number; callbacks of an older one do nothing.
    @Volatile private var generation = 0L
    var wake: () -> Unit = {}

    fun owns(key: Int) = enabled && ready && router.owns(key)
    fun state(): Map<String, Any?> = mapOf("enabled" to (enabled && ready), "error" to failure)
    /** A page's renewals keep its lease without waking the loop; only a page taking the focus releases holds. */
    fun focus(client: String, focused: Boolean) {
        if (leases.update(client, focused)) reset()
    }

    fun reset() {
        router.reset()
        wake()
    }

    @Synchronized fun pass(): Double? {
        if (closed) return null
        val now = config()
        releaseOnChange(now)
        if (applied !== now) applyConfig(now)
        if (router.takeOverflow() && enabled) stopOnOverflow()
        if (leases.active()) router.reset()
        deliver()
        // Nothing here is due later: each key, reset and failure wakes the loop, and a saved binding repaints the window.
        return null
    }

    // New bindings or a new session let go of every pressed key and drop the queued ones.
    private fun releaseOnChange(now: ControlsConfig) {
        val sameSession = previousSession === session()
        if (applied === now && sameSession) return
        router.reset()
        releasePressed(sameSession)
        router.drain()
        previousSession = session()
    }

    // The switch turns the source off, or starts it if none runs.
    private fun applyConfig(now: ControlsConfig) {
        applied = now
        enabled = now.globalEnabled
        if (!enabled) stopSource() else if (source == null) startSource()
        changed()
    }

    private fun stopSource() {
        generation++
        source?.close()
        source = null
        ready = false
        failure = null
        router.clear()
    }

    private fun startSource() {
        val callbacks = callbacks(++generation)
        try {
            source = factory(callbacks).also { it.start() }
        } catch (problem: Throwable) {
            callbacks.failed(problem.message ?: "Cannot start global shortcuts")
        }
    }

    // The hook calls these on its own thread.
    private fun callbacks(current: Long) = GlobalKeyboardCallbacks(
        key = { key, phase, mods, background ->
            if (generation == current) {
                // The keyboard's track keys, pinned to their actions, stay with the app that has the focus.
                val global = background && key !in ControlsConfig.PINNED_KEYS
                router.key(key, phase, mods, enabled && ready && global && !leases.active())
                wake()
            }
        },
        reset = { if (generation == current) reset() },
        ready = {
            if (generation == current) {
                ready = true
                failure = null
                changed()
            }
        },
        failed = { problem ->
            if (generation == current) {
                ready = false
                failure = problem
                reset()
                changed()
            }
        },
    )

    // The source stays closed but kept, so it starts again only when the switch goes off and on.
    private fun stopOnOverflow() {
        ready = false
        failure = "Global shortcuts stopped: too many pending keys. Turn the switch off and on to restart."
        generation++
        source?.close()
        releasePressed(previousSession === session())
        router.clear()
        changed()
    }

    // Each queued key goes to drive mode if it takes it, else to its bound action.
    private fun deliver() {
        for ((key, phase, mods) in router.drain()) {
            if (phase == GLFW_PRESS) pressedByDrive[key] = drive(key, phase, mods)
            else if (pressedByDrive[key] == true) drive(key, phase, mods)
            if (pressedByDrive[key] == false) send(key, keys.key(key, phase, mods), previousSession)
            if (phase == GLFW_RELEASE) pressedByDrive.remove(key)
            // An action such as reconnect can invalidate the rest of this batch.
            if (previousSession !== session()) {
                router.reset()
                releasePressed(false)
                break
            }
        }
    }

    private fun releasePressed(deliver: Boolean) {
        for ((key, driving) in pressedByDrive) {
            if (driving) drive(key, GLFW_RELEASE, 0)
            val released = keys.key(key, GLFW_RELEASE, 0)
            if (deliver) send(key, released, previousSession)
        }
        pressedByDrive.clear()
    }

    @Synchronized override fun close() {
        closed = true
        enabled = false
        generation++
        source?.close()
        source = null
        router.reset()
        releasePressed(previousSession === session())
        router.clear()
        wake = {}
    }
}
