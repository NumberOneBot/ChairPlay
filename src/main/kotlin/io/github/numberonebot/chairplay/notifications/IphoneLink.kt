package io.github.numberonebot.chairplay.notifications

import io.github.numberonebot.chairplay.platform.Feature
import io.github.numberonebot.chairplay.platform.Platforms
import kotlin.concurrent.thread

/**
 * The iPhone's Bluetooth LE side as the pages show it: notifications, pairing, and Forget.
 *
 * [reported] takes the notifications channel's status. Forget's "pair it again" lasts until Pair has paired.
 * [pair] pairs the iPhone over LE (0 is paired) and [unpair] removes its pairing on this PC.
 * Pair runs through [run], as the iPhone's prompt waits for its user.
 */
internal class IphoneLink(
    private val pair: () -> Int,
    private val unpair: () -> Unit,
    private val run: (() -> Unit) -> Unit = { task -> thread(isDaemon = true, name = "iphone-pairing") { task() } },
    /** Whether the system has the notifications (Feature.IPHONE_NOTIFICATIONS): without them the pages get none of this. */
    private val shown: () -> Boolean = { true },
) {
    /** Tells the pages that something here changed. */
    @Volatile var changed: () -> Unit = {}

    @Volatile private var notifications: String? = null
    @Volatile private var pairing: String? = null
    @Volatile private var pairAgain = false
    @Volatile private var messages: String? = null

    /** The fields of the pages' setup state: notifications, pairing, pairAgain, and the messages' own state. */
    fun fields(): Map<String, Any?> =
        (if (shown()) mapOf("notifications" to notifications, "pairing" to pairing, "pairAgain" to pairAgain) else emptyMap()) +
            ("messages" to messages)

    /** The messages' sessions over the plain pairing ([IphoneMessages]) say how they are: receiving, forbidden, or null. */
    fun messages(status: String?) {
        if (status == messages) return
        messages = status
        changed()
    }

    /** Pair pressed; false while the iPhone still asks about the one before. */
    @Synchronized
    fun pair(): Boolean {
        if (pairing == ASKING) return false
        pairing = ASKING
        changed()
        run {
            val paired = runCatching(pair).getOrDefault(-1) == 0
            pairing = if (paired) null else FAILED
            if (paired) pairAgain = false
            changed()
        }
        return true
    }

    /** Forget pressed: the pairing on this PC goes, and the iPhone, which keeps its own, has to forget this PC too. */
    fun forgotten() {
        runCatching(unpair)
        pairAgain = true
        changed()
    }

    /** The notifications' channel says how it is: receiving, out-of-reach, or unpaired. */
    fun reported(status: String) {
        if (status == notifications) return
        notifications = status
        changed()
    }

    companion object {
        private const val ASKING = "asking"
        private const val FAILED = "failed"

        /** The app's one: the notifications' channel reports to it, the pages read it. */
        val app: IphoneLink by lazy {
            IphoneLink({ Platforms.current.pairIphone() }, { Platforms.current.unpairIphone() }) {
                Feature.IPHONE_NOTIFICATIONS in Platforms.current.features
            }
        }
    }
}
