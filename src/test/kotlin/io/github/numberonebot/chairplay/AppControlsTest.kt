package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.BridgeScreen
import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.bridge.GameBrightnessSet
import io.github.numberonebot.chairplay.config.configWith
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.VideoWindow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

// The page's state carries the game screens' brightness as the bindings leave it, so a game's window follows at once.
// With no app sending there is none, so the window keeps the app's own.
class AppControlsTest {
    private val config = configWith()
    private val touchSender = Executors.newSingleThreadExecutor()
    private val appSteps = mutableListOf<Int>()
    private val brightness = GameBrightness(status = {}, stepApp = appSteps::add)
    private val screen = BridgeScreen {}
    private val controls = AppControls(
        bindings = AtomicReference(ControlsConfig.DEFAULT),
        volume = Volume(),
        brightness = brightness,
        screen = screen,
        driving = Driving(config.gps),
        altView = AltscreenView(config.dir, config, VideoWindow(320, 240), touchSender, { null }, {}),
        touchSender = touchSender,
        active = { null },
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
    fun `a brightness step shows in the page's state`() {
        assertNull(controls.page.state()["brightness"])

        brightness.given(GameBrightnessSet(80, 1))
        assertEquals(80, controls.page.state()["brightness"])

        controls.send(Control.BrightnessStep(-1))
        assertEquals(75, controls.page.state()["brightness"])
    }

    // With no iPhone the app's screen shows in CarPlay's place.
    @Test
    fun `a brightness step goes to the app while its own screen shows`() {
        brightness.given(GameBrightnessSet(80, 1))
        screen.app(true)
        controls.send(Control.BrightnessStep(-1))
        screen.carButton()
        controls.send(Control.BrightnessStep(1))
        screen.appButton()
        controls.send(Control.BrightnessStep(1))
        assertEquals(listOf(-1, 1), appSteps)
        assertEquals(85, brightness.percent)
    }
}
