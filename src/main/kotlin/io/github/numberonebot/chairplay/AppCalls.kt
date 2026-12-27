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
 * Draws attention to the CarPlay window for calls, navigation prompts, and notifications.
 *
 * The taskbar button [flash]es:
 *  - while a call rings or the music is ducked for a prompt, one flash for both;
 *  - for a few seconds per notification, with flashOnNotification on, ended by [afterNoticeFlash].
 * A call or notification also brings the window forward with frontOnCall or frontOnNotification on in [behavior].
 * Windows stops the flash once the window is in front.
 */
class PhoneAlert(
    private val flash: (Boolean) -> Unit,
    private val bringForward: () -> Unit,
    private val behavior: () -> WindowBehavior,
    private val afterNoticeFlash: (() -> Unit) -> Unit = {},
) {
    private enum class Reason { RINGING, DUCKED }

    private val lasting = HashSet<Reason>()

    // Counts notification flashes: only the latest one's timer stops the flash.
    private var noticeFlash = 0

    /** The iPhone's calls as they are now. */
    @Synchronized
    fun calls(now: List<Call>) =
        setReason(Reason.RINGING, now.any { it.status == CallStatus.RINGING && it.direction != CallDirection.OUTGOING }) { frontOnCall }

    /**
     * duckAudio (true) and unduckAudio (false).
     *
     * A prompt never brings the window forward: it would take the focus every few minutes.
     */
    @Synchronized
    fun ducked(on: Boolean) = setReason(Reason.DUCKED, on) { false }

    /**
     * An iPhone notification popped up.
     * shortcut: a ring or duck ending meanwhile stops its flash sooner; give it a reason of its own if that matters.
     */
    @Synchronized
    fun noticed() {
        if (lasting.isEmpty() && setting { flashOnNotification }) {
            val mine = ++noticeFlash
            flash(true)
            afterNoticeFlash { synchronized(this) { if (mine == noticeFlash && lasting.isEmpty()) flash(false) } }
        }
        if (setting { frontOnNotification }) bringForward()
    }

    private fun setReason(reason: Reason, on: Boolean, front: WindowBehavior.() -> Boolean) {
        if (on == reason in lasting) return
        val was = lasting.isNotEmpty()
        if (on) lasting += reason else lasting -= reason
        if (lasting.isNotEmpty() != was) flash(lasting.isNotEmpty())
        if (on && setting(front)) bringForward()
    }

    // A settings file that can't be read leaves the setting off.
    private fun setting(read: WindowBehavior.() -> Boolean) = runCatching { behavior().read() }.getOrDefault(false)
}

// How long a notification flashes the taskbar button.
private const val NOTICE_FLASH_SECONDS = 3L

/**
 * Acts on the iPhone's data besides its screens.
 *
 *  - The controls window's page follows [playing] and Siri listening.
 *  - Calls, ducks, and notifications flash the CarPlay [window] or bring it forward, by [behavior] ([PhoneAlert]).
 *  - Notifications (Bluetooth LE) and messages (the classic pairing of [iphoneAddress]) show as Windows' own.
 *    Both need window.iphone.notifications on, and come with or without a session.
 *  - The signal and the battery show in the window's [title], by [behavior]; games get the [signal] too.
 *  - The track shows in Windows' media panel; its buttons [press] the controls window's ("media.next").
 */
internal fun watchPhoneData(
    carPlay: CarPlayProtocol,
    playing: () -> Boolean,
    controlsChanged: () -> Unit,
    window: VideoWindow,
    inFront: () -> Boolean,
    press: (String) -> Unit,
    title: (List<String>) -> Unit,
    signal: (Int?) -> Unit,
    iphoneAddress: () -> String?,
    behavior: () -> WindowBehavior,
) {
    // Tied to the CarPlay window when the first track comes, once the window is open.
    var mediaPanel: ((PanelTrack?) -> Unit)? = null
    val nowPlaying = NowPlayingPanel { track ->
        mediaPanel = mediaPanel ?: window.commands.nativeWindow.takeIf { it != 0L }
            ?.let { runCatching { Platforms.current.mediaPanel(it, press) }.onFailure { log("media panel: $it") }.getOrNull() }
        mediaPanel?.invoke(track)
    }
    val wasPlaying = AtomicBoolean()
    val later = Executors.newSingleThreadScheduledExecutor { Thread(it, "call-notices").apply { isDaemon = true } }
    val alert = PhoneAlert(window.commands::flash, { window.setShown(true) }, behavior) { stop ->
        later.schedule(stop, NOTICE_FLASH_SECONDS, TimeUnit.SECONDS)
    }
    // Read the title's notices each second so a switch change shows at once; the iPhone may send nothing for minutes.
    // The title hears only of changes.
    later.scheduleWithFixedDelay({
        runCatching {
            val now = behavior()
            val phone = carPlay.bus.snapshot()
            title(listOfNotNull(
                if (now.titleSignal) signalNotice(phone.communications?.signalStrength) else null,
                if (now.titleBattery) batteryNotice(phone.power) else null,
            ))
        }
    }, 1, 1, TimeUnit.SECONDS)
    carPlay.onDucked = alert::ducked
    // Repaint the controls window so the Siri key lights up while Siri listens.
    carPlay.onVoiceListening = { controlsChanged() }
    if (Feature.IPHONE_NOTIFICATIONS in Platforms.current.features) runCatching {
        Platforms.current.iphoneNotifications({ behavior().iphoneNotifications }, { if (it.popup) alert.noticed() }, IphoneLink.app::reported)
    }.onFailure { log("iPhone notifications not started: $it") }
    // Messages come over the classic pairing, under the same switches as notifications.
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
        if (event is PhoneDataEvent.CommunicationsChanged) signal(event.communications?.signalStrength)
        if (event is PhoneDataEvent.CallChanged) {
            alert.calls(event.calls)
            calls.calls(event.calls)
        }
        // A session that ends takes its calls along.
        if (event is PhoneDataEvent.Cleared) {
            signal(null)
            alert.calls(emptyList())
            calls.cleared()
        }
    }
}
