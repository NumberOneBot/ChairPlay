package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*

data class GlobalKeyEvent(val key: Int, val action: Int, val mods: Int)

/** Owns each global key press from down to up; native callbacks only queue keys, never run app actions. */
class GlobalKeyRouter {
    private val down = HashMap<Int, Boolean>()
    private val globalPresses = HashSet<Int>()
    private val queue = ArrayDeque<GlobalKeyEvent>()
    private var overflow = false

    @Synchronized fun key(key: Int, action: Int, mods: Int, background: Boolean) {
        if (action == GLFW_PRESS && key !in down) {
            down[key] = background && mods and GLFW_MOD_SUPER == 0 && down.values.count { it } < 64
            if (down[key] == true) globalPresses.add(key)
        }
        val owned = down[key] == true
        if (action == GLFW_RELEASE) { down.remove(key); globalPresses.remove(key) }
        if (!owned) return
        if (queue.size >= 128) {
            overflow = true
            reset()
            if (action == GLFW_RELEASE) queue.addLast(GlobalKeyEvent(key, GLFW_RELEASE, 0))
            return
        }
        queue.addLast(GlobalKeyEvent(key, action, mods))
    }

    @Synchronized fun owns(key: Int): Boolean = key in globalPresses
    @Synchronized fun takeOverflow(): Boolean = overflow.also { overflow = false }
    @Synchronized fun clear() { down.clear(); globalPresses.clear(); queue.clear(); overflow = false }

    /** Drop pending actions, release owned holds, and ignore repeats until each physical key comes up. */
    @Synchronized fun reset() {
        val releases = queue.filter { it.action == GLFW_RELEASE }.associateBy { it.key }.toMutableMap()
        down.filterValues { it }.keys.forEach { releases[it] = GlobalKeyEvent(it, GLFW_RELEASE, 0) }
        queue.clear()
        queue.addAll(releases.values)
        down.replaceAll { _, _ -> false }
    }

    @Synchronized fun drain(): List<GlobalKeyEvent> = queue.toList().also { queue.clear() }
}

/**
 * Short leases that clients renew through the local API while they hold something.
 *
 * A focused page holds the keyboard, an app the tray. Each lease runs out 2 s after its last renewal,
 * so a client that crashes or quits holds nothing for long.
 */
class ClientLease(private val nanoTime: () -> Long = System::nanoTime) {
    private val clients = LinkedHashMap<String, Long>()

    /** Renews [client]'s lease while [held], or ends it. True when it just took one: it had none, or its own ran out. */
    @Synchronized fun update(client: String, held: Boolean): Boolean {
        active()
        if (!held) { clients.remove(client); return false }
        val taken = client !in clients
        if (taken && clients.size >= 32) clients.remove(clients.keys.first())
        clients[client] = nanoTime() + 2_000_000_000L
        return taken
    }
    @Synchronized fun active(): Boolean {
        val now = nanoTime()
        clients.entries.removeIf { it.value <= now }
        return clients.isNotEmpty()
    }
}
