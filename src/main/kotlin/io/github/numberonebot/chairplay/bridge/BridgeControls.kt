package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.input.knobHold
import io.github.numberonebot.chairplay.input.pressControl
import io.github.numberonebot.chairplay.phone.KnobInput

/**
 * The controls a game sends (telemetry flag bit 9).
 *
 * [buttons] are held now. The step counters are running totals; the app acts on their change between records.
 * [wheelNotches] (+ down) is a mouse wheel over CarPlay, which the app's wheel settings turn into knob steps.
 */
data class GameControls(val buttons: Int, val knobSteps: Int, val zoomSteps: Int, val volumeSteps: Int, val wheelNotches: Int = 0)

/**
 * Turns a game's controls into the app's, comparing each record with the one before.
 *
 *  - knob tilts, select, back and home: held while their bits are set;
 *  - other buttons: pressed as their bits turn on;
 *  - counters: their steps since the last record turn the knob, zoom the AltScreen and step the volume.
 * The first record only sets the baseline. A null record (game quiet, gone or sending no controls) releases what was held.
 * Called on the window loop only.
 */
class BridgeControls {
    @Volatile var send: (Control) -> Unit = {}
    /** Turns mouse wheel notches (+ down) into a control, as the app's own wheel does (KeyControls.scroll); null: none. */
    @Volatile var wheel: (Int) -> Control? = { null }

    private var last: GameControls? = null

    fun update(now: GameControls?) {
        val was = last
        last = now
        if (was == null) return
        if (now == null) {
            if (held(was) != KnobInput()) send(Control.Knob(KnobInput(), false))
            return
        }
        held(now).takeIf { it != held(was) }?.let { send(Control.Knob(it, false)) }
        for ((bit, action) in PRESSES) {
            if (now.buttons and bit != 0 && was.buttons and bit == 0) pressControl(action)?.let(send)
        }
        if (now.buttons and CARPLAY != 0 && was.buttons and CARPLAY == 0) send(Control.CarPlayScreen)
        if (now.buttons and CAR != 0 && was.buttons and CAR == 0) send(Control.CarScreen)
        if (now.buttons and APP != 0 && was.buttons and APP == 0) send(Control.AppScreen)
        // Int arithmetic wraps as the game's 32-bit counter does.
        (now.knobSteps - was.knobSteps).takeIf { it != 0 }?.let { send(Control.Knob(KnobInput(wheel = it), true)) }
        (now.zoomSteps - was.zoomSteps).takeIf { it != 0 }?.let { send(Control.MapZoom(it)) }
        (now.volumeSteps - was.volumeSteps).takeIf { it != 0 }?.let { send(Control.VolumeStep(it)) }
        (now.wheelNotches - was.wheelNotches).takeIf { it != 0 }?.let { wheel(it)?.let(send) }
    }

    /** The knob state of the held buttons, merged the way KnobOwners merges its owners. */
    private fun held(controls: GameControls): KnobInput {
        val states = HOLDS.filter { (bit, _) -> controls.buttons and bit != 0 }.mapNotNull { (_, action) -> knobHold(action) }
        return KnobInput(
            select = states.any { it.select }, home = states.any { it.home }, back = states.any { it.back },
            x = states.sumOf { it.x }.coerceIn(-127, 127), y = states.sumOf { it.y }.coerceIn(-127, 127),
        )
    }

    private companion object {
        /** The buttons' bits in [GameControls.buttons], as docs/INTEGRATIONS.md documents them for games. */
        val HOLDS = listOf(
            1 shl 0 to ControlAction.KNOB_LEFT, 1 shl 1 to ControlAction.KNOB_RIGHT, 1 shl 2 to ControlAction.KNOB_UP,
            1 shl 3 to ControlAction.KNOB_DOWN, 1 shl 4 to ControlAction.SELECT, 1 shl 5 to ControlAction.BACK,
            1 shl 6 to ControlAction.HOME,
        )
        val PRESSES = listOf(
            1 shl 7 to ControlAction.VOLUME_MUTE, 1 shl 8 to ControlAction.MEDIA_PREVIOUS,
            1 shl 9 to ControlAction.MEDIA_PLAY_PAUSE, 1 shl 10 to ControlAction.MEDIA_NEXT,
            1 shl 11 to ControlAction.CALL_ANSWER, 1 shl 12 to ControlAction.CALL_END, 1 shl 13 to ControlAction.SIRI,
        )
        /** The game's own CarPlay button, bound to no key: its car display shows CarPlay again (BridgeScreen). */
        const val CARPLAY = 1 shl 14
        /** The game's own car button, bound to no key: its car display shows the car's own screen (BridgeScreen). */
        const val CAR = 1 shl 15
        /** The game's own button for the app's screen, bound to no key (BridgeScreen). */
        const val APP = 1 shl 16
    }
}
