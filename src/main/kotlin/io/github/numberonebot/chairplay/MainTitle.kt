package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.mainWindowTitle
import io.github.numberonebot.chairplay.data.BatteryChargingState
import io.github.numberonebot.chairplay.data.Power
import io.github.numberonebot.chairplay.media.VideoWindow
import java.util.concurrent.atomic.AtomicBoolean

// Every piece of a window's title starts with a capital, as the settings pages name things (owner, 2026-12-06).
private const val CONNECTING = "Connecting…"
private const val RECONNECTING = "Reconnecting…"
private const val NOT_CONNECTED = "Not connected"
private const val CLOSING_PREVIOUS = "Closing previous run…"

/**
 * The main [window]'s title: the size of the picture it shows, and, while there is no session to show, where the
 * connection stands and why.
 */
internal class MainTitle(private val window: VideoWindow, private val config: DesktopConfig) {
    private var base = opening(config)
    private var volume: String? = null
    private var battery: String? = null

    /** The iPhone's battery after the size ([batteryNotice]), null for none; told only when it changes. */
    @Synchronized
    fun battery(notice: String?) {
        if (notice == battery) return
        battery = notice
        render()
    }

    @Synchronized
    private fun setBase(title: String) {
        base = title
        render()
    }

    /** Updates only the transient suffix, preserving connection and resolution changes made while it shows. */
    @Synchronized
    fun volumeFeedback(notice: String?) {
        volume = notice
        render()
    }

    private fun render() = window.setTitle(listOfNotNull(base, battery, volume).joinToString(" · "))

    /** Set while Reconnect is under way: the title says it reconnects rather than connects until a session is up. */
    val reconnecting = AtomicBoolean()

    private fun stream() = window.stream ?: WindowSize(config.displayWidth, config.displayHeight)

    /** A session shows: the picture's size alone. */
    fun session() = setBase(mainWindowTitle(stream()))

    /** Connecting, or reconnecting after Reconnect, to a picture of [size]. */
    fun connecting(size: WindowSize = stream()) =
        setBase(mainWindowTitle(size, if (reconnecting.get()) RECONNECTING else CONNECTING))

    /** Reconnect pressed. */
    fun reconnect() {
        reconnecting.set(true)
        connecting()
    }

    fun notConnected() = setBase(mainWindowTitle(stream(), NOT_CONNECTED))

    fun closingPrevious() = setBase(mainWindowTitle(stream(), CLOSING_PREVIOUS))

    companion object {
        /** The title the main window opens with, before anything else is known. */
        fun opening(config: DesktopConfig) = mainWindowTitle(WindowSize(config.displayWidth, config.displayHeight), CONNECTING)
    }
}

/**
 * The iPhone's battery as the title shows it (owner, 2026-12-06): a battery, a bolt beside it on the charger, and its
 * percent; null before the iPhone has told its charge. The title is Windows' own text, so the symbols are characters,
 * drawn in the title's color.
 */
internal fun batteryNotice(power: Power?): String? {
    val percent = power?.batteryPercent ?: return null
    // The charger decides once told: it comes some 20 s before charging starts, stays while the charge holds at 80 %, and
    // unplugged at 100 % is all the iPhone sends, its state left at charged (seen live, 2026-12-06).
    val charging = power.externalChargerConnected
        ?: (power.chargingState == BatteryChargingState.CHARGING || power.chargingState == BatteryChargingState.CHARGED)
    return "🔋" + (if (charging) "⚡" else "") + " $percent%"
}
