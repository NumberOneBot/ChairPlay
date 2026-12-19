package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.ui.UiSessions
import java.util.concurrent.atomic.AtomicReference

/**
 * Updates the app as the phone's link comes and goes.
 *
 * It sets [active] and updates the settings screen [ui], the main [window] and its [title], and the phone's [theme].
 * [sessionChanged] covers the touch, the HUD, and the AltScreen.
 */
internal class SessionListener(
    private val active: AtomicReference<PhoneLink?>,
    private val ui: UiSessions,
    private val window: VideoWindow,
    private val title: MainTitle,
    private val theme: CarPlayTheme,
    private val sessionChanged: () -> Unit,
) {
    /**
     * The connection's link went live ([link]) or ended (null).
     * Main clears a link retired by Reconnect or Disconnect, so its later end changes nothing.
     */
    fun linked(link: PhoneLink?) {
        if (link != null) {
            active.set(link)
            sessionChanged()
            ui.sessionActive()
            title.reconnecting.set(false)
            title.session()
            theme.send(link)
        } else if (active.getAndSet(null) != null) {
            sessionChanged()
            ui.sessionEnded()
            window.clearPicture()
            title.reconnecting.set(true)
            title.connecting()
        }
    }

    /** The phone asked for the car's own screen (the car button), so the settings screen covers the phone's. */
    fun carButton() {
        log("CarPlay asked for ChairPlay's screen (the car button, or Back on its home screen): showing the settings")
        ui.carButton()
    }
}
