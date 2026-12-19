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
 * The GPS car for the GPS page and its experiments: drive mode, scripted driving, and CarPlay screenshots.
 * Each change applies on the window loop's next pass, which [window]'s repaint wakes.
 */
internal fun uiDriving(driving: Driving, window: VideoWindow, screenshots: () -> Unit, log: (String) -> Unit) = object : UiDriving {
    init {
        // When a game appears or bridge.telemetry turns off, the repaint wakes a loop waiting for events.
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
 * One pass of the window loop on the main thread; returns the seconds until the next one is due.
 *
 *  - Joystick changes go to drive mode when a drive action holds them, else through the bindings to [controls].
 *  - The GPS car then runs its pass with the axes read.
 *  - Joysticks are polled while any is present.
 *  - Drive mode, however it changed, updates the title.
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
    listOfNotNull(
        due, globalDue, controls.volumeTitlePass(), controls.keys.repeatDue(), DriveControl.GAMEPAD_POLL_SECONDS.takeIf { joysticks.any },
    ).minOrNull()
}

/**
 * Sends each joystick change to drive mode when a drive action holds it, else through the bindings to [send].
 *
 * Each input owns its own knob hold, so releasing it lets go of nothing a key or another input holds.
 */
internal fun routeJoystick(changes: List<Pair<InputBinding, Boolean>>, drive: DriveControl, keys: KeyControls, send: (Control?, String) -> Unit) =
    changes.forEach { (binding, down) -> if (!drive.input(binding, down)) send(keys.input(binding, down), "joy:$binding") }
