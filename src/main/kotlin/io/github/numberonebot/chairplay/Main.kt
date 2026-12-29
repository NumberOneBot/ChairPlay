package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.carplay.CarPlayConfig
import io.github.numberonebot.chairplay.carplay.CarPlayProtocol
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
import io.github.numberonebot.chairplay.session.DesktopMfi
import io.github.numberonebot.chairplay.phone.PhoneConnection
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.platform.Platforms
import io.github.numberonebot.chairplay.ui.BuildInfo
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.startLine
import io.github.numberonebot.chairplay.ui.asUiCapture
import io.github.numberonebot.chairplay.ui.UiSafeAreaFrame
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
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

/** A line a release's log keeps, which logs warnings by default: a problem, or a fact a report needs. */
internal fun warn(message: String) = appLog.log(LogLevel.WARNING, message)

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
    warn(BuildInfo.load().startLine())
    Platforms.current.shell.let { warn("${it.systemName()}, WebView2 ${it.webViewVersion() ?: "not found"}") }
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
    // An AtomicReference: other threads may call it before the UI exists, and it does nothing until then.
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
        val contact = tracker.handle(event, window.framebufferSize, window.pictureSize) ?: return@setInputHandler
        if (active.get() == null) return@setInputHandler
        pending.offer(contact)
        touchSender.execute { pending.poll()?.let { point -> active.get()?.control?.touch(listOf(point)) } }
    }
    // The key bindings in force; the Keyboard page's saves replace them.
    val bindings = AtomicReference(controlsConfig)
    // Every joystick, polled on the window loop; the Keyboard page lists them.
    val joysticks = JoystickInputs(used = { bindings.get().let { it.bindings.keys + it.driveBindings.keys } })
    GlfwJoysticks.realButtons = { guid ->
        Platforms.current.joystickButtons(guid).also { log("joystick $guid: ${it ?: "all"} real buttons") }
    }
    // The spoofed GPS car: the drive bindings move it in drive mode (F5); gps.enabled sends it to the iPhone.
    val driving = Driving(config.gps, ::log, controls = bindings::get)
    val game = GameScreens(config)
    val audio = AppAudio(dir, config, window, altscreen, game, { driving.game.head }, { driving.game.speed }) { controlsChanged.get()() }
    // Ctrl+R's restart, set once the bootstrap exists. It runs off the GL thread: closing a session talks to the network.
    // An AtomicReference: the UI server's thread may ask for it before the connection exists.
    val restartBootstrap = AtomicReference<() -> Unit> {}
    // Reconnect retires the session silently, so this ends it on screen as a lost session would.
    // Otherwise CarPlay's last picture would freeze instead of giving way to the waiting screen.
    // An AtomicReference for the same reason as restartBootstrap.
    val sessionDropped = AtomicReference<() -> Unit> {}
    fun reconnect() = Thread({ restartBootstrap.get()() }, "reconnect").apply { isDaemon = true }.start()
    val appControls = AppControls(
        bindings = bindings,
        volume = audio.volume,
        brightness = game.brightness,
        screen = game.screen,
        driving = driving,
        altView = altView,
        touchSender = touchSender,
        active = active::get,
        screenshots = ::screenshots,
        reconnect = {
            log("reconnecting at the user's request")
            title.reconnect()
            audio.fadeOut()
            game.reconnecting()
            sessionDropped.get()()
            reconnect()
        },
        fullscreen = window::toggleFullscreen,
        controlsPass = { controlsWindow.repaint() },
        changed = { controlsChanged.get()() },
    )
    wireGame(driving.game, appControls, config, game, touchSender, active::get) { controlsChanged.get()() }
    val lockReady = CountDownLatch(1)
    // Connect reads it only after lockReady opens, and lockReady opens only after it is set.
    lateinit var connection: PhoneConnection
    // Disconnect does nothing until the connection exists; the UI server's thread may ask for it before.
    val stopBootstrap = AtomicReference<() -> Unit> {}
    // One thread for the periodic checks: the system theme, the GPS page, game telemetry, and link silence.
    val themeWatch = Executors.newSingleThreadScheduledExecutor { Thread(it, "theme-watch").apply { isDaemon = true } }
    val theme = CarPlayTheme(config.theme, themeWatch, touchSender, active::get).also { driving.game.theme = it::game }
    val gps = AtomicReference<AppGps?>()
    // Windows the settings page and the menus can show; the AltScreen only while there is one.
    val uiWindows = mapOf(
        "altscreen" to altscreen.asUiWindow { altView.on },
        "controls" to controlsWindow.asUiWindow(),
        "main" to windows.asUiWindow(),
    )
    val ui = ChairPlayUi(
        dir = dir,
        config = config,
        checkFirewall = { Platforms.current.firewall.check(CarPlayConfig.PORT, config.uiServer.firewallPort, appLog) },
        actions = uiActions(lockReady, title, audio, appControls, start = { connection.start() }, stop = { stopBootstrap.get()() }),
        wake = window::repaint,
        log = ::log,
        windows = uiWindows,
        controls = appControls.page,
        mainWindow = window.asUiMainWindow(),
        onBindings = bindingsApplies(appControls, window),
        readFirewall = { Platforms.current.firewall.status(config.uiServer.firewallPort) },
        altscreenWindow = altscreen.asUiMainWindow { altView.on },
        altscreenFrame = UiSafeAreaFrame { top, bottom, left, right, width, height ->
            altView.bring()
            altscreen.showFrame(top, bottom, left, right, of = Size(width, height))
        },
        onSaved = settingsApplies(config, theme, audio, game, windows, altView, driving),
        demo = audio.demos(altView.demos),
        gps = { gps.get()?.state() ?: driving.state() },
        driving = uiDriving(driving, window, ::screenshots, ::log),
        bufferedAudio = audio::bufferedAudio,
        gpsCommands = { gps.get()?.coordinator },
        trackCommands = { gps.get()?.track?.act(it) ?: false },
        gpsApplied = { gps.get()?.coordinator?.appliedMethod?.key },
        carPlayShown = game.screen::carPlay,
        devices = joysticks::devices,
        inputCapture = joysticks.asUiCapture(),
    )
    // The GPS output: the car's CarPlay and USB channels and their shared coordinator.
    val usbHelper = appUsbHelper(dir, Platforms.current.shell.usbGpsHelper(), ::log)
    val appGps = AppGps(driving, { ui.saveGps(it) }, { active.get() != null }, ::log, usbHelper)
    appGps.coordinator.changed = ui::gpsChanged
    gps.set(appGps)
    altView.onWindowsChanged = { ui.windowsChanged() }
    controlsChanged.set { ui.controlsChanged() }
    appControls.gaugeSize = { ui.saveSettings(mapOf("gps.gauges" to driving.settings.gauges.other().key)) }
    appControls.gaugesShow = { ui.saveSettings(mapOf("gps.gauges.show" to (!driving.settings.gaugesShown).toString())) }
    // Works only while a game reports the head; otherwise the binding does nothing and shows no pill.
    appControls.headToggle = { if (driving.game.head != null) ui.saveSettings(mapOf("audio.head" to (!audio.headOn).toString())) }
    windowMenus(ui, appControls, windows, uiWindows)
    audio.screens.onClusterStream = altView::newStream
    windows.showUi(ui, altView)
    val appInFront = Platforms.current.windowHooks::appInFront
    appControls.bindWindows(window, altscreen, controlsWindow, appInFront) { ui.coversWindow }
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
    watchStatus(themeWatch, driving, audio, ui::gpsChanged, active::get, listOf(window, altscreen))
    // The CarPlay stack: sound, screens, phone data, GPS, and the connection.
    val sessions = SessionListener(active, ui, window, title, theme, ::sessionChanged)
    val carPlay = CarPlayProtocol(
        dir = dir,
        config = config,
        audio = audio,
        voice = game.screen::voice,
        textInput = appControls.textInput,
        driving = driving,
        gpsGate = appGps.carplay.gate,
    ) {
        sessions.carButton()
        game.screen.carButton()
    }
    // The controls window's page shows pause or play from the iPhone's now playing.
    // An incoming call flashes the taskbar button and, with window.front.on.call, brings the window forward.
    appControls.playing = { active.get() != null && carPlay.bus.snapshot().nowPlaying?.playing == true }
    appControls.voiceListening = { active.get() != null && carPlay.voiceListening }
    watchPhoneData(
        carPlay = carPlay,
        playing = appControls.playing,
        controlsChanged = { controlsChanged.get()() },
        window = window,
        inFront = { appControls.inFront(window) },
        press = { action -> listOf(true, false).forEach { appControls.page.control(action, it) } },
        title = title::phone,
        signal = game::signal,
        iphoneAddress = { config.now().iphoneAddress },
        behavior = { config.now().windowBehavior },
    )
    altView.paint(carPlay.bus, driving)
    connection = carPlay.connection
    restartBootstrap.set(connection::restart)
    sessionDropped.set {
        if (active.getAndSet(null) != null) {
            sessionChanged()
            ui.sessionEnded()
        }
        window.clearPicture()
    }
    // A retired stack ends its session without onSessionEnded, so Disconnect clears it here.
    stopBootstrap.set {
        connection.stop()
        if (active.getAndSet(null) != null) sessionChanged()
        window.clearPicture()
        title.notConnected()
    }
    connection.onStatus = { status ->
        ui.bringUp(status)
        appGps.linkStatus(status)
    }
    connection.onLink = sessions::linked
    carPlay.onConnection = connectionApplies(ui, window, title, altView, appGps, audio)
    carPlay.onScreens = screenApplies(ui, window, title, audio)
    closeAtExit(appControls, appGps, driving, ui, themeWatch, carPlay, touchSender)
    connectAfterPreviousRun(dir, config, title, ui, game, lockReady, start = connection::start)
    val modeTitle = ModeTitle(window::titleMode, altscreen::titleMode)
    // The GPS page's switch follows drive mode, whatever turned it on or off.
    var driveTold = false
    val modes = { drive: Boolean ->
        if (drive != driveTold) ui.gpsChanged().also { driveTold = drive }
        val now = bindings.get()
        modeTitle.pass(drive, now.globalJoysticks, altView.on && altscreen.visible, now.profile, appControls.gate.limited)
    }
    // GLFW needs its windows and event loop on the main thread; the bring-up runs on its own.
    runWindows(
        window,
        *listOfNotNull(altscreen, controlsWindow).toTypedArray(),
        pass = windowPass(driving, appControls, joysticks, modes),
        opened = {
            windowsOpen()
            appControls.global.pass()
            ui.checkUpdatesAtStart()
        },
    )
    warn("closing: the main window closed")
    // Before the exit, not in its hook, so the game's splash is out before the session ends.
    audio.fadeOut()
    game.closing()
    exitProcess(0)
}
