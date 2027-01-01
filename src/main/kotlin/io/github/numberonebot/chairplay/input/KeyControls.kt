package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.AltscreenContent
import io.github.numberonebot.chairplay.phone.CallKey
import io.github.numberonebot.chairplay.phone.KnobInput
import io.github.numberonebot.chairplay.phone.MediaKey
import io.github.numberonebot.chairplay.phone.PhoneScreen
import org.lwjgl.glfw.GLFW.*

/** What a key or wheel step asks for: an input for the iPhone, or an action of this app. */
sealed interface Control {
    /**
     * A knob input for PhoneControl.knob. [momentary] releases at once, as a wheel step does.
     * [again] marks a held tilt's repeat: released and pressed again, so CarPlay sees a new press.
     */
    data class Knob(val input: KnobInput, val momentary: Boolean, val again: Boolean = false) : Control
    data class Media(val key: MediaKey) : Control
    data class Telephony(val key: CallKey) : Control
    data object Siri : Control
    /** Saves what is on the CarPlay screen; nothing goes to the iPhone. */
    data object Screenshot : Control
    data object Fullscreen : Control
    /** Shows the settings over CarPlay, as CarPlay's car button does; nothing goes to the iPhone. */
    data object Settings : Control
    data object AltscreenWindow : Control
    data object ControlsWindow : Control
    /** Ends the session as closing the window does and starts the connection over. */
    data object Reconnect : Control
    /** Zooms the altscreen's map [steps] times, in when positive (PhoneControl.mapZoom). */
    data class MapZoom(val steps: Int) : Control
    /** Asks the iPhone for the altscreen's next content (the cluster URL). */
    data object NextAltscreenContent : Control
    /** Asks the iPhone for the altscreen's next card layout, through the cluster URL. */
    data object NextAltscreenCards : Control
    /** Asks the iPhone for [content] on the altscreen, as the controls window's modes do. */
    data class ShowAltscreenContent(val content: AltscreenContent) : Control
    /** Turns the app's volume [steps] steps up, or down when negative; nothing goes to the iPhone. */
    data class VolumeStep(val steps: Int) : Control
    /** The game screens' brightness, 5 % a step (GameBrightness); nothing goes to the iPhone. */
    data class BrightnessStep(val steps: Int) : Control
    /** Mutes or unmutes the app; nothing goes to the iPhone. */
    data object MuteToggle : Control
    /** Turns drive mode on or off: the arrows drive the spoofed GPS car; nothing goes to the iPhone. */
    data object DriveMode : Control
    /** Switches the GPS car's gauges between large and small, saved as gps.gauges; nothing goes to the iPhone. */
    data object GaugeSize : Control
    /** Shows or hides the gauges, saved as gps.gauges.show; nothing goes to the iPhone. */
    data object GaugesShow : Control
    /** Switches a game's car display to its next screen (BridgeScreen.toggle). */
    data object CarScreenToggle : Control
    /** Turns Binaural 3D (audio.head) on or off and saves it; nothing goes to the iPhone. */
    data object HeadToggle : Control
    /** A game's CarPlay button: its car display shows CarPlay again (BridgeScreen). */
    data object CarPlayScreen : Control
    /** A game's car button: its car display shows the car's own screen (BridgeScreen). */
    data object CarScreen : Control
    /** A game's button for the app's own screen on its car display (BridgeScreen). */
    data object AppScreen : Control

    /** A car's NAV, MEDIA or PHONE key: CarPlay opens [screen]. */
    data class ShowScreen(val screen: PhoneScreen) : Control

    /** Another app's destination: CarPlay opens the route to it (PhoneControl.directions). */
    data class Directions(val latitude: Double, val longitude: Double) : Control
}

/**
 * Turns keys, joystick inputs and the mouse wheel into a car's knob, media and phone buttons.
 *
 * [source] gives the bindings in force; the Keyboard page's saves replace them.
 *  - Knob tilts and the select, back and home buttons hold until release, so CarPlay can tell a long press.
 *  - Knob turns step at once. A held key steps on every [ControlsConfig.repeatEvery]-th repeat, as upstream's
 *    CarPlayRemoteKeys does.
 * A key is released by its code alone, so a modifier let go first or a binding changed meanwhile cannot leave it held.
 * In a ChairPlay [window], Enter and Esc select and go back before any binding. Called on the GL thread only.
 */
class KeyControls(private val window: Boolean = false, private val source: () -> ControlsConfig) {
    constructor(config: ControlsConfig = ControlsConfig.DEFAULT) : this(false, { config })

    private val config get() = source()

    /** The action each held key started, and how many repeats it has had. */
    private val pressed = HashMap<Any, ControlAction>()
    private val repeats = HashMap<Any, Int>()
    private var scrolled = 0.0
    private var zoomScrolled = 0.0

