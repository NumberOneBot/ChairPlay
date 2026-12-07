package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import io.github.numberonebot.chairplay.PanelTrack
import io.github.numberonebot.chairplay.bluetooth.pairedIphoneName
import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.notifications.IphoneNotice
import io.github.numberonebot.chairplay.notifications.IphoneNotices
import io.github.numberonebot.chairplay.input.GlobalKeyboardSource
import io.github.numberonebot.chairplay.platform.Bluetooth
import io.github.numberonebot.chairplay.platform.DesktopShell
import io.github.numberonebot.chairplay.platform.Feature
import io.github.numberonebot.chairplay.platform.Firewall
import io.github.numberonebot.chairplay.platform.GameBridge
import io.github.numberonebot.chairplay.platform.HardwareVideo
import io.github.numberonebot.chairplay.platform.KeepAliveTuning
import io.github.numberonebot.chairplay.platform.LocationSource
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.OneCopyClaim
import io.github.numberonebot.chairplay.platform.PcNetwork
import io.github.numberonebot.chairplay.platform.Platform
import io.github.numberonebot.chairplay.platform.SystemAudio
import io.github.numberonebot.chairplay.platform.WindowHooks
import io.github.numberonebot.chairplay.ui.WebViewBackend
import io.github.numberonebot.chairplay.update.UpdateResult
import io.github.numberonebot.chairplay.update.UpdateToast
import java.nio.file.Path
import org.bytedeco.ffmpeg.global.avutil.AV_HWDEVICE_TYPE_D3D11VA
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_D3D11

/** Windows, through today's adapters; each is made the first time it is asked for, so none loads its DLLs before. */
internal class WindowsPlatform : Platform {
    override val id get() = "windows"
    // Without the iPhone's notifications until the iPhone takes the LE pairing again: iOS 27.2.1 refuses a pairing the PC
    // starts (owner, 2026-12-06; desktop-docs/2026-12-06-le-pairing-handoff.md). The code stays; this line turns it on.
    override val features get() = Feature.entries.toSet() - Feature.IPHONE_NOTIFICATIONS
    // The shell is the first thing a run asks for, before any window: the app ID goes with it.
    override val shell: DesktopShell by lazy {
        runCatching { WindowsToast.claimAppId() }.onFailure { log("app ID not set: $it") }
        WindowsShell()
    }
    override val oneCopy: OneCopyClaim by lazy { OneCopyClaim { name, timeoutMillis -> NamedMutex.claim("Local\\$name", timeoutMillis) } }
    override val keepAlive: KeepAliveTuning by lazy { WinsockKeepAlive() }
    override val location: LocationSource by lazy { WindowsLocation }
    override val firewall: Firewall by lazy { WindowsFirewall() }
    override val network: PcNetwork by lazy { WindowsNetwork() }
    override val bluetooth: Bluetooth by lazy { WindowsBluetooth }
    override val audio: SystemAudio by lazy { WindowsAudio() }
    override val video: HardwareVideo? by lazy {
        HardwareVideo(AV_HWDEVICE_TYPE_D3D11VA, AV_PIX_FMT_D3D11, "D3D11", "D3D11VA")
    }
    override val windowHooks: WindowHooks by lazy { WindowsWindowHooks() }
    override val bridge: GameBridge by lazy { WindowsGameBridge }

    override fun trayIcon(tooltip: String, clicked: () -> Unit, menu: () -> List<List<MenuItem>>): AutoCloseable =
        WindowsTray(tooltip, clicked, menu)

    override fun globalKeyboard(callbacks: GlobalKeyboardCallbacks): GlobalKeyboardSource = WindowsRawKeyboard(callbacks)

    override fun webView(userData: Path, debug: Boolean): WebViewBackend = WindowsWebView(userData, debug)

    override fun updateDialog(result: UpdateResult): Boolean = WindowsUpdateDialog.show(result)

    override fun updateToast(toast: UpdateToast) = WindowsToast.show(toast)

    override fun joystickButtons(guid: String): Int? = windowsJoystickButtons(guid)

    override fun callNotice(notice: io.github.numberonebot.chairplay.CallNotice) = WindowsToast.show(notice)

    override fun iphoneNotice(notice: IphoneNotice) = WindowsToast.show(notice)

    override fun iphoneNotifications(shown: () -> Boolean, noticed: (IphoneNotice) -> Unit, status: (String) -> Unit): AutoCloseable =
        WindowsAncs(status) { write ->
            fun toast(what: String, action: () -> Unit) = runCatching(action).onFailure { log("iPhone notification not $what: $it") }
            val show = { notice: IphoneNotice -> if (shown()) toast("shown") { WindowsToast.show(notice).also { noticed(notice) } } }
            IphoneNotices(write, show, { uid -> toast("removed") { WindowsToast.removeIphoneNotice(uid) } })
        }.apply { start() }

    override fun mediaPanel(window: Long, pressed: (String) -> Unit): ((PanelTrack?) -> Unit)? =
        WindowsMediaPanel.open(window, pressed)?.let { panel -> panel::show }

    override fun pairIphone(): Int = WindowsIphonePairing.pair().also { if (it == 0) WindowsAncs.running?.reopen() }

    override fun unpairIphone() {
        WindowsIphonePairing.unpair(pairedIphoneName(WindowsBluetooth.pairedDevices(), null))
        WindowsAncs.running?.reopen()
    }

    override fun openFile(title: String, filterName: String, patterns: List<String>, folder: Path): Path? =
        WindowsOpenFile.show(title, filterName, patterns, folder)
}
