package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.KnobOwners
import io.github.numberonebot.chairplay.phone.PhoneControl
import io.github.numberonebot.chairplay.phone.PhoneLink
import java.util.concurrent.ExecutorService

/**
 * Sends the iPhone's controls to a session on [touchSender], so they stay in order with taps and keys.
 *
 * A control whose session ended before its turn is dropped. Each session starts with no knob owners.
 */
internal class PhoneSender(
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val altView: AltscreenView,
) {
    private val knobOwners = KnobOwners()
    private var knobSession: PhoneLink? = null
    private var phone: PhoneControl? = null

    fun send(control: Control, owner: String, session: PhoneLink) = touchSender.execute {
        if (active() !== session) return@execute
        if (knobSession !== session) {
            knobOwners.clear()
            knobSession = session
            phone = session.control
        }
        val target: PhoneControl = phone ?: return@execute
        when (control) {
            is Control.Knob -> knobOwners.route(owner, control).forEach { target.knob(it.input, it.momentary) }
            is Control.Media -> target.media(control.key)
            is Control.Telephony -> target.call(control.key)
            Control.Siri -> target.voiceAssistant()
            is Control.ShowScreen -> target.showScreen(control.screen)
            is Control.Directions -> target.directions(control.latitude, control.longitude)
            is Control.MapZoom -> target.mapZoom(control.steps)
            Control.NextAltscreenContent, Control.NextAltscreenCards, is Control.ShowAltscreenContent ->
                altView.step(control, session)
            // Handled in AppControls.actLocally.
            Control.Fullscreen,
            Control.GaugeSize,
            Control.GaugesShow,
            Control.CarScreenToggle,
            Control.HeadToggle,
            Control.Reconnect,
            Control.Settings,
            Control.CarPlayScreen,
            Control.CarScreen,
            Control.AppScreen,
            Control.Screenshot,
            Control.ControlsWindow,
            Control.AltscreenWindow,
            is Control.BrightnessStep,
            is Control.VolumeStep,
            Control.MuteToggle,
            Control.DriveMode,
            -> Unit
        }
    }
}
