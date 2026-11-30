package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.drive.CarInput
import io.github.numberonebot.chairplay.drive.DriveControl
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.InputBinding
import io.github.numberonebot.chairplay.input.JoystickInputs
import io.github.numberonebot.chairplay.input.KeyControls
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.ui.UiDriving

/**
 * The GPS car as the GPS page and its experiments reach it: drive mode, the car driven by a script, and the CarPlay
 * screens saved. Each change goes in on the next pass of the window loop, which [window]'s repaint wakes.
 */
internal fun uiDriving(driving: Driving, window: VideoWindow, screenshots: () -> Unit, log: (String) -> Unit) = object : UiDriving {
    init {
        // A game found, or bridge.telemetry saved off: the repaint wakes a loop waiting for an event, to follow or close it.
        driving.wake = window::repaint
    }

    override fun driveMode(on: Boolean): Boolean {
        val done = driving.driveMode(on)
        if (done) log("drive mode ${if (on) "on" else "off"} from the GPS page")
        window.repaint()
        return done
    }

    override fun gpsDrive(throttle: Double, brake: Double, steer: Double): Boolean {
        driving.control.scripted = CarInput(throttle, brake, steer)
        window.repaint()
        return driving.settings.enabled
    }

    override fun screenshot(): Boolean = true.also { screenshots() }
}

/**
 * The window loop's pass, on the main thread: every joystick's changes, which drive mode takes when a drive action holds
 * them and the bindings map to the rest ([KeyControls.input], sent to [controls]), then the GPS car's pass with the axes read;
 * joysticks are looked at now and then while any is present; then drive mode, however it came or went, for a title.
 */
internal fun windowPass(driving: Driving, controls: AppControls, joysticks: JoystickInputs, driveTitle: (Boolean) -> Unit): () -> Double? = {
    val globalDue = controls.global.pass()
    val inputs = joysticks.pass()
    driving.control.axes = inputs.axes
    driving.control.gamepad = joysticks.any
    routeJoystick(inputs.changes, driving.control, controls.keys) { control, owner -> controls.send(control, owner = owner) }
    controls.keys.joystickRepeats().forEach { (binding, control) -> controls.send(control, owner = "joy:$binding") }
    val due = driving.pass()
    driveTitle(driving.control.keyboard)
    listOfNotNull(due, globalDue, controls.volumeTitlePass(), controls.keys.repeatDue(), DriveControl.GAMEPAD_POLL_SECONDS.takeIf { joysticks.any }).minOrNull()
}

/**
 * Each joystick change to drive mode when a drive action holds it, else to [send] as what the bindings make of it, each input
 * the knob owner of its own hold, so its release lets go of nothing a key or another input holds.
 */
internal fun routeJoystick(changes: List<Pair<InputBinding, Boolean>>, drive: DriveControl, keys: KeyControls, send: (Control?, String) -> Unit) =
    changes.forEach { (binding, down) -> if (!drive.input(binding, down)) send(keys.input(binding, down), "joy:$binding") }
