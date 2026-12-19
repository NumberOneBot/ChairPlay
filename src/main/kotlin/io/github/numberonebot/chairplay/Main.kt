package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.AreaGroup
import io.github.numberonebot.chairplay.config.areaKey
import io.github.numberonebot.chairplay.carplay.CarPlayConfig
import io.github.numberonebot.chairplay.carplay.CarPlayProtocol
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.GlfwJoysticks
import io.github.numberonebot.chairplay.input.JoystickInputs
import io.github.numberonebot.chairplay.input.Size
import io.github.numberonebot.chairplay.input.TouchQueue
import io.github.numberonebot.chairplay.input.TouchTracker
import io.github.numberonebot.chairplay.log.AppLog
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.log.routeAllOutput
import io.github.numberonebot.chairplay.log.routeFfmpegLog
import io.github.numberonebot.chairplay.media.runWindows
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.gps.usb.appUsbHelper
import io.github.numberonebot.chairplay.media.saveScreenshot
import io.github.numberonebot.chairplay.media.titleMode
import io.github.numberonebot.chairplay.media.titleNotice
import io.github.numberonebot.chairplay.session.DesktopMfi
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.platform.Platforms
import io.github.numberonebot.chairplay.ui.BuildInfo
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.startLine
import io.github.numberonebot.chairplay.ui.UiActions
import io.github.numberonebot.chairplay.ui.asUiCapture
import io.github.numberonebot.chairplay.ui.UiSafeAreaFrame
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // Choose the platform before anything native loads; an unsupported system says so and stops.
    Platforms.refusal()?.let {
        System.err.println(it)
        exitProcess(1)
    }
    if (args.firstOrNull() == "run") guardStart(appLog, start = ::runCarPlay) else exitProcess(runCommand(args))
}

/** Logs to the console and, once the app folder is known, to logs\chairplay-<time>.log. */
internal val appLog = AppLog()
internal fun log(message: String) = appLog.info(message)

private const val PREVIOUS_RUN_WAIT_MILLIS = 15_000L

/** Held for the life of the process; the system lets go of it when the process ends. */
private val instanceLock = AtomicReference<InstanceLock?>()
private const val STATUS_PAGE_MILLIS = 250L

/** The app folder, where the settings, keys and pairings live. */
internal fun dataDirectory(): Path = Platforms.current.shell.dataDirectory().also { log("settings and keys: $it") }

/**
 * Runs wireless CarPlay in a window until it closes or the process stops.
 *
 * Every session end or failure restarts the bring-up.
 */
