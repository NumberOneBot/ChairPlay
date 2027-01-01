package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.WindowSize

// What the screens and the app ask of each other: the app's actions and windows as the screens see them,
// and the GPS page's and start screen's hooks into the app.

/** What the screens ask the app to do with the iPhone. */
interface UiActions {
    /** Starts connecting, as the app does on its own with ui.autoconnect. */
    fun connect()

    /** Ends the session or bring-up and starts a new one, as Ctrl+R does. */
    fun reconnect()

    /** Ends the session or bring-up; none starts until Connect. */
    fun disconnect()
}

/** A window of the app the settings screen shows and hides: the AltScreen's, the controls'. */
interface UiWindow {
    val visible: Boolean

    /** False while the window waits, hidden, for a setting to turn it on: the AltScreen's while altscreen.enabled is off. */
    val available: Boolean get() = true

    /** Safe from any thread: the window shows or hides on its own thread soon after. */
    fun setShown(shown: Boolean)
}

/** A window that shows a picture, for its page's Actual size: the main window, the AltScreen's. */
interface UiMainWindow {
    /** False while the window waits, hidden, for a setting to turn it on: it has no Actual size meanwhile. */
    val available: Boolean get() = true

    /** The client area, in screen pixels. */
    val width: Int
    val height: Int

    /** The smallest client area its edges and a resize can reach, in screen pixels: Windows' display scale grows it. */
    val minWidth: Int get() = 0
    val minHeight: Int get() = 0

    /** The picture it shows now, one screen pixel per picture pixel at Actual size; null for the display size the app started with. */
    val picture: WindowSize? get() = null

    /** Safe from any thread: resizes the client area to [width] x [height] screen pixels soon after. */
    fun resizeTo(width: Int, height: Int)
}

/** The picture the window shows, or [display] before its stream says otherwise. */
internal fun UiMainWindow.pictureOr(display: WindowSize) = picture ?: display

/** The window's client area, its picture (else [display]), and its smallest size, for its page's Actual size. */
internal fun UiMainWindow.sizes(display: WindowSize): Map<String, Int> {
    val picture = pictureOr(display)
    return mapOf(
        "width" to width, "height" to height, "pictureWidth" to picture.width,
        "pictureHeight" to picture.height, "minWidth" to minWidth, "minHeight" to minHeight,
    )
}

/**
 * The Application page's demos. Safe from any thread.
 *
 *  - On the AltScreen, one at a time: the HUD's "maneuvers" or "lanes", or "gauges".
 *  - A car's speed for the volume to follow (audio.speed.volume), without a game.
 */
interface UiDemo {
    /** The demo playing, or null. */
    val playing: String?

    /** Whether one can play: the AltScreen is on. */
    val available: Boolean

    /** Plays [kind], in place of one playing, or stops it (null); false when the AltScreen is off. */
    fun play(kind: String?): Boolean

    /** The speed the volume follows, in km/h, 0 for none; null while a game sends its car's. */
    val speed: Int? get() = null

    /** Lets the volume follow a car at [kmh]; false while a game sends its car's speed. */
    fun drive(kmh: Int): Boolean = false
}

/**
 * The AltScreen's window drawing a safe area for a moment. Safe from any thread.
 *
 * Insets are in pixels of a [width] x [height] frame, as the settings now give it; the window scales them to its picture.
 */
fun interface UiSafeAreaFrame {
    fun show(top: Int, bottom: Int, left: Int, right: Int, width: Int, height: Int)
}

/** The controls window's page: the car's buttons, and what it shows beside them. Safe from any thread. */
interface UiControls {
    /**
     * Presses ([down]) or releases the button [action] names: a key of input.properties without its "key."
     * ("knob.select", "volume.up"). False when there is no such button.
     */
    fun control(action: String, down: Boolean): Boolean

    /**
     * A key pressed on a page, handed on as if pressed on the window; false when it does nothing there.
     *
     * The page has the keyboard while it shows. [name] is as input.properties writes it ("Shift+F11"); [phase] is
     * "press", "repeat" or "release". With [everything] (the controls window's page) every key works. Over the
     * settings, only keys that neither move about the page nor type work.
     */
    fun key(name: String, phase: String, everything: Boolean): Boolean = false
    fun keyboardFocus(client: String, focused: Boolean) {}

    /** Shows [content] ("hud", "map", "map-card", "card") on the AltScreen; false when it cannot be shown. */
    fun altscreenContent(content: String): Boolean

    /** Opens the phone's route to another app's place, in degrees; false without a connected phone. */
    fun directions(latitude: Double, longitude: Double): Boolean = false

    /** Sets the app's volume to [level] percent (the Audio page's slider), unmuting it; false when there is none. */
    fun volume(level: Int): Boolean = false

    /** What the page shows beside the buttons: their keys, the volume, the AltScreen's content, whether Alt is held. */
    fun state(): Map<String, Any?>
}

/**
 * What the GPS page and its experiments ask of the app through the API: see [UiApi.driveMode], [UiApi.gpsDrive] and
 * [UiApi.screenshot].
 */
interface UiDriving {
    fun driveMode(on: Boolean): Boolean

    fun gpsDrive(throttle: Double, brake: Double, steer: Double): Boolean

    fun screenshot(): Boolean
}

/** What the start screen hears of the phone's sessions: one going active, one ending, and the car button. */
interface UiSessions {
    fun sessionActive()

    fun sessionEnded()

    /** The settings screen covers the phone's. */
    fun carButton()
}
