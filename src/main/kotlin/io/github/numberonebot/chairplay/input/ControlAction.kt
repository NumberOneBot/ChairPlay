package io.github.numberonebot.chairplay.input

/**
 * Everything an input can be bound to, with the setting that names its inputs and the ones it has by default. An action
 * the file leaves out gives up a default input the file binds to another action: the user's line always wins (owner,
 * 2026-11-29). One that is not [global] acts only in ChairPlay's windows, never as a global shortcut. A [drive] action
 * works only in drive mode and is bound apart from the others, so the arrows can tilt the knob and work the pedals; an
 * [analog] one takes only axes.
 */
enum class ControlAction(
    val key: String, val defaults: String, val description: String,
    val global: Boolean = true, val drive: Boolean = false, val analog: Boolean = false,
) {
    KNOB_LEFT("key.knob.left", "Left, Pad Left", "tilt the knob left: focus moves left"),
    KNOB_RIGHT("key.knob.right", "Right, Pad Right", "tilt the knob right"),
    KNOB_UP("key.knob.up", "Up, Pad Up", "tilt the knob up"),
    KNOB_DOWN("key.knob.down", "Down, Pad Down", "tilt the knob down"),
    KNOB_NEXT("key.knob.next", "Tab", "turn the knob one step forward"),
    KNOB_PREVIOUS("key.knob.previous", "Shift+Tab", "turn the knob one step back"),
    SELECT("key.select", "Enter, Space, Pad A", "knob select"),
    BACK("key.back", "Escape, Backspace, Pad B", "back"),
    HOME("key.home", "Home", "CarPlay home screen"),
    MEDIA_PREVIOUS("key.media.previous", "MediaPrevious, F7", "previous track"),
    MEDIA_PLAY_PAUSE("key.media.playpause", "MediaPlayPause, F8", "play or pause"),
    MEDIA_NEXT("key.media.next", "MediaNext, F9", "next track"),
    CALL_ANSWER("key.call.answer", "F3", "answer a call"),
    CALL_END("key.call.end", "F4", "end a call"),
    SIRI("key.siri", "S", "Siri"),
    // Not global: F1 in a game is the game's own help (owner, 2026-11-29).
    SETTINGS("key.settings", "F1", "open the settings", global = false),
    RECONNECT("key.reconnect", "Ctrl+R", "end the CarPlay session gracefully and connect again"),
    SCREENSHOT("key.screenshot", "F12", "save the CarPlay screen as a PNG in the screenshots folder"),
    FULLSCREEN("key.fullscreen", "F", "toggle the focused CarPlay or AltScreen window's full screen mode"),
    ALTSCREEN_CONTENT("key.altscreen.content", "F11", "switch the AltScreen between the HUD and the map view picked last"),
    ALTSCREEN_ZOOM_IN("key.altscreen.zoom.in", "Equal, Shift+Equal, KP_Add, Pad RB", "zoom the AltScreen map in"),
    ALTSCREEN_ZOOM_OUT("key.altscreen.zoom.out", "Minus, KP_Subtract, Pad LB", "zoom the AltScreen map out"),
    ALTSCREEN_CARDS("key.altscreen.cards", "Shift+F11", "move the AltScreen's ETA and turn card: auto, left, right, top"),
    VOLUME_UP("key.volume.up", "Ctrl+Up", "turn ChairPlay's own volume up (Windows' volume stays)"),
    VOLUME_DOWN("key.volume.down", "Ctrl+Down", "turn ChairPlay's own volume down"),
    VOLUME_MUTE("key.volume.mute", "Ctrl+M", "mute or unmute ChairPlay"),
    DRIVE("key.drive", "F2", "drive the GPS car: the drive inputs then work the pedals and steer, until pressed again"),
    GAUGES("key.gauges", "Shift+F10, Pad Back","switch the GPS car's gauges between large and small, and save it"),
    GAUGES_SHOW("key.gauges.show", "F10", "show or hide the GPS car's gauges"),
    CAR_SCREEN("key.car.screen", "", "switch a game's car display between CarPlay and the car's own screen"),
    // Its own input acts over another app either way, or it could never be switched back on from a game.
    JOYSTICKS_GLOBAL("key.global.joysticks", "", "let gamepad and wheel inputs act while another app has the focus, or not, and save it"),
    THROTTLE("key.throttle", "Up, Pad RT", "accelerate the GPS car, in drive mode", drive = true),
    BRAKE("key.brake", "Down, Pad LT", "brake the GPS car, in drive mode", drive = true),
    STEER_LEFT("key.steer.left", "Left", "steer the GPS car left, in drive mode", drive = true),
    STEER_RIGHT("key.steer.right", "Right", "steer the GPS car right, in drive mode", drive = true),
    STEERING("key.steering", "Pad LeftX", "steer the GPS car by an axis, in drive mode", drive = true, analog = true),
}
