package io.github.numberonebot.chairplay.platform.macos

import io.github.numberonebot.chairplay.bridge.FrameSink
import io.github.numberonebot.chairplay.bridge.TelemetrySource
import io.github.numberonebot.chairplay.config.AreaRect
import io.github.numberonebot.chairplay.config.ScreenArea
import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import io.github.numberonebot.chairplay.input.GlobalKeyboardSource
import io.github.numberonebot.chairplay.log.AppLog
import io.github.numberonebot.chairplay.media.DefaultAudioDevices
import io.github.numberonebot.chairplay.media.apac.SpatialDevice
import io.github.numberonebot.chairplay.network.EthernetAdapter
import io.github.numberonebot.chairplay.network.WlanConnection
import io.github.numberonebot.chairplay.platform.Bluetooth
import io.github.numberonebot.chairplay.platform.CloseWatch
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.DesktopShell
import io.github.numberonebot.chairplay.platform.Feature
import io.github.numberonebot.chairplay.platform.Firewall
import io.github.numberonebot.chairplay.platform.GameBridge
import io.github.numberonebot.chairplay.platform.HardwareVideo
import io.github.numberonebot.chairplay.platform.KeepAliveTuning
import io.github.numberonebot.chairplay.platform.LocationResult
import io.github.numberonebot.chairplay.platform.LocationSource
import io.github.numberonebot.chairplay.platform.OneCopyClaim
import io.github.numberonebot.chairplay.platform.OutputDevice
import io.github.numberonebot.chairplay.platform.PairedDevice
import io.github.numberonebot.chairplay.platform.PcNetwork
import io.github.numberonebot.chairplay.platform.Platform
import io.github.numberonebot.chairplay.platform.RfcommLink
import io.github.numberonebot.chairplay.platform.SpatialOutputs
import io.github.numberonebot.chairplay.platform.SystemAudio
import io.github.numberonebot.chairplay.platform.SystemPage
import io.github.numberonebot.chairplay.platform.TitleBarLook
import io.github.numberonebot.chairplay.platform.WindowHooks
import io.github.numberonebot.chairplay.ui.FirewallStatus
import io.github.numberonebot.chairplay.ui.WebViewBackend
import io.github.numberonebot.chairplay.update.UpdateResult
import io.github.numberonebot.chairplay.update.UpdateToast
import java.io.Closeable
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.file.Path
import java.util.UUID

/** macOS, chosen for a Mac but not ready: every use of it throws [notReady]'s exception. */
internal class MacPlatform : Platform {
    override val id = "macos"
    override val features = emptySet<Feature>()
    override val shell: DesktopShell = MacShell
    override val oneCopy: OneCopyClaim = MacOneCopy
    override val keepAlive: KeepAliveTuning = MacKeepAlive
    override val location: LocationSource = MacLocation
    override val firewall: Firewall = MacFirewall
    override val network: PcNetwork = MacNetwork
    override val bluetooth: Bluetooth = MacBluetooth
    override val audio: SystemAudio = MacAudio
    override val video: HardwareVideo? get() = notReady()
    override val windowHooks: WindowHooks = MacWindows
    override val bridge: GameBridge = MacBridge

    override fun trayIcon(tooltip: String, clicked: () -> Unit, menu: () -> List<List<MenuItem>>): AutoCloseable = notReady()

    override fun globalKeyboard(callbacks: GlobalKeyboardCallbacks): GlobalKeyboardSource = notReady()

    override fun webView(userData: Path, debug: Boolean): WebViewBackend = notReady()

    override fun updateDialog(result: UpdateResult): Boolean = notReady()

    override fun updateToast(toast: UpdateToast): Unit = notReady()

    override fun openFile(title: String, filterName: String, patterns: List<String>, folder: Path): Path? = notReady()
}

private object MacWindows : WindowHooks {
    override fun nativeHandle(window: Long): Long = notReady()

    override fun paintTitleBar(window: Long, dialog: Boolean) = notReady()
    override fun titleBarLook(window: Long, look: TitleBarLook) = notReady()
    override fun titleBarGround(window: Long): Int? = notReady()

    override fun watchClose(window: Long): CloseWatch = notReady()

    override fun dragByPicture(window: Long) = notReady()

    override fun mediaKeys(window: Long, key: (key: Int, action: Int, mods: Int) -> Unit) = notReady()

    override fun flash(window: Long, on: Boolean) = notReady()

    override fun placeFullscreen(window: Long, area: ScreenArea, topmost: Boolean) = notReady()

    override fun menu(window: Long, items: List<MenuItem>) = notReady()
}

private object MacBridge : GameBridge {
    override val frames: FrameSink = MacFrames
    override val telemetry: TelemetrySource = MacTelemetry
}

private object MacFrames : FrameSink {
    override fun announce(uiPort: Int, version: String): String? = notReady()

    override fun open(): String? = notReady()

    override fun publish(bgra: ByteBuffer, width: Int, height: Int, safe: AreaRect): String? = notReady()

    override fun state(state: Int) = notReady()

    override fun close() = notReady()

    override fun screen(screen: Int) = notReady()
}

private object MacTelemetry : TelemetrySource {
    override fun open(): String? = notReady()

    override fun read(into: ByteBuffer): Boolean = notReady()

    override fun close() = notReady()
}

private object MacSpatial : SpatialOutputs {
    override fun devices(): List<OutputDevice> = notReady()

    override fun defaultDevice(): OutputDevice = notReady()

    override fun open(deviceId: String?, channels: Int): SpatialDevice = notReady()
}

private object MacAudio : SystemAudio {
    override fun defaultDevices(): DefaultAudioDevices = notReady()

    override val spatial: SpatialOutputs = MacSpatial
}

private object MacBluetooth : Bluetooth {
    override fun radioAddress(): String = notReady()

    override fun pairedDevices(): List<PairedDevice> = notReady()

    override fun connectRfcomm(address: String, service: UUID): RfcommLink = notReady()
}

private object MacFirewall : Firewall {
    override fun check(port: Int, uiPort: Int?, log: AppLog): FirewallStatus = notReady()

    override fun status(uiPort: Int?): FirewallStatus = notReady()

    override fun hint(port: Int, uiPort: Int?): String = notReady()

    override fun addRules(commands: String): Boolean = notReady()
}

private object MacNetwork : PcNetwork {
    override fun wifiConnections(): List<WlanConnection> = notReady()

    override fun ethernetAdapters(): List<EthernetAdapter> = notReady()

    override fun physicalAddresses(): List<InetAddress> = notReady()
}

private object MacShell : DesktopShell {
    override fun systemName(): String = notReady()

    override fun appsDark(): Boolean? = notReady()

    override fun dataDirectory(): Path = notReady()

    override fun showError(text: String) = notReady()

    override fun openInBrowser(url: String) = notReady()

    override fun openCommand(target: String): List<String> = notReady()

    override fun textFileCommand(file: Path): List<String> = notReady()

    override fun systemPage(page: SystemPage): String? = notReady()
}

private object MacOneCopy : OneCopyClaim {
    override fun claim(name: String, timeoutMillis: Long): Closeable? = notReady()
}

private object MacKeepAlive : KeepAliveTuning {
    override fun tune(socket: Socket, idleSeconds: Int, intervalSeconds: Int, count: Int, deadlineSeconds: Int) = notReady()
}

private object MacLocation : LocationSource {
    override fun read(): LocationResult = notReady()
}

/** Thrown by every member of [MacPlatform] until the Mac adapters exist. */
private fun notReady(): Nothing = throw UnsupportedOperationException("macOS support is not ready")
