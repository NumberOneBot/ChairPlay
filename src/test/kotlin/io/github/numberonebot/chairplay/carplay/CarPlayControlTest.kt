package io.github.numberonebot.chairplay.carplay

import com.shilapi.xcertplay.airplay.AirPlayContact
import com.shilapi.xcertplay.airplay.AirPlayKnobState
import com.shilapi.xcertplay.airplay.CarPlayMediaButton
import io.github.numberonebot.chairplay.phone.CallKey
import io.github.numberonebot.chairplay.phone.KnobInput
import io.github.numberonebot.chairplay.phone.MediaKey
import io.github.numberonebot.chairplay.phone.PhoneScreen
import io.github.numberonebot.chairplay.phone.TouchPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CarPlayControlTest {
    private class Recorder(var zoomWorks: Boolean = true) : CarPlayWire {
        val sent = mutableListOf<Any>()
        override fun sendKnob(state: AirPlayKnobState, momentary: Boolean) { sent += state to momentary }
        override fun sendMedia(index: Int) { sent += "media" to index }
        override fun sendTelephony(index: Int) { sent += "telephony" to index }
        override fun invokeSiri() { sent += "siri" }
        override fun sendTouch(contacts: List<AirPlayContact>) { sent.add(contacts) }
        override fun changeMapZoomLevel(zoomIn: Boolean): Boolean { sent += "zoom" to zoomIn; return zoomWorks }
        override fun requestUi(url: String) { sent += "ui" to url }
    }

    // A car's NAV, MEDIA and PHONE keys ask CarPlay for these screens, as checked on an iPhone.
    @Test
    fun `each screen key asks CarPlay for its screen by the URL the iPhone opens`() {
        PhoneScreen.entries.forEach(control::showScreen)
        assertEquals(listOf<Any>("ui" to "maps:", "ui" to "nowplaying:", "ui" to "mobilephone:"), wire.sent)
    }

    // The iPhone opens this link as the route in its default navigation app. A comma parts the two numbers, so neither
    // may have one of its own, whatever the PC's language.
    @Test
    fun `directions ask CarPlay for the route to the place in the PC's every language`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            control.directions(50.3447, -6.95190004)
        } finally {
            Locale.setDefault(before)
        }
        assertEquals(listOf<Any>("ui" to "geo-navigation:///directions?destination=50.344700,-6.951900"), wire.sent)
    }

    private val wire = Recorder()
    private val control = CarPlayControl(wire)

    @Test
    fun `every knob field reaches the same field of the knob state`() {
        control.knob(KnobInput(select = true, home = true, back = true, x = -127, y = 127, wheel = 3), false)
        assertEquals(listOf<Any>(AirPlayKnobState(select = true, home = true, back = true, x = -127, y = 127, wheel = 3) to false), wire.sent)
    }

    // Whatever sends it (keys, a gamepad, a wheel, a game's buttons), Back goes through here: its time is kept.
    @Test
    fun `Back sent to the iPhone is marked, other knob inputs are not`() {
        CarBack.pressed(System.nanoTime() - 2_000_000_000L)
        control.knob(KnobInput(select = true), false)
        assertEquals(false, CarBack.justPressed())
        control.knob(KnobInput(back = true), false)
        assertEquals(true, CarBack.justPressed())
    }

    @Test
    fun `a wheel step stays momentary and a hold does not`() {
        control.knob(KnobInput(wheel = 1), true)
        control.knob(KnobInput(), false)
        assertEquals(listOf<Any>(AirPlayKnobState(wheel = 1) to true, AirPlayKnobState() to false), wire.sent)
    }

    @Test
    fun `each media key sends the button index upstream defines`() {
        MediaKey.entries.forEach(control::media)
        assertEquals(
            listOf<Any>(
                "media" to CarPlayMediaButton.PREVIOUS, "media" to CarPlayMediaButton.PLAY_PAUSE, "media" to CarPlayMediaButton.NEXT,
                "media" to CarPlayMediaButton.PLAY, "media" to CarPlayMediaButton.PAUSE,
            ),
            wire.sent,
        )
    }

    @Test
    fun `answer is telephony 1 and hang up 3`() {
        control.call(CallKey.ANSWER)
        control.call(CallKey.HANG_UP)
        assertEquals(listOf<Any>("telephony" to 1, "telephony" to 3), wire.sent)
    }

    @Test
    fun `the voice assistant invokes Siri`() {
        control.voiceAssistant()
        assertEquals(listOf<Any>("siri"), wire.sent)
    }

    @Test
    fun `a touch point keeps its id, position and state`() {
        control.touch(listOf(TouchPoint(2, 0.25, 0.75, true), TouchPoint(0, 1.0, 0.0, false)))
        assertEquals(listOf<Any>(listOf(AirPlayContact(2, 0.25, 0.75, true), AirPlayContact(0, 1.0, 0.0, false))), wire.sent)
    }

    @Test
    fun `map zoom calls the session once per step in the direction of the sign`() {
        assertTrue(control.mapZoom(2))
        assertTrue(control.mapZoom(-1))
        assertEquals(listOf<Any>("zoom" to true, "zoom" to true, "zoom" to false), wire.sent)
    }

    @Test
    fun `map zoom reports a phone that has no map`() {
        wire.zoomWorks = false
        assertFalse(control.mapZoom(1))
    }
}
