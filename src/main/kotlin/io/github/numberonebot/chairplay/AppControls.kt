package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlPad
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.GameProfile
import io.github.numberonebot.chairplay.input.InputNames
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
 * Routes every control press either to an app action or to the iPhone.
 *
 * Presses come from the windows' keys and wheel, the controls window's buttons, and a page's keys.
 * Each press reads the [bindings] in force, so a Keyboard page save applies at the next one.
 * App actions run at once; the rest go to the [active] session through [touchSender], keeping taps and keys in order.
 */
internal class AppControls(
    private val bindings: AtomicReference<ControlsConfig>,
    private val volume: Volume,
    private val brightness: io.github.numberonebot.chairplay.bridge.GameBrightness,
    /** Which screen a game's car display shows, CarPlay or the car's own, for the screen keys. */
    private val screen: io.github.numberonebot.chairplay.bridge.BridgeScreen,
    private val driving: Driving,
    private val config: DesktopConfig,
    private val altView: AltscreenView,
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val screenshots: () -> Unit,
    private val reconnect: () -> Unit,
    private val changed: () -> Unit,
) {
    /** Puts bindings in force; limits a held profile to fewer keys while the game's screen shows no CarPlay. */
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

    // Turns the controls window's button presses into the same Controls a key makes.
    private val pad = ControlPad()

    init {
        // A game's knob and buttons act as keys do; the knob has its own owner so the two don't mix.
        driving.game.controls.send = { send(it, owner = "bridge") }
        driving.game.controls.wheel = { keys.scroll(-it.toDouble()) }  // scroll's dy is + up
        // Pausing the game (its menus) pauses the iPhone's music, as switching a car off does.
        driving.game.pause.send = { send(it) }
        driving.game.pause.playing = { playing() }
        // A game's touches share the touch sender with the window's clicks, so they stay in order.
        // Their own queue keeps one source's moves from replacing the other's.
        val gameTouches = TouchQueue()
        driving.game.touch.send = { point ->
            if (active() != null) {
                gameTouches.offer(point)
                touchSender.execute { gameTouches.poll()?.let { active()?.control?.touch(listOf(it)) } }
            }
        }
        // A game's car display holds until the app restarts or a Display page value replaces it.
        // A running session reconnects to take it at once. After the game quits, it stays but is no longer held.
        driving.game.display = { display ->
            if (display == null) config.leaveGameDisplay() else if (config.takeGameDisplay(display)) {
                val side = display.rightHandDrive?.let { if (it) "right" else "left" } ?: "as set"
                val dock = display.dock?.name?.lowercase() ?: "as set"
                log("CarPlay display from the game: ${display.width}x${display.height} px, ${display.widthMm} mm wide, " +
                    "driver side $side, dock $dock")
                if (active() != null) send(Control.Reconnect)
            }
            changed()  // the Display page locks or unlocks its fields at once
        }
        // A game's input profile holds while the game sends it; the user's choice returns after.
        driving.game.profile = { name, over -> GameProfile.select(name, over, config.dir, gate::set, ::log).also { changed() } }
        driving.game.screenOff = { off -> if (gate.screen(off, screen.carShown)) changed() }
        // The brightness a game app asks for its screens, taken once per change.
        driving.game.brightness = brightness::given
    }

    // Keys a page with the keyboard hands on, held and repeated apart from the window's own.
    private val pageKeys = PageKeys { bindings.get() }
    private val altPressed = AtomicBoolean()
    private var volumeTitle: VolumeTitle? = null

    // Every source of pressed controls: window keys, gamepads and wheels, pages, and global shortcuts.
    // The controls window shows their buttons as pressed.
    private val pressSources = listOf(keys, pageKeys.keys, global.keys)

    init {
        pressSources.forEach { it.pressedChanged = changed }
    }

    /** Keeps transient volume feedback alive until the window loop is due to restore the title. */
    fun volumeTitlePass(): Double? = volumeTitle?.pass()

    /** Whether the iPhone plays, for the play/pause button's glyph; set once the CarPlay data exists. */
    var playing: () -> Boolean = { false }
    /** Whether the phone's voice assistant listens, for the Siri key's light; set once the CarPlay data exists. */
    var voiceListening: () -> Boolean = { false }

    /** Takes the keyboard back from the controls window's page after each click; set once the UI exists. */
    var controlsPass: () -> Unit = {}

    /** Switches the gauges between large and small and saves it, as the GPS page does; set once the UI exists. */
    var gaugeSize: () -> Unit = {}
    /** Shows or hides the gauges and saves it; set once the UI exists. */
    var gaugesShow: () -> Unit = {}
    /** Turns Binaural 3D (audio.head) on or off and saves it; set once the UI exists. */
    var headToggle: () -> Unit = {}
    var fullscreen: () -> Unit = {}
    /** The first key bound to [action] now, as a menu names it. */
    fun keyOf(action: ControlAction): String? = bindings.get().firstKey(action)
    /** Shows the settings over CarPlay; WindowMenus sets it once the UI exists. */
    var settings: () -> Unit = {}
    /** Shows or hides the controls window; WindowMenus sets it once the windows exist. */
    var controlsWindow: () -> Unit = {}
    /** Shows or hides the AltScreen window while there is one. */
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
            Control.CarScreenToggle -> screen.toggle()
            Control.HeadToggle -> headToggle()
            Control.Reconnect -> reconnect()
            Control.Settings -> settings()
            Control.CarPlayScreen -> screen.carPlay()
            Control.CarScreen -> screen.carButton()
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
     * A window's key handler; ignores keys while [covered], since the covering page takes them through PageKeys.
     *
     * Holding Alt shows the keys on the controls window's buttons, as Windows shows access keys.
     * GLFW releases Alt when a window loses the focus. In drive mode the arrows drive the GPS car, not the knob.
     */
    fun windowKeys(fullscreen: () -> Unit = this.fullscreen, text: Boolean = false, covered: () -> Boolean): (Int, Int, Int) -> Unit = { key, action, mods ->
        if (key == GLFW_KEY_LEFT_ALT || key == GLFW_KEY_RIGHT_ALT) {
            val pressed = action != GLFW_RELEASE
            if (altPressed.getAndSet(pressed) != pressed) changed()
        }
        if (!covered() && !global.owns(key)) {
            if (text && (textInput.key(key, action, mods) || textInput.capturesKey(key, mods))) send(keys.key(key, GLFW_RELEASE, mods))
            else if (!driving.control.key(key, action, mods)) send(keys.key(key, action, mods), fullscreen)
        }
    }

    // The windows with the focus, tracked from GLFW's callbacks on the main thread.
    private val focused: MutableSet<VideoWindow> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Whether [window] has the focus or its settings page has the keyboard; safe from any thread. */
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
        keys.windowFocused = { appInFront() && (focused.isNotEmpty() || inFront(main)) } // Windows' answer first
        alt.keyHandler = windowKeys(fullscreen = alt::toggleFullscreen) { false }
        controls.keyHandler = windowKeys { false }
    }

    /** What the settings screen's pages and the controls window's buttons do. */
    val page = object : UiControls {
        override fun keyboardFocus(client: String, focused: Boolean) = global.focus(client, focused)
        override fun key(name: String, phase: String, everything: Boolean): Boolean {
            if (InputNames.parseBinding(name)?.let { global.owns(it.key) } == true) return true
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
            "altHeld" to altPressed.get(),
            "held" to pressSources.flatMap { it.pressedActions }.map { it.key.removePrefix("key.") }.distinct(),
            "playing" to playing(),
            "voiceListening" to voiceListening(),
            "globalKeyboard" to global.state(),
            "profile" to bindings.get().profile,
            "profileHeld" to bindings.get().fromGame,
            "profileLocked" to gate.limited,
        )
    }
}
