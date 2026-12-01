package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.carplay.CarPlayProtocol
import io.github.numberonebot.chairplay.config.WindowBehavior
import io.github.numberonebot.chairplay.data.PhoneDataEvent
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What the iPhone tells the desktop of: an incoming call ringing, the music ducked while it speaks (a navigation
 * prompt), and a notification: its sound ([NotificationSound]) or Siri reading it (owner, 2026-12-01). The CarPlay window's taskbar
 * button [flash]es while any lasts, one flash for all, and the window comes forward ([bringForward]) as one starts,
 * with its own switch on ([frontOnCall], [frontOnNotification]); a navigation prompt's has none. Windows stops the flash too once the
 * window is in front.
 */
class PhoneAlert(
    private val flash: (Boolean) -> Unit,
    private val bringForward: () -> Unit,
    private val frontOnCall: () -> Boolean,
    private val frontOnNotification: () -> Boolean = { false },
) {
    private enum class Reason { RINGING, DUCKED, SPEAKING, NOTIFIED }

    private val lasting = HashSet<Reason>()

    /** The iPhone's calls as they are now. */
    @Synchronized
    fun calls(now: List<Call>) =
        told(Reason.RINGING, now.any { it.status == CallStatus.RINGING && it.direction != CallDirection.OUTGOING }, frontOnCall)

    /** duckAudio (true) and unduckAudio (false). */
    @Synchronized
    // No switch brings the window forward for it: every few minutes it would take the focus (owner, 2026-12-01).
    fun ducked(on: Boolean) = told(Reason.DUCKED, on) { false }

    /**
     * Siri's stream open (true) or closed (false): with CarPlay's announcements on, a message comes as her reading it, so
     * a notification, by its switch; Siri called up by hand counts too (owner, 2026-12-01).
     */
    @Synchronized
    fun speaking(on: Boolean) = told(Reason.SPEAKING, on, frontOnNotification)

    /** A notification's sound started (true) or stopped (false). */
    @Synchronized
    fun notified(on: Boolean) = told(Reason.NOTIFIED, on, frontOnNotification)

    private fun told(reason: Reason, on: Boolean, front: () -> Boolean) {
        if (on == reason in lasting) return
        val was = lasting.isNotEmpty()
        if (on) lasting += reason else lasting -= reason
        if (lasting.isNotEmpty() != was) flash(lasting.isNotEmpty())
        if (on && runCatching(front).getOrDefault(false)) bringForward()
    }
}

/**
 * What the app does with the iPhone's messages besides its screens: the controls window's page follows [playing]
 * (pause or play), and an incoming call or a duck flashes the CarPlay [window]'s taskbar button and, with its switch in
 * [behavior] on, brings the window forward ([PhoneAlert]).
 */
internal fun watchPhoneData(
    carPlay: CarPlayProtocol,
    playing: () -> Boolean,
    controlsChanged: () -> Unit,
    window: VideoWindow,
    inFront: () -> Boolean,
    behavior: () -> WindowBehavior,
) {
    val wasPlaying = AtomicBoolean()
    val alert = PhoneAlert(
        window.commands::flash, { window.setShown(true) },
        { behavior().frontOnCall }, { behavior().frontOnNotification },
    )
    val later = Executors.newSingleThreadScheduledExecutor { Thread(it, "notification-sound").apply { isDaemon = true } }
    val notification = NotificationSound({ millis, task -> later.schedule(task, millis, TimeUnit.MILLISECONDS) }, alert::notified)
    carPlay.onDucked = { on ->
        notification.ducked(on)
        alert.ducked(on)
    }
    carPlay.onAltSound = notification::sound
    carPlay.onSiri = { on ->
        notification.speaking(on)
        alert.speaking(on)
    }
    // Each incoming call's notice in Windows' notifications, shown off the data's thread.
    val calls = CallNotices({ notice ->
        later.execute { runCatching { Platforms.current.callNotice(notice) }.onFailure { log("call notice not shown: $it") } }
    }, inFront, { behavior().frontOnCall })
    carPlay.bus.addListener { event ->
        val now = playing()
        if (wasPlaying.getAndSet(now) != now) controlsChanged()
        // A session gone takes its calls along.
        if (event is PhoneDataEvent.CallChanged) {
            alert.calls(event.calls)
            calls.calls(event.calls)
        }
        if (event is PhoneDataEvent.Cleared) {
            alert.calls(emptyList())
            calls.cleared()
        }
    }
}
