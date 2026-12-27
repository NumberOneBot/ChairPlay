package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.mainWindowTitle
import io.github.numberonebot.chairplay.data.BatteryChargingState
import io.github.numberonebot.chairplay.data.Power
import io.github.numberonebot.chairplay.media.VideoWindow
import java.util.concurrent.atomic.AtomicBoolean

// Every piece of a window's title starts with a capital, as the settings pages name things.
private const val CONNECTING = "Connecting…"
private const val RECONNECTING = "Reconnecting…"
private const val NOT_CONNECTED = "Not connected"
private const val CLOSING_PREVIOUS = "Closing previous run…"

/** The main [window]'s title: the picture's size, and the connection's state while no session shows. */
internal class MainTitle(private val window: VideoWindow, private val config: DesktopConfig) {
    private var base = opening(config)
    private var phone = emptyList<String>()

    /** The iPhone's battery and signal after the size ([batteryNotice], [signalNotice]); told only when they change. */
    @Synchronized
    fun phone(notices: List<String>) {
        if (notices == phone) return
        phone = notices
        render()
    }

    @Synchronized
    private fun setBase(title: String) {
        base = title
        render()
    }

    private fun render() = window.setTitle((listOf(base) + phone).joinToString(" · "))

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

/** The iPhone's cellular signal for the title: its bars, 0 to 4; null before they are known. */
internal fun signalNotice(bars: Int?): String? = bars?.let { "📶 $it/4" }

/**
 * The iPhone's battery for the title: a battery, or a bolt while charging, and the percent; null before it is known.
 * The title is Windows' own text, so the symbols are characters in the title's color.
 */
internal fun batteryNotice(power: Power?): String? {
    val percent = power?.batteryPercent ?: return null
    // The charger flag decides, not the charging state. The flag comes some 20 s before charging starts and stays
    // while the charge holds at 80 %. Unplugged at 100 %, the flag is all the iPhone sends; the state stays charged.
    val charging = power.externalChargerConnected
        ?: (power.chargingState == BatteryChargingState.CHARGING || power.chargingState == BatteryChargingState.CHARGED)
    return (if (charging) "⚡" else "🔋") + " $percent%"
}
