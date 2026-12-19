package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlPad
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.HeldProfile
import io.github.numberonebot.chairplay.input.KeyControls
import io.github.numberonebot.chairplay.input.KnobOwners
import io.github.numberonebot.chairplay.input.PageKeys
import io.github.numberonebot.chairplay.input.ScreenGate
import io.github.numberonebot.chairplay.input.TouchQueue
import io.github.numberonebot.chairplay.input.CarPlayTextInput
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.phone.AltscreenContent
import io.github.numberonebot.chairplay.phone.PhoneControl
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.ui.UiControls
import org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT
import org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT
import org.lwjgl.glfw.GLFW.GLFW_RELEASE
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * What the car's controls do: the keys and the wheel of the app's windows, the controls window's buttons and a page's
 * keys, by the [bindings] in force (the Keyboard page's saves replace them, and the next press reads the new ones).
 * The app's own controls act at once ([screenshots], the [volume], drive mode on the GPS car [driving], and
 * [reconnect]); the rest go to the [active] session through [touchSender], so a tap and a key press reach the iPhone in
 * order. [changed] tells the controls window's page that what it shows changed.
 */
internal class AppControls(
    private val bindings: AtomicReference<ControlsConfig>,
    private val volume: Volume,
    private val brightness: io.github.numberonebot.chairplay.bridge.GameBrightness,
    private val driving: Driving,
    private val config: DesktopConfig,
    private val altView: AltscreenView,
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val screenshots: () -> Unit,
    private val reconnect: () -> Unit,
    private val changed: () -> Unit,
) {
    /** Puts bindings in force, a held profile's kept to the keys that bring CarPlay back while the game's screen lacks it. */
    val gate = ScreenGate(bindings)
    /** The windows' keys and wheel as the bindings map them. */
    val keys = KeyControls(window = true) { bindings.get() }
    val textInput = CarPlayTextInput.of(active, touchSender, ::log)
    private val knobOwners = KnobOwners()
    private var knobSession: PhoneLink? = null
    private var phone: PhoneControl? = null
    val global = AppGlobalKeys(bindings::get, active, { key, control, session ->
        send(control, owner = "global:$key", expectedSession = session as PhoneLink?)
    }, driving.control::key, changed)

    // The controls window's page: a button pressed and released there makes the Controls a key does, through ControlPad.
    private val pad = ControlPad()

    init {
        // A game's knob and buttons through the telemetry file go as the keys' do, the knob held apart from theirs.
        driving.bridgeControls.send = { send(it, owner = "bridge") }
        driving.bridgeControls.wheel = { keys.scroll(-it.toDouble()) }  // scroll's dy is + up
        // A game's pause, its menus, pauses the iPhone's music as a car switched off does.
        driving.bridgePause.send = { send(it) }
        driving.bridgePause.playing = { playing() }
        // A game's finger goes as the window's clicks do, in order with them on the touch sender, with a queue of its own
        // so neither's moves replace the other's.
        val gameTouches = TouchQueue()
        driving.bridgeTouch.send = { point ->
            if (active() != null) {
                gameTouches.offer(point)
                touchSender.execute { gameTouches.poll()?.let { active()?.control?.touch(listOf(it)) } }
            }
        }
        // A game's car display, sent as its driving starts, holds until the app restarts or a value of the page's own
        // drops it; a session running takes it at once, through a reconnect (owner, 2026-11-24). The game gone, it stays
        // in force, no longer held (owner, 2026-12-08).
        driving.carDisplay = { display ->
            if (display == null) config.leaveGameDisplay() else if (config.takeGameDisplay(display)) {
                val side = display.rightHandDrive?.let { if (it) "right" else "left" } ?: "as set"
                val dock = display.dock?.name?.lowercase() ?: "as set"
                log("CarPlay display from the game: ${display.width}x${display.height} px, ${display.widthMm} mm wide, " +
                    "driver side $side, dock $dock")
                if (active() != null) send(Control.Reconnect)
            }
            changed()  // the Display page holds its fields, or opens them, at once
        }
        // A game's input profile holds while it sends it, the chosen one back after (owner, 2026-12-11).
        driving.game.profile = { name, over -> HeldProfile.hold(name, over, config.dir, gate::set, ::log).also { changed() } }
        driving.game.screenOff = { off -> if (gate.screen(off, carShown())) changed() }
        // The game screens' brightness the app sets, once per change (owner, 2026-12-12).
        driving.game.brightness = brightness::given
    }

    // The keys a page with the keyboard hands on, held and repeated apart from the window's own.
    private val pageKeys = PageKeys { bindings.get() }
    private val altHeld = AtomicBoolean()
    private var volumeTitle: VolumeTitle? = null

    // What a window's keys, a gamepad or wheel, a page with the keyboard and the global shortcuts hold: the controls window
    // holds those buttons down.
    private val holders = listOf(keys, pageKeys.keys, global.keys)

    init {
        holders.forEach { it.holdChanged = changed }
    }

    /** Keeps transient volume feedback alive until the window loop is due to restore the title. */
    fun volumeTitlePass(): Double? = volumeTitle?.pass()

    /** Whether the iPhone plays, for the play/pause button's glyph; set once the CarPlay data exists. */
    var playing: () -> Boolean = { false }

    /**
     * A pass of the controls window's loop, which takes the keyboard back from its page once the mouse is up: its window
     * keeps the keyboard, and the page hands it back after each click. Set once the UI exists.
     */
    var controlsPass: () -> Unit = {}

    /** Switches the gauges between large and small and saves it, as the GPS page does; set once the UI exists. */
    var gaugeSize: () -> Unit = {}
    /** Shows or hides the gauges and saves it; set once the UI exists. */
    var gaugesShow: () -> Unit = {}
    /** The car-screen key: a game's car display switches; set once the audio exists. */
    var carScreenToggle: () -> Unit = {}
    /** 3D audio on or off, saved (audio.head); set once the UI exists. */
    var headToggle: () -> Unit = {}
    var fullscreen: () -> Unit = {}
    /** A game's CarPlay button: its car display shows CarPlay again; set once the audio exists. */
    var carPlayScreen: () -> Unit = {}
    /** A game's car button: its car display shows the car's own screen; set once the audio exists. */
    var carScreen: () -> Unit = {}
    /** Whether a game's car display shows the car's own screen now; set once the audio exists. */
    var carShown: () -> Boolean = { false }
    /** The first key bound to [action] now, as a menu names it. */
    fun keyOf(action: ControlAction): String? = bindings.get().firstKey(action)
    /** The settings' key: the settings over CarPlay; set once the UI exists (WindowMenus). */
    var settings: () -> Unit = {}
    /** The controls window's key: shows or hides it; set once the windows exist (WindowMenus). */
    var controlsWindow: () -> Unit = {}
    /** The AltScreen window's key, the same while there is one. */
    var altscreenWindow: () -> Unit = {}

    fun close() {
        global.close()
        // Finish final releases before Main closes the CarPlay session and its sender.
        runCatching { touchSender.submit {}.get(1, java.util.concurrent.TimeUnit.SECONDS) }
    }

    fun send(control: Control?, fullscreen: () -> Unit = this.fullscreen, owner: String = "local", expectedSession: PhoneLink? = active()) {
        control ?: return
        if (active() !== expectedSession) return
        // The app's own controls act here, at once; none reaches the iPhone.
        when (control) {
            Control.Fullscreen -> fullscreen()
            Control.GaugeSize -> gaugeSize()
            Control.GaugesShow -> gaugesShow()
            Control.CarScreenToggle -> carScreenToggle()
            Control.HeadToggle -> headToggle()
            Control.Reconnect -> reconnect()
            Control.Settings -> settings()
            Control.CarPlayScreen -> carPlayScreen()
            Control.CarScreen -> carScreen()
            Control.Screenshot -> screenshots()
            Control.ControlsWindow -> controlsWindow()
            Control.AltscreenWindow -> altscreenWindow()
            is Control.BrightnessStep -> brightness.step(control.steps)
            else -> null
        }?.let { return }
        if (control is Control.VolumeStep) {
            volume.change(control.steps)
            volumeTitle?.show(volume.level, volume.muted)
            return
        }
        if (control == Control.MuteToggle) {
            volume.toggleMute()
            volumeTitle?.show(volume.level, volume.muted)
            return
        }
        if (control == Control.DriveMode) {
            when {
                driving.toggleKeyboard() -> log("drive mode on: the arrows drive the GPS car")
                driving.settings.enabled -> log("drive mode off")
                else -> log("drive mode needs the GPS: turn it on on the GPS page")
            }
            return
        }
        val session = expectedSession ?: return
        touchSender.execute {
            if (active() !== session) return@execute
            if (knobSession !== session) { knobOwners.clear(); knobSession = session; phone = session.control }
            val target: PhoneControl = phone ?: return@execute
            when (control) {
                is Control.Knob -> knobOwners.apply(owner, control).forEach { target.knob(it.input, it.momentary) }
                is Control.Media -> target.media(control.key)
                is Control.Telephony -> target.call(control.key)
                Control.Siri -> target.voiceAssistant()
                is Control.ShowScreen -> target.showScreen(control.screen)
                is Control.MapZoom -> target.mapZoom(control.steps)
                Control.NextAltscreenContent, Control.NextAltscreenCards, is Control.ShowAltscreenContent ->
                    altView.step(control, session)
                Control.Fullscreen, Control.Screenshot, Control.Reconnect, is Control.VolumeStep, is Control.BrightnessStep, Control.MuteToggle, Control.DriveMode, Control.GaugeSize, Control.GaugesShow, Control.CarScreenToggle, Control.HeadToggle,
                Control.CarPlayScreen, Control.CarScreen, Control.Settings, Control.ControlsWindow, Control.AltscreenWindow -> Unit
            }
        }
    }

    /**
     * A window's keys, dropped while [covered] (a page covering the main window takes its keys itself, through PageKeys).
     * Alt held shows the keys on the controls window's buttons, as Windows shows access keys; GLFW releases it when a
     * window loses the focus. In drive mode the arrows are the car's pedals and wheel, not the knob.
     */
    fun windowKeys(fullscreen: () -> Unit = this.fullscreen, text: Boolean = false, covered: () -> Boolean): (Int, Int, Int) -> Unit = { key, action, mods ->
        if (key == GLFW_KEY_LEFT_ALT || key == GLFW_KEY_RIGHT_ALT) {
            val held = action != GLFW_RELEASE
            if (altHeld.getAndSet(held) != held) changed()
        }
        if (!covered() && !global.owns(key)) {
            if (text && (textInput.key(key, action, mods) || textInput.capturesKey(key, mods))) send(keys.key(key, GLFW_RELEASE, mods))
            else if (!driving.control.key(key, action, mods)) send(keys.key(key, action, mods), fullscreen)
        }
    }

    // The windows with the focus (GLFW's callbacks, on the main thread); the settings page in the main window counts as it.
    private val focused: MutableSet<VideoWindow> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Whether [window] is in front, with the focus, or its settings page with the keyboard; from any thread. */
    fun inFront(window: VideoWindow): Boolean = window in focused || window.child?.hasKeyboard == true

    fun bindWindows(main: VideoWindow, alt: VideoWindow, controls: VideoWindow, mainVolumeTitle: (String?) -> Unit, appInFront: () -> Boolean, covered: () -> Boolean) {
        global.wake = main::repaint
        volumeTitle = VolumeTitle({ notice ->
            controls.setTitle(notice?.let { "Controls · $it" } ?: "Controls")
        }, mainVolumeTitle)
        main.keyHandler = windowKeys(text = true, covered = covered)
        main.characterHandler = { if (!covered()) textInput.character(it) }
        fun track(window: VideoWindow, lost: () -> Unit = {}) {
            window.focusChanged = { on -> if (on) focused += window else { focused -= window; lost() } }
        }
        track(main, textInput::release)
        track(alt)
        track(controls)
        keys.windowFocused = { appInFront() && (focused.isNotEmpty() || inFront(main)) } // the system's word first
        alt.keyHandler = windowKeys(fullscreen = alt::toggleFullscreen) { false }
        controls.keyHandler = windowKeys { false }
    }

    /** What the settings screen's pages and the controls window's buttons do. */
    val page = object : UiControls {
        override fun keyboardFocus(client: String, focused: Boolean) = global.focus(client, focused)
        override fun trayHost(client: String, held: Boolean) = AppTray.host(client, held)
        override fun key(name: String, phase: String, everything: Boolean): Boolean {
            if (ControlsConfig.parseBinding(name)?.let { global.owns(it.key) } == true) return true
            val control = pageKeys.key(name, phase, everything) ?: return false
            send(control)
            return true
        }

        override fun control(action: String, down: Boolean): Boolean {
            val button = ControlAction.entries.firstOrNull { it.key == "key.$action" } ?: return false
            send(if (down) pad.press(button) else pad.release(button))
            if (!down) controlsPass()
            return true
        }

        override fun altscreenContent(content: String): Boolean {
            val target = AltscreenContent.entries.firstOrNull { it.key == content } ?: return false
            if (altView.content == null || active() == null) return false
            send(Control.ShowAltscreenContent(target))
            altView.bring()
            return true
        }

        override fun volume(level: Int): Boolean {
            volume.set(level)
            return true
        }

        override fun state(): Map<String, Any?> = linkedMapOf(
            "keys" to ControlAction.entries.associate { it.key.removePrefix("key.") to bindings.get().firstKey(it) },
            "volume" to mapOf("level" to volume.level, "muted" to volume.muted),
            "altscreen" to altView.content?.key,
            "altHeld" to altHeld.get(),
            "held" to holders.flatMap { it.holding }.map { it.key.removePrefix("key.") }.distinct(),
            "playing" to playing(),
            "globalKeyboard" to global.state(),
            "globalJoysticks" to bindings.get().globalJoysticks,
            "profile" to bindings.get().profile,
            "profileHeld" to bindings.get().held,
            "profileLocked" to gate.limited,
        )
    }
}