private fun runCarPlay(windowsOpen: () -> Unit) {
    routeAllOutput(appLog)
    val dir = dataDirectory()
    appLog.open(dir.resolve("logs"))
    appLog.log(LogLevel.WARNING, BuildInfo.load().startLine())
    routeFfmpegLog(appLog)
    val config = DesktopConfig(dir)
    DesktopMfi(config.mfiDirectory().toPath()).checkUserAtStartup()
    appLog.level = config.logLevel
    val controlsConfig = ControlsConfig.load(dir)
    controlsConfig.report(::log) { appLog.log(LogLevel.WARNING, it) }
    log(config.displaySummary())
    log(CarPlayConfig.summary())
    val windows = AppWindows(dir, config, MainTitle.opening(config))
    val window = windows.main
    val title = MainTitle(window, config)
    val controlsWindow = windows.controls
    val altscreen = windows.altscreen
    // Tells the controls window's page to refresh; set once the UI exists.
    val controlsChanged = AtomicReference<() -> Unit> {}
    val active = AtomicReference<PhoneLink?>()
    // sendTouch writes to the iPhone's socket and can block; the GL thread only maps and enqueues.
    // One thread keeps the press, moves and release in order.
    val touchSender = Executors.newSingleThreadExecutor { Thread(it, "touch-sender").apply { isDaemon = true } }
    val altView = AltscreenView(dir, config, altscreen, touchSender, active::get) { controlsChanged.get()() }
    // F12 saves both screens, each at the size the iPhone draws it.
    fun screenshots() {
        window.screenshot { image -> saveScreenshot(image, dir, ::log) }
        if (altView.on) altscreen.screenshot { image -> saveScreenshot(image, dir, ::log, "altscreen") }
    }
    val tracker = TouchTracker()
    val pending = TouchQueue()
    // Every sample goes through the tracker so it never misses a button change; only the send needs a session.
    window.setInputHandler { event ->
        val contact = tracker.handle(event, window.framebufferSize, window.pictureSize)?.takeIf { active.get() != null } ?: return@setInputHandler
        pending.offer(contact)
        touchSender.execute { pending.poll()?.let { point -> active.get()?.control?.touch(listOf(point)) } }
    }
    // The key bindings in force; the Keyboard page's saves replace them.
    val bindings = AtomicReference(controlsConfig)
    // Every joystick, polled on the window loop; the Keyboard page lists them.
    val joysticks = JoystickInputs(used = { bindings.get().let { it.bindings.keys + it.driveBindings.keys } })
    GlfwJoysticks.realButtons = { guid -> Platforms.current.joystickButtons(guid).also { log("joystick $guid: ${it ?: "all"} real buttons") } }
    // The spoofed GPS car: the drive bindings move it in drive mode (F5); gps.enabled sends it to the iPhone.
    val driving = Driving(config.gps, ::log, controls = bindings::get)
    val game = GameScreens(config)
    val audio = AppAudio(dir, config, window, altscreen, game, { driving.game.head }) { controlsChanged.get()() }
    // Ctrl+R's restart, set once the bootstrap exists. It runs off the GL thread: closing a session talks to the network.
    val restartBootstrap = AtomicReference<() -> Unit> {}
    // Reconnect retires the session silently, so this ends it on screen as a lost session would.
    // Otherwise CarPlay's last picture would freeze instead of giving way to the waiting screen.
    val sessionDropped = AtomicReference<() -> Unit> {}
    fun reconnect() = Thread({ restartBootstrap.get()() }, "reconnect").apply { isDaemon = true }.start()
    val appControls = AppControls(bindings, audio.volume, game.brightness, game.screen, driving, config, altView, touchSender, active::get, ::screenshots, reconnect = {
        log("reconnecting at the user's request")
        title.reconnect()
        audio.fadeOut(); game.reconnecting()
        sessionDropped.get()()
        reconnect()
    }) { controlsChanged.get()() }.apply { fullscreen = window::toggleFullscreen }
    val lockReady = CountDownLatch(1)
    val startBootstrap = AtomicReference<() -> Unit> {}
    val stopBootstrap = AtomicReference<() -> Unit> {}
    // One thread for the periodic checks: the system theme, the GPS page, game telemetry, and link silence.
    val themeWatch = Executors.newSingleThreadScheduledExecutor { Thread(it, "theme-watch").apply { isDaemon = true } }
    val theme = CarPlayTheme(config.theme, themeWatch, touchSender, active::get).also { driving.game.theme = it::game }
    val gps = AtomicReference<AppGps?>()
    // Windows the settings page and the menus can show; the AltScreen only while there is one.
    val uiWindows = mapOf("altscreen" to altscreen.asUiWindow { altView.on }, "controls" to controlsWindow.asUiWindow(), "main" to windows.asUiWindow())
    val ui = ChairPlayUi(dir, config, { Platforms.current.firewall.check(CarPlayConfig.PORT, config.uiServer.firewallPort, appLog) }, object : UiActions {
        override fun connect() = Thread({
            lockReady.await()
            title.connecting()
            startBootstrap.get()()
        }, "connect").apply { isDaemon = true }.start()
        override fun reconnect() = appControls.send(Control.Reconnect)
        override fun disconnect() {
            log("disconnecting at the user's request")
            title.reconnecting.set(false)
            audio.fadeOut()
            Thread({ stopBootstrap.get()() }, "disconnect").apply { isDaemon = true }.start()
        }
    }, window::repaint, ::log, uiWindows, appControls.page, window.asUiMainWindow(), onBindings = { saved ->
        appControls.gate.set(saved)
        window.repaint()
        saved.report(::log) { appLog.log(LogLevel.WARNING, it) }
    }, readFirewall = { Platforms.current.firewall.status(config.uiServer.firewallPort) }, altscreenWindow = altscreen.asUiMainWindow { altView.on },
        altscreenFrame = UiSafeAreaFrame { top, bottom, left, right, width, height ->
            altView.bring()
            altscreen.showFrame(top, bottom, left, right, of = Size(width, height))
        },
        onSaved = { saved ->
            saved["display.theme"]?.let(theme::saved)
            audio.saved(saved, config); game.saved(saved)
            windows.saved(saved)
            saved["log.level"]?.let { LogLevel.of(it) }?.let { appLog.level = it }
            // A saved view area applies at once, among the areas this connection declared.
            if (saved.keys.any { key -> AreaGroup.entries.any { areaKey(it) == key } }) {
                runCatching { config.now() }.onSuccess(altView::areasSaved)
            }
            // A saved start or heading moves the GPS car; a saved power or mass rebuilds it in place.
            if (saved.keys.any { it.startsWith("gps.") || it == "bridge.telemetry" }) runCatching { config.now() }.onSuccess { now -> driving.saved(now.gps, saved.keys) }
            // A saved turn card moves at once, as Shift+F11 moves it.
            saved["altscreen.cards"]?.let(altView::cardsSaved)
        },
        demo = altView.demos, gps = { gps.get()?.state() ?: driving.state() }, driving = uiDriving(driving, window, ::screenshots, ::log),
        bufferedAudio = audio::bufferedAudio, gpsCommands = { gps.get()?.coordinator }, trackCommands = { gps.get()?.track?.act(it) ?: false },
        gpsApplied = { gps.get()?.coordinator?.appliedMethod?.key }, carPlayShown = game.screen::carPlay, devices = joysticks::devices, inputCapture = joysticks.asUiCapture())
    // The GPS output: the car's CarPlay and USB channels and their shared coordinator.
    val appGps = AppGps(driving, { ui.saveGps(it) }, { active.get() != null }, ::log,
        appUsbHelper(dir, Platforms.current.shell.usbGpsHelper(), ::log))
    appGps.coordinator.changed = ui::gpsChanged
    gps.set(appGps)
    altView.onWindowsChanged = { ui.windowsChanged() }
    // The CarPlay page offers Actual size while the window's size differs from the picture's.
    window.onResize = { ui.windowsChanged() }
    altscreen.onResize = { ui.windowsChanged() }
    controlsChanged.set { ui.controlsChanged() }
    appControls.controlsPass = { controlsWindow.repaint() }
    appControls.gaugeSize = { ui.saveSettings(mapOf("gps.gauges" to driving.settings.gauges.other().key)) }
    appControls.gaugesShow = { ui.saveSettings(mapOf("gps.gauges.show" to (!driving.settings.gaugesShown).toString())) }
    // Works only while a game reports the head; otherwise the binding does nothing and shows no pill.
    appControls.headToggle = { if (driving.game.head != null) ui.saveSettings(mapOf("audio.head" to (!audio.headOn).toString())) }
    windowMenus(ui, appControls, windows, uiWindows)
    altscreen.onVisibility = {
        ui.windowsChanged()
        altView.visibilityChanged()
    }
    audio.screens.onClusterStream = altView::newStream
    // taskkill without /F may ask any window to close; closing the AltScreen or controls window that way ends the app.
    // Their own close buttons only hide them.
    altscreen.onOutsideClose = { window.close() }
    controlsWindow.onOutsideClose = { window.close() }
    controlsWindow.onVisibility = { shown ->
        runCatching { windows.controlsShown.save(shown) }.onFailure { log("controls window state not saved: $it") }
        ui.windowsChanged()
    }
    window.child = ui.view
    controlsWindow.child = ui.controlsView
    appControls.bindWindows(window, altscreen, controlsWindow, title::volumeFeedback, Platforms.current.windowHooks::appInFront) { ui.coversWindow }
    screenshotAfterPicture({ window.pictureSize.width != 0 }, ::screenshots)
    window.scrollHandler = { dy -> if (!ui.coversWindow) appControls.send(appControls.keys.scroll(dy)) }
    altscreen.scrollHandler = { dy -> appControls.send(appControls.keys.altscreenScroll(dy)) }
    fun sessionChanged() {
        appControls.global.reset()
        pending.clear()
        tracker.reset()
        // Repaint the HUD so its waiting line and session parts fade in or out.
        if (altscreen.hud) altscreen.repaint()
        if (active.get() == null) altView.sessionGone()
        appGps.carplay.onChanged()
    }
    // The car's place goes into gps.start and gps.heading when it stops.
    driving.saveTo { place -> ui.saveSettings(place) }
    appGps.start()
    // Both window titles say "iPhone not responding" while a session is silent.
    val silence = LinkSilence(active::get) { silent ->
        listOf(window, altscreen).forEach { it.titleNotice(if (silent) "iPhone not responding" else null) }
    }
    // The GPS page follows the car four times a second, told only when what it shows changed.
    themeWatch.scheduleWithFixedDelay({
        driving.showPage(ui::gpsChanged)
        driving.lookForGame()
        audio.updateBufferedAudio()
        silence.check()
    }, STATUS_PAGE_MILLIS, STATUS_PAGE_MILLIS, TimeUnit.MILLISECONDS)
    // The CarPlay stack: sound, screens, phone data, GPS, and the connection.
    val sessions = SessionListener(active, ui, window, title, theme, ::sessionChanged)
    val carPlay = CarPlayProtocol(dir, config, audio, game.screen::voice, appControls.textInput, driving, appGps.carplay.gate) { sessions.carButton(); game.screen.carButton() }
    // The controls window's page shows pause or play from the iPhone's now playing.
    // An incoming call flashes the taskbar button and, with window.front.on.call, brings the window forward.
    appControls.playing = { active.get() != null && carPlay.bus.snapshot().nowPlaying?.playing == true }
    appControls.voiceListening = { active.get() != null && carPlay.voiceListening }
    watchPhoneData(carPlay, appControls.playing, { controlsChanged.get()() }, window, { appControls.inFront(window) }, { action -> listOf(true, false).forEach { appControls.page.control(action, it) } }, title::battery, { config.now().iphoneAddress }) { config.now().windowBehavior }
    altView.paint(carPlay.bus, driving)
    val connection = carPlay.connection
    restartBootstrap.set(connection::restart)
    sessionDropped.set {
        if (active.getAndSet(null) != null) {
            sessionChanged()
            ui.sessionEnded()
        }
        window.clearPicture()
    }
    startBootstrap.set(connection::start)
    // A retired stack ends its session without onSessionEnded, so Disconnect clears it here.
    stopBootstrap.set {
        connection.stop()
        if (active.getAndSet(null) != null) sessionChanged()
        window.clearPicture()
        title.notConnected()
    }
    connection.onStatus = { ui.bringUp(it); appGps.linkStatus(it) }
    connection.onLink = sessions::linked
    carPlay.onConnection = connectionApplies(ui, window, title, altView, appGps, audio)
    carPlay.onScreens = screenApplies(ui, window, title, audio)
    // Close each part in turn; game.closing below already removed the window and the shared picture.
    // A USB simulation stops as on an explicit stop, within its budget, and its switch stays saved.
    Runtime.getRuntime().addShutdownHook(Thread {
        closeInSteps("controls" to appControls::close, "GPS" to appGps::close, "driving" to driving::close, "settings UI" to ui::close,
            "theme watch" to { themeWatch.shutdownNow() }, "CarPlay session" to carPlay::close, "touch sender" to { touchSender.shutdownNow() })
    })
    // A previous run that is still ending its session holds the iPhone's Bluetooth channel: wait for it first.
    Thread({
        instanceLock.set(InstanceLock.acquire(dir, PREVIOUS_RUN_WAIT_MILLIS) {
            log("the previous run is still closing; waiting for it")
            title.closingPrevious()
        })
        // Then only one copy runs, installed or portable, whatever its folder.
        claimOneCopy(OneCopy.GOING_WAIT_MILLIS)
        lockReady.countDown()
        if (ui.connectsAtStart) {
            title.connecting()
            connection.start()
        } else {
            log(if (config.wifi == null) "no Wi-Fi network set; enter it on the start screen" else "waiting for Connect on the start screen")
            title.notConnected()
        }
    }, "instance-lock").apply { isDaemon = true }.start()
    val modeTitle = ModeTitle(window::titleMode, altscreen::titleMode)
    // The GPS page's switch follows drive mode, whatever turned it on or off.
    var driveTold = false
    val modes = { drive: Boolean ->
        if (drive != driveTold) ui.gpsChanged().also { driveTold = drive }
        bindings.get().let { modeTitle.pass(drive, it.globalJoysticks, altView.on && altscreen.visible, it.profile, appControls.gate.limited) }
    }
    // GLFW needs its windows and event loop on the main thread; the bring-up runs on its own.
    runWindows(window, *listOfNotNull(altscreen, controlsWindow).toTypedArray(), pass = windowPass(driving, appControls, joysticks, modes), opened = { windowsOpen(); appControls.global.pass(); ui.checkUpdatesAtStart() })
    log("closing: the main window closed")
    audio.fadeOut(); game.closing()  // before the exit, not in its hook, so its splash is out before the session ends
    exitProcess(0)
}