    /** True while a ChairPlay window has the focus; joysticks act over other apps only with global.joysticks. */
    var windowFocused: () -> Boolean = { true }

    /** The actions held down now. Read from any thread: the controls window shows their buttons pressed. */
    @Volatile var pressedActions: Set<ControlAction> = emptySet()
        private set

    /** Told when [pressedActions] changes. */
    var pressedChanged: () -> Unit = {}

    /** [action] is GLFW_PRESS, GLFW_REPEAT or GLFW_RELEASE; [mods] GLFW's modifier bits. */
    fun key(key: Int, action: Int, mods: Int): Control? =
        handle(key, action) {
            MouseButton.of(key)?.let { return@handle config.bindings[it] }
            val binding = KeyBinding(key, mods and InputNames.MOD_MASK)
            (if (window) ControlsConfig.WINDOW_KEYS[binding] else null) ?: config.bindings[binding]
        }

    /** A joystick's input going [down] or up, held by [binding] as a key is held by its code. */
    fun input(binding: InputBinding, down: Boolean): Control? =
        handle(binding, if (down) GLFW_PRESS else GLFW_RELEASE) {
            config.bindings[binding]?.takeIf { windowFocused() || config.globalJoysticks }
        }.also {
            if (down && binding in pressed) joyRepeats[binding] = clock() + config.joystickRepeatDelay * 1_000_000L
            if (!down) joyRepeats.remove(binding)
        }

    /** Nanoseconds now, for the joysticks' repeats; a test sets its own. */
    var clock: () -> Long = System::nanoTime

    // When each held joystick input repeats next. Windows repeats only keyboard keys, so we make the joysticks' repeats.
    private val joyRepeats = HashMap<InputBinding, Long>()

    /**
     * The repeats now due for held joystick inputs, each paired with its input, as a held key repeats.
     *
     * They start after joystick.repeat.delay and come joystick.repeat.rate times a second.
     * Runs on the window loop's pass; [repeatDue] says when.
     */
    fun joystickRepeats(): List<Pair<InputBinding, Control>> {
        val now = clock()
        val every = 1_000_000_000L / config.joystickRepeatRate
        val out = mutableListOf<Pair<InputBinding, Control>>()
        for ((binding, due) in joyRepeats.toList()) {
            var next = due
            var count = 0
            while (next <= now && count < MAX_CATCH_UP) {
                handle(binding, GLFW_REPEAT) { null }?.let { out += binding to it }
                next += every
                count++
            }
            // After a long stall (a dialog, a drag) go on from now, not with a burst of the missed repeats.
            joyRepeats[binding] = if (count == MAX_CATCH_UP) now + every else next
        }
        return out
    }

    /** Seconds until the next joystick repeat is due; null while none is held. */
    fun repeatDue(): Double? = joyRepeats.values.minOrNull()?.let { maxOf(0L, it - clock()) / 1e9 }

    private fun handle(key: Any, action: Int, find: () -> ControlAction?): Control? {
        val bound = when (action) {
            GLFW_PRESS -> find()?.also {
                pressed[key] = it
                repeats[key] = 0
            }
            else -> pressed[key]
        } ?: return null
        if (action == GLFW_RELEASE) pressed.remove(key)
        pressed.values.toSet().takeIf { it != pressedActions }?.let { pressedActions = it; pressedChanged() }
        return when (bound) {
            ControlAction.KNOB_NEXT -> turn(key, action, 1)
            ControlAction.KNOB_PREVIOUS -> turn(key, action, -1)
            ControlAction.ALTSCREEN_ZOOM_IN -> if (steps(key, action, config.zoomRepeatEvery)) Control.MapZoom(1) else null
            ControlAction.ALTSCREEN_ZOOM_OUT -> if (steps(key, action, config.zoomRepeatEvery)) Control.MapZoom(-1) else null
            ControlAction.VOLUME_UP -> if (steps(key, action)) Control.VolumeStep(1) else null
            ControlAction.VOLUME_DOWN -> if (steps(key, action)) Control.VolumeStep(-1) else null
            ControlAction.BRIGHTNESS_UP -> if (steps(key, action)) Control.BrightnessStep(1) else null
            ControlAction.BRIGHTNESS_DOWN -> if (steps(key, action)) Control.BrightnessStep(-1) else null
            else -> knobHold(bound)?.let { state ->
                when (action) {
                    GLFW_PRESS -> Control.Knob(state, false)
                    GLFW_RELEASE -> Control.Knob(KnobInput(), false)
                    // CarPlay moves the focus once per tilt, so a held tilt presses again.
                    else -> if (bound in PRESSED_AGAIN && steps(key, action)) Control.Knob(state, false, again = true) else null
                }
            } ?: if (action == GLFW_PRESS) pressControl(bound) else null
        }
    }

