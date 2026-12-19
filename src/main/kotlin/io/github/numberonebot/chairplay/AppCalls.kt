package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.carplay.CarPlayProtocol
import io.github.numberonebot.chairplay.config.WindowBehavior
import io.github.numberonebot.chairplay.data.PhoneDataEvent
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.bluetooth.connectedIphoneAddress
import io.github.numberonebot.chairplay.notifications.IphoneLink
import io.github.numberonebot.chairplay.notifications.IphoneMessages
import io.github.numberonebot.chairplay.platform.Feature
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What the iPhone tells the desktop of: an incoming call ringing, the music ducked while it speaks (a navigation
 * prompt), and a notification over Bluetooth LE (owner, 2026-12-05). The CarPlay window's taskbar button [flash]es while
 * a call rings or a duck lasts, one flash for all, and with its switch on ([flashOnNotification]) a notification's few
 * seconds, ended by [afterNoticeFlash]; the window comes forward ([bringForward]) as a call or a notification comes,
 * with its own switch on ([frontOnCall], [frontOnNotification]); a navigation prompt's has none. Windows stops the flash
 * once the window is in front.
 */
class PhoneAlert(
    private val flash: (Boolean) -> Unit,
    private val bringForward: () -> Unit,
    private val frontOnCall: () -> Boolean,
    private val frontOnNotification: () -> Boolean = { false },
    private val flashOnNotification: () -> Boolean = { false },
    private val afterNoticeFlash: (() -> Unit) -> Unit = {},
) {
    private enum class Reason { RINGING, DUCKED }

    private val lasting = HashSet<Reason>()

    // The latest notification's flash: only its time ending stops the flash.
    private var noticeFlash = 0

    /** The iPhone's calls as they are now. */
    @Synchronized
    fun calls(now: List<Call>) =
        told(Reason.RINGING, now.any { it.status == CallStatus.RINGING && it.direction != CallDirection.OUTGOING }, frontOnCall)

    /** duckAudio (true) and unduckAudio (false). */
    @Synchronized
    // No switch brings the window forward for it: every few minutes it would take the focus (owner, 2026-12-01).
    fun ducked(on: Boolean) = told(Reason.DUCKED, on) { false }

    /**
     * An iPhone notification popped up: with its switch on, the button flashes for a few seconds (owner, 2026-12-06).
     * shortcut: a ring or duck ending meanwhile stops it sooner; a reason of its own if that matters.
     */
    @Synchronized
    fun noticed() {
        if (lasting.isEmpty() && runCatching(flashOnNotification).getOrDefault(false)) {
            val mine = ++noticeFlash
            flash(true)
            afterNoticeFlash { synchronized(this) { if (mine == noticeFlash && lasting.isEmpty()) flash(false) } }
        }
        if (runCatching(frontOnNotification).getOrDefault(false)) bringForward()
    }

    private fun told(reason: Reason, on: Boolean, front: () -> Boolean) {
        if (on == reason in lasting) return
        val was = lasting.isNotEmpty()
        if (on) lasting += reason else lasting -= reason
        if (lasting.isNotEmpty() != was) flash(lasting.isNotEmpty())
        if (on && runCatching(front).getOrDefault(false)) bringForward()
    }
}

// How long a notification flashes the taskbar button, its switch on (owner, 2026-12-06: a few seconds).
private const val NOTICE_FLASH_SECONDS = 3L

/**
 * What the app does with the iPhone's messages besides its screens: the controls window's page follows [playing]
 * (pause or play) and Siri listening, and an incoming call, a duck, or a notification flashes the CarPlay [window]'s taskbar button and,
 * with its switch in [behavior] on, brings the window forward ([PhoneAlert]). The iPhone's notifications come over
 * Bluetooth LE, with a session or without one, shown as Windows' own while window.iphone.notifications is on; its
 * messages, over the plain pairing of the iPhone at [iphoneAddress] (or the one paired), the same way. The session's track shows in Windows' media panel, its buttons [press]ing the controls window's ("media.next").
 */
internal fun watchPhoneData(
    carPlay: CarPlayProtocol,
    playing: () -> Boolean,
    controlsChanged: () -> Unit,
    window: VideoWindow,
    inFront: () -> Boolean,
    press: (String) -> Unit,
    battery: (String?) -> Unit,
    iphoneAddress: () -> String?,
    behavior: () -> WindowBehavior,
) {
    // Tied to the CarPlay window as its first track comes, once the window is open (owner, 2026-12-06).
    var mediaPanel: ((PanelTrack?) -> Unit)? = null
    val nowPlaying = NowPlayingPanel { track ->
        mediaPanel = mediaPanel ?: window.commands.nativeWindow.takeIf { it != 0L }
            ?.let { runCatching { Platforms.current.mediaPanel(it, press) }.onFailure { log("media panel: $it") }.getOrNull() }
        mediaPanel?.invoke(track)
    }
    val wasPlaying = AtomicBoolean()
    val later = Executors.newSingleThreadScheduledExecutor { Thread(it, "call-notices").apply { isDaemon = true } }
    val alert = PhoneAlert(
        window.commands::flash, { window.setShown(true) },
        { behavior().frontOnCall }, { behavior().frontOnNotification }, { behavior().flashOnNotification },
        { stop -> later.schedule(stop, NOTICE_FLASH_SECONDS, TimeUnit.SECONDS) },
    )
    // The battery in the title, read each second: the switch and the charge show within one, though the iPhone may send
    // nothing for minutes (the title is told only of changes).
    later.scheduleWithFixedDelay({
        runCatching { battery(if (behavior().titleBattery) batteryNotice(carPlay.bus.snapshot().power) else null) }
    }, 1, 1, TimeUnit.SECONDS)
    carPlay.onDucked = alert::ducked
    // The Siri key lights while Siri listens (owner, 2026-12-19).
    carPlay.siri.onChanged = { controlsChanged() }
    if (Feature.IPHONE_NOTIFICATIONS in Platforms.current.features) runCatching {
        Platforms.current.iphoneNotifications({ behavior().iphoneNotifications }, { if (it.popup) alert.noticed() }, IphoneLink.app::reported)
    }.onFailure { log("iPhone notifications not started: $it") }
    // The messages, over the plain pairing, under the same switches (owner, 2026-12-07).
    if (Feature.IPHONE_MESSAGES in Platforms.current.features) {
        IphoneMessages(
            Platforms.current.bluetooth,
            { connectedIphoneAddress(Platforms.current.bluetooth.pairedDevices(), iphoneAddress()) },
            { notice ->
                if (behavior().iphoneNotifications) {
                    runCatching { Platforms.current.iphoneNotice(notice) }.onFailure { log("iPhone message not shown: $it") }
                    alert.noticed()
                }
            },
            IphoneLink.app::messages,
        ).start()
    }
    // Each incoming call's notice in Windows' notifications, shown off the data's thread.
    val calls = CallNotices({ notice ->
        later.execute { runCatching { Platforms.current.callNotice(notice) }.onFailure { log("call notice not shown: $it") } }
    }, inFront, { behavior().frontOnCall })
    carPlay.bus.addListener { event ->
        val now = playing()
        if (wasPlaying.getAndSet(now) != now) controlsChanged()
        if (event is PhoneDataEvent.NowPlayingChanged || event is PhoneDataEvent.ArtworkChanged || event is PhoneDataEvent.Cleared) {
            nowPlaying.changed(carPlay.bus.snapshot())
        }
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
