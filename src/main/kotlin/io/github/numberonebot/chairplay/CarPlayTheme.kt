package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.Theme
import io.github.numberonebot.chairplay.media.nightMode
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.ExecutorService
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** How often display.theme=system looks at the system's theme. */
private const val THEME_POLL_SECONDS = 5L

/**
 * Tells the iPhone whether CarPlay looks light or dark, like a car's headlights do.
 *
 *  - A new session gets it at once ([send]); a theme saved on the CarPlay page applies live ([saved]).
 *  - With display.theme=system, [watch] polls the system's theme ([systemDark]) and follows it.
 *  - A game's look ([game]) replaces the system's while the game gives one.
 * Sends go through [touchSender] to the [active] link.
 */
internal class CarPlayTheme(
    theme: Theme,
    watch: ScheduledExecutorService,
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val systemDark: () -> Boolean? = Platforms.current.shell::appsDark,
) {
    // Set from the session thread, the window loop and the page, and read by the watch thread.
    private val theme = AtomicReference(theme)
    private val gameDark = AtomicReference<Boolean?>()
    private val lastNight = AtomicReference<Boolean?>()

    init {
        watch.scheduleWithFixedDelay({
            val link = active()
            if (link != null && gameDark.get() == null && this.theme.get() == Theme.SYSTEM && night() != lastNight.get()) {
                send(link)
            }
        }, THEME_POLL_SECONDS, THEME_POLL_SECONDS, TimeUnit.SECONDS)
    }

    /**
     * The look the theme calls for now; null leaves it to the phone.
     * A game's look (a truck's low beams) applies only while the theme is System; Light, Dark and Phone keep theirs.
     */
    private fun night(): Boolean? = theme.get().let { set ->
        (if (set == Theme.SYSTEM) gameDark.get() else null) ?: nightMode(set, systemDark)
    }

    /** Tells [link]'s phone the look the game or the theme calls for now. */
    fun send(link: PhoneLink) {
        val night = night() ?: return
        lastNight.set(night)
        touchSender.execute { log("CarPlay theme ${if (night) "dark" else "light"} sent=${link.nightMode(night)}") }
    }

    /** The game's look (telemetry bits 11 and 12), or null when it gives it back; sent when it changes. */
    fun game(dark: Boolean?) {
        gameDark.set(dark)
        val link = active() ?: return
        if (night() != lastNight.get()) send(link)
    }

    /** A saved display.theme ([value]) applies to the running session at once. */
    fun saved(value: String) {
        theme.set(Theme.entries.firstOrNull { it.name.lowercase() == value.trim().lowercase() } ?: Theme.SYSTEM)
        active()?.let(::send)
    }
}
