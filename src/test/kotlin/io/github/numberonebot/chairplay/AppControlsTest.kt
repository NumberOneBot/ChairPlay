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
    private val brightness = GameBrightness(status = {})
    private val controls = AppControls(
        bindings = AtomicReference(ControlsConfig.DEFAULT),
        volume = Volume(),
        brightness = brightness,
        screen = BridgeScreen {},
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
}
