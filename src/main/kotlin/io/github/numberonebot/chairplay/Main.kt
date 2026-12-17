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
    // The platform first: nothing native loads before it is chosen, and a system with none says so and stops.
    Platforms.refusal()?.let {
        System.err.println(it)
        exitProcess(1)
    }
    if (args.firstOrNull() == "run") guardStart(appLog, start = ::runCarPlay) else exitProcess(runCommand(args))
}

/** The console and, once the app folder is known, logs\chairplay-<time>.log, at log.level. */
internal val appLog = AppLog()
internal fun log(message: String) = appLog.info(message)

private const val PREVIOUS_RUN_WAIT_MILLIS = 15_000L

/** Held for the life of the process; the system lets go of it when the process ends. */
private val instanceLock = AtomicReference<InstanceLock?>()
private const val STATUS_PAGE_MILLIS = 250L

/** The app folder, where the settings, keys and pairings live. */
internal fun dataDirectory(): Path = Platforms.current.shell.dataDirectory().also { log("settings and keys: $it") }

/**
 * Wireless CarPlay with the screen shown in a window and its sound played through Java Sound. Runs until the window
 * is closed or the process is stopped; every session end or failure restarts the bring-up. [windowsOpen] is called
 * once every window is open.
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
    // Set once the UI exists: the controls window's page hears of what it shows changing.
    val controlsChanged = AtomicReference<() -> Unit> {}
    val audio = AppAudio(dir, config, window, altscreen) { controlsChanged.get()() }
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
    // The key bindings in force, which the Keyboard page's saves replace.
    val bindings = AtomicReference(controlsConfig)
    // Every joystick, polled on the window loop; the Keyboard page lists its devices.
    val joysticks = JoystickInputs(used = { bindings.get().let { it.bindings.keys + it.driveBindings.keys } })
    GlfwJoysticks.realButtons = { guid -> Platforms.current.joystickButtons(guid).also { log("joystick $guid: ${it ?: "all"} real buttons") } }
    // The spoofed GPS's car (gps.*): driven on the window loop by the drive bindings in drive mode (F2); each
    // connection with gps.enabled sends it to the iPhone.
    val driving = Driving(config.gps, ::log, controls = bindings::get)
    audio.renderer.head = { audio.head(driving.head) }
    // Ctrl+R: set once the bootstrap exists; closing a session talks to the network, so not on the GL thread.
    val restartBootstrap = AtomicReference<() -> Unit> {}
    // Reconnect retires the session unheard: set below, this ends it on the screens as a lost one would, CarPlay giving
    // way to the waiting screen instead of its last picture standing still.
    val sessionDropped = AtomicReference<() -> Unit> {}
    fun reconnect() = Thread({ restartBootstrap.get()() }, "reconnect").apply { isDaemon = true }.start()
    val appControls = AppControls(bindings, audio.volume, audio.gameBrightness, driving, config, altView, touchSender, active::get, ::screenshots, reconnect = {
        log("reconnecting at the user's request")
        title.reconnect()
        audio.reconnecting(config)
        sessionDropped.get()()
        reconnect()
    }) { controlsChanged.get()() }.apply { fullscreen = window::toggleFullscreen; carPlayScreen = audio.bridgeScreen::carPlay; carScreen = audio.bridgeScreen::carButton; carScreenToggle = audio.bridgeScreen::toggle; carShown = { audio.bridgeScreen.carShown } }
    val lockReady = CountDownLatch(1)
    val startBootstrap = AtomicReference<() -> Unit> {}
    val stopBootstrap = AtomicReference<() -> Unit> {}
    // Looks at the system theme for CarPlay's look, at the GPS car for its page, and for a game's telemetry.
    val themeWatch = Executors.newSingleThreadScheduledExecutor { Thread(it, "theme-watch").apply { isDaemon = true } }
    val theme = CarPlayTheme(config.theme, themeWatch, touchSender, active::get).also { driving.carTheme = it::game }
    val gps = AtomicReference<AppGps?>()
    // The windows the settings page's triggers and the menus show: the AltScreen's only while there is one.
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
            audio.saved(saved, config)
            windows.saved(saved)
            saved["log.level"]?.let { LogLevel.of(it) }?.let { appLog.level = it }
            // A view's part saved: the view moves there at once, among the areas this connection declared.
            if (saved.keys.any { key -> AreaGroup.entries.any { areaKey(it) == key } }) {
                runCatching { config.now() }.onSuccess(altView::areasSaved)
            }
            // A start or heading saved puts the GPS car there; a power or mass saved remakes it where it is.
            if (saved.keys.any { it.startsWith("gps.") || it == "bridge.telemetry" }) runCatching { config.now() }.onSuccess { now -> driving.saved(now.gps, saved.keys) }
            // A saved turn card moves at once, as Shift+F11 moves it.
            saved["altscreen.cards"]?.let(altView::cardsSaved)
        },
        demo = altView.demos, gps = { gps.get()?.state() ?: driving.state() }, driving = uiDriving(driving, window, ::screenshots, ::log),
        bufferedAudio = audio::bufferedAudio, gpsCommands = { gps.get()?.coordinator }, trackCommands = { gps.get()?.track?.act(it) ?: false },
        gpsApplied = { gps.get()?.coordinator?.appliedMethod?.key }, carPlayShown = audio.bridgeScreen::carPlay, devices = joysticks::devices, inputCapture = joysticks.asUiCapture())
    // The GPS output: CarPlay's and USB's channels for the car, and their one coordinator (gps/).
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
    // Only while a game gives the head: else the binding does nothing and shows no pill (owner, 2026-12-14).
    appControls.headToggle = { if (driving.head != null) ui.saveSettings(mapOf("audio.head" to (!audio.headOn).toString())) }
    windowMenus(ui, appControls, windows, uiWindows)
    altscreen.onVisibility = {
        ui.windowsChanged()
        altView.visibilityChanged()
    }
    audio.screens.onClusterStream = altView::newStream
    // taskkill without /F asks one of the app's windows to close: the AltScreen's or the controls window's ends the app
    // as the main window's does, where its close button only hides it.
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
        // The HUD's waiting line and the session's parts rise and fade as the session comes and goes.
        if (altscreen.hud) altscreen.repaint()
        if (active.get() == null) altView.sessionGone()
        appGps.carplay.onChanged()
    }
    // The GPS page follows the car four times a second, on the status tick below, told only when what it shows changed;
    // the car's place goes into gps.start and gps.heading as it stops.
    driving.saveTo { place -> ui.saveSettings(place) }
    appGps.start()
    // A session the iPhone went quiet on says so in both windows' titles until it speaks or ends.
    val silence = LinkSilence(active::get) { silent ->
        listOf(window, altscreen).forEach { it.titleNotice(if (silent) "iPhone not responding" else null) }
    }
    themeWatch.scheduleWithFixedDelay({
        driving.showPage(ui::gpsChanged)
        driving.lookForGame()
        audio.updateBufferedAudio()
        silence.check()
    }, STATUS_PAGE_MILLIS, STATUS_PAGE_MILLIS, TimeUnit.MILLISECONDS)
    // CarPlay: the iPhone's sound and screens, its route, song, call and battery messages, its GPS, and the connection.
    val sessions = SessionListener(active, ui, window, title, theme, ::sessionChanged)
    val carPlay = CarPlayProtocol(dir, config, audio, appControls.textInput, driving, appGps.carplay.gate) { sessions.carButton(); audio.bridgeScreen.carButton() }
    // The iPhone's now playing, while a session runs: the controls window's page shows pause or play by it. An incoming
    // call flashes the CarPlay window's taskbar button, and brings the window forward with window.front.on.call.
    appControls.playing = { active.get() != null && carPlay.bus.snapshot().nowPlaying?.playing == true }
    watchPhoneData(carPlay, appControls.playing, { controlsChanged.get()() }, window, { appControls.inFront(window) }, { action -> listOf(true, false).forEach { appControls.page.control(action, it) } }, title::battery, { config.now().iphoneAddress }) { config.now().windowBehavior }
    altView.paint(carPlay.bus, driving)
    val connection = carPlay.connection
    restartBootstrap.set(connection::restart)
    sessionDropped.set {
        if (active.getAndSet(null) != null) {
            sessionChanged()
            ui.sessionEnded()
        }
        audio.clearPicture()
    }
    startBootstrap.set(connection::start)
    // A retired stack's session ends unheard (onSessionEnded above stays quiet), so Disconnect clears it here.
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
    // The window and the shared picture are gone (audio.closing below); the sound fades as the session ends. A USB
    // simulation ends as an explicit stop's does, within its budget; the switch stays saved.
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
        // Then a copy in another folder, the installed one or a portable one: only one of them runs.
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
    // GLFW needs its windows and event loop on this, the main, thread; the bring-up runs on its own.
    val modeTitle = ModeTitle(window::titleMode, altscreen::titleMode)
    // Drive mode however it came or went (F2, the GPS page, the GPS going off): the GPS page's switch follows it.
    var driveTold = false
    val modes = { drive: Boolean ->
        if (drive != driveTold) ui.gpsChanged().also { driveTold = drive }
        bindings.get().let { modeTitle.pass(drive, it.globalJoysticks, altView.on && altscreen.visible, it.profile, appControls.gate.limited) }
    }
    runWindows(window, *listOfNotNull(altscreen, controlsWindow).toTypedArray(), pass = windowPass(driving, appControls, joysticks, modes), opened = { windowsOpen(); appControls.global.pass(); ui.checkUpdatesAtStart() })
    log("closing: the main window closed")
    audio.closing()  // before the exit, not in its hook, so its splash is out before the session ends
    exitProcess(0)
}
