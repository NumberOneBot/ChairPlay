package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.ControlPad
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.input.InputNames
import io.github.numberonebot.chairplay.input.KeyControls
import io.github.numberonebot.chairplay.input.PageKeys
import io.github.numberonebot.chairplay.input.ScreenGate
import io.github.numberonebot.chairplay.input.CarPlayTextInput
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.titleFeedback
import io.github.numberonebot.chairplay.phone.AltscreenContent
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
    /** Which screen a game's car display shows, for the screen keys. */
    private val screen: io.github.numberonebot.chairplay.bridge.BridgeScreen,
    private val driving: Driving,
    private val altView: AltscreenView,
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val screenshots: () -> Unit,
    private val reconnect: () -> Unit,
    /** The main window's full screen; the AltScreen's keys pass their own. */
    private val fullscreen: () -> Unit,
    /** Takes the keyboard back from the controls window's page after each click. */
    private val controlsPass: () -> Unit,
    private val changed: () -> Unit,
) {
    /** Puts bindings in force; limits a game's profile to fewer keys while the game's screen shows no CarPlay. */
    val gate = ScreenGate(bindings)
    /** The windows' keys and wheel as the bindings map them. */
    val keys = KeyControls(window = true) { bindings.get() }
    val textInput = CarPlayTextInput.of(active, touchSender, ::log)
    private val phoneSender = PhoneSender(touchSender, active, altView)
    val global = AppGlobalKeys(bindings::get, active, { key, control, session ->
        send(control, owner = "global:$key", expectedSession = session as PhoneLink?)
    }, driving.control::key, changed)

    // Turns the controls window's button presses into the same Controls a key makes.
    private val pad = ControlPad()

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

    // Main sets these once the UI and the CarPlay data exist, through windowMenus for the last three.
    // Until then they do nothing and say false.
    var playing: () -> Boolean = { false }
    var voiceListening: () -> Boolean = { false }
    var gaugeSize: () -> Unit = {}
    var gaugesShow: () -> Unit = {}
    var headToggle: () -> Unit = {}
    var settings: () -> Unit = {}
    var controlsWindow: () -> Unit = {}
    var altscreenWindow: () -> Unit = {}

    /** The first key bound to [action] now, as a menu names it. */
    fun keyOf(action: ControlAction): String? = bindings.get().firstKey(action)

    fun close() {
        global.close()
        // Finish final releases before Main closes the CarPlay session and its sender.
        runCatching { touchSender.submit {}.get(1, java.util.concurrent.TimeUnit.SECONDS) }
    }

    fun send(control: Control?, fullscreen: () -> Unit = this.fullscreen, owner: String = "local", expectedSession: PhoneLink? = active()) {
        control ?: return
        if (active() !== expectedSession) return
        if (actLocally(control, fullscreen)) return
        val session = expectedSession ?: return
        phoneSender.send(control, owner, session)
    }

    // Runs the app's own controls at once, so none reaches the iPhone; false for the iPhone's.
    private fun actLocally(control: Control, fullscreen: () -> Unit): Boolean {
        when (control) {
            Control.Fullscreen -> fullscreen()
            Control.GaugeSize -> gaugeSize()
            Control.GaugesShow -> gaugesShow()
            Control.CarScreenToggle -> screen.toggle(phone = active() != null)
            Control.HeadToggle -> headToggle()
            Control.Reconnect -> reconnect()
            Control.Settings -> settings()
            Control.CarPlayScreen -> screen.carPlay()
            Control.CarScreen -> screen.carButton()
            Control.AppScreen -> screen.appButton()
            Control.Screenshot -> screenshots()
            Control.ControlsWindow -> controlsWindow()
            Control.AltscreenWindow -> altscreenWindow()
            is Control.BrightnessStep -> if (screen.appShown(phone = active() != null)) brightness.stepApp(control.steps) else brightness.step(control.steps)
            is Control.VolumeStep -> {
                volume.change(control.steps)
                volumeTitle?.show(volume.level, volume.muted)
            }
            Control.MuteToggle -> {
                volume.toggleMute()
                volumeTitle?.show(volume.level, volume.muted)
            }
            Control.DriveMode -> when {
                driving.toggleKeyboard() -> log("drive mode on: the arrows drive the GPS car")
                driving.settings.enabled -> log("drive mode off")
                else -> log("drive mode needs the GPS: turn it on on the GPS page")
            }
            else -> return false
        }
        return true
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

    fun bindWindows(main: VideoWindow, alt: VideoWindow, controls: VideoWindow, appInFront: () -> Boolean, covered: () -> Boolean) {
        global.wake = main::repaint
        volumeTitle = VolumeTitle(controls::titleFeedback, main::titleFeedback)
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

        override fun directions(latitude: Double, longitude: Double): Boolean {
            if (active() == null) return false
            send(Control.Directions(latitude, longitude))
            log("another app's destination sent to the iPhone")
            return true
        }

        override fun volume(level: Int): Boolean {
            volume.set(level)
            return true
        }

        override fun state(): Map<String, Any?> = linkedMapOf(
            "keys" to ControlAction.entries.associate { it.key.removePrefix("key.") to bindings.get().firstKey(it) },
            "volume" to mapOf("level" to volume.level, "muted" to volume.muted),
            // The game screens' brightness in percent, so a game's own window follows the bindings at once; null with no app
            "brightness" to brightness.percent.takeIf { brightness.app },
            "altscreen" to altView.content?.key,
            "altHeld" to altPressed.get(),
            "held" to pressSources.flatMap { it.pressedActions }.map { it.key.removePrefix("key.") }.distinct(),
            "playing" to playing(),
            "voiceListening" to voiceListening(),
            "globalKeyboard" to global.state(),
            "profile" to bindings.get().profile,
            "profileHeld" to bindings.get().fromGame,
        )
    }
}