    /** [dy] as GLFW reports it: 1.0 per mouse notch up, fractions from a touchpad. Down moves focus forward. */
    fun scroll(dy: Double): Control? {
        if (config.wheel == WheelAction.NONE) return null
        scrolled += if (config.wheelInvert) dy else -dy
        val steps = (scrolled / config.notchesPerStep).toInt()
        if (steps == 0) return null
        scrolled -= steps * config.notchesPerStep
        return Control.Knob(KnobInput(wheel = steps), true)
    }

    /** [dy] over the altscreen window: one map zoom step per notch, up zooms in, like a car's zoom control. */
    fun altscreenScroll(dy: Double): Control? {
        zoomScrolled += dy
        val steps = zoomScrolled.toInt()
        if (steps == 0) return null
        zoomScrolled -= steps
        return Control.MapZoom(steps)
    }

    private fun turn(key: Any, action: Int, step: Int): Control? =
        if (steps(key, action)) Control.Knob(KnobInput(wheel = step), true) else null

    /** A step on the press and on every [every]-th repeat of a held key (none when 0); none on release. */
    private fun steps(key: Any, action: Int, every: Int = config.repeatEvery): Boolean =
        when (action) {
            GLFW_PRESS -> true
            GLFW_REPEAT -> {
                val count = (repeats[key] ?: 0) + 1
                repeats[key] = count
                every > 0 && count % every == 0
            }
            else -> {
                repeats.remove(key)
                false
            }
        }
}

/** Full deflection of the knob descriptor's X/Y axes (logical -127..127). */
private const val KNOB_NUDGE = 127

/** Knob holds that press again as they repeat: the tilts, which move the focus. Back acts once. */
private val PRESSED_AGAIN = setOf(ControlAction.KNOB_LEFT, ControlAction.KNOB_RIGHT, ControlAction.KNOB_UP, ControlAction.KNOB_DOWN)

/** The most repeats one pass makes up for a joystick input. */
private const val MAX_CATCH_UP = 10

/** The knob state [action] holds while its key or button is down; null for actions that are no knob hold. */
internal fun knobHold(action: ControlAction): KnobInput? = when (action) {
    ControlAction.KNOB_LEFT -> KnobInput(x = -KNOB_NUDGE)
    ControlAction.KNOB_RIGHT -> KnobInput(x = KNOB_NUDGE)
    ControlAction.KNOB_UP -> KnobInput(y = -KNOB_NUDGE)
    ControlAction.KNOB_DOWN -> KnobInput(y = KNOB_NUDGE)
    ControlAction.SELECT -> KnobInput(select = true)
    ControlAction.BACK -> KnobInput(back = true)
    ControlAction.HOME -> KnobInput(home = true)
    else -> null
}

/** What [action] asks for at once, on its press alone; null for knob holds and turns. */
internal fun pressControl(action: ControlAction): Control? = when (action) {
    ControlAction.FULLSCREEN -> Control.Fullscreen
    ControlAction.MEDIA_PREVIOUS -> Control.Media(MediaKey.PREVIOUS)
    ControlAction.MEDIA_PLAY_PAUSE -> Control.Media(MediaKey.PLAY_PAUSE)
    ControlAction.MEDIA_NEXT -> Control.Media(MediaKey.NEXT)
    ControlAction.CALL_ANSWER -> Control.Telephony(CallKey.ANSWER)
    ControlAction.CALL_END -> Control.Telephony(CallKey.HANG_UP)
    ControlAction.SIRI -> Control.Siri
    ControlAction.MAPS -> Control.ShowScreen(PhoneScreen.NAVIGATION)
    ControlAction.MEDIA_SCREEN -> Control.ShowScreen(PhoneScreen.NOW_PLAYING)
    ControlAction.PHONE -> Control.ShowScreen(PhoneScreen.PHONE)
    ControlAction.SCREENSHOT -> Control.Screenshot
    ControlAction.SETTINGS -> Control.Settings
    ControlAction.ALTSCREEN_WINDOW -> Control.AltscreenWindow
    ControlAction.CONTROLS -> Control.ControlsWindow
    ControlAction.RECONNECT -> Control.Reconnect
    ControlAction.ALTSCREEN_CONTENT -> Control.NextAltscreenContent
    ControlAction.ALTSCREEN_CARDS -> Control.NextAltscreenCards
    ControlAction.VOLUME_MUTE -> Control.MuteToggle
    ControlAction.DRIVE -> Control.DriveMode
    ControlAction.GAUGES -> Control.GaugeSize
    ControlAction.GAUGES_SHOW -> Control.GaugesShow
    ControlAction.CAR_SCREEN -> Control.CarScreenToggle
    ControlAction.HEAD -> Control.HeadToggle
    else -> null
}
