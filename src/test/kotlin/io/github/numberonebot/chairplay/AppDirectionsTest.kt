package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.BridgeScreen
import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.config.configWith
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.phone.CallKey
import io.github.numberonebot.chairplay.phone.ClusterControl
import io.github.numberonebot.chairplay.phone.KnobInput
import io.github.numberonebot.chairplay.phone.MediaKey
import io.github.numberonebot.chairplay.phone.PhoneControl
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.phone.Protocol
import io.github.numberonebot.chairplay.phone.ScreenKind
import io.github.numberonebot.chairplay.phone.TouchPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** Another app's destination on its way to the iPhone. */
class AppDirectionsTest {
    private val config = configWith()
    private val touchSender = Executors.newSingleThreadExecutor()
    private val asked = mutableListOf<Pair<Double, Double>>()
    private val link = object : PhoneLink {
        override val protocol = Protocol.CARPLAY
        override val control = object : PhoneControl {
            override fun knob(input: KnobInput, momentary: Boolean) {}
            override fun media(key: MediaKey) {}
            override fun call(key: CallKey) {}
            override fun voiceAssistant() {}
            override fun touch(points: List<TouchPoint>) {}
            override fun mapZoom(steps: Int) = false
            override fun directions(latitude: Double, longitude: Double) { asked += latitude to longitude }
        }
        override val cluster: ClusterControl? = null
        override fun nightMode(on: Boolean) = false
        override fun keyframe(screen: ScreenKind) {}
        override val heardNanos = 0L
    }
    private var active: PhoneLink? = null
    private val controls = AppControls(
        bindings = AtomicReference(ControlsConfig.DEFAULT),
        volume = Volume(),
        brightness = GameBrightness(status = {}),
        screen = BridgeScreen {},
        driving = Driving(config.gps),
        altView = AltscreenView(config.dir, config, VideoWindow(320, 240), touchSender, { null }, {}),
        touchSender = touchSender,
        active = { active },
        screenshots = {},
        reconnect = {},
        fullscreen = {},
        controlsPass = {},
        changed = {},
    )

    @After fun stop() {
        touchSender.shutdownNow()
    }

    @Test
    fun `directions reach the connected iPhone`() {
        assertFalse(controls.page.directions(50.34, 6.95))
        active = link
        assertTrue(controls.page.directions(50.34, 6.95))

        touchSender.submit {}.get()
        assertEquals(listOf(50.34 to 6.95), asked)
    }
}
