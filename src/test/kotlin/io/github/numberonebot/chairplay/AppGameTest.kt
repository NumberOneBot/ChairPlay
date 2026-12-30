package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.FakeFrameSink
import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.configWith
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.Volume
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

class AppGameTest {
    private val config = configWith()
    private val touchSender = Executors.newSingleThreadExecutor()
    private val driving = Driving(config.gps)
    private val screens = GameScreens(config, FakeFrameSink()) { _, _ -> }
    private val controls = AppControls(
        bindings = AtomicReference(ControlsConfig.DEFAULT),
        volume = Volume(),
        brightness = screens.brightness,
        screen = screens.screen,
        driving = driving,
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

    // The window loop hears the game's display, and an error there closes ChairPlay.
    @Test
    fun `a game's display with a settings file that cannot be read leaves the one in force`() {
        wireGame(driving.game, controls, config, screens, touchSender, { null }) {}
        val first = CarDisplay(800, 480, 180)
        driving.game.display(first)
        val file = config.dir.resolve("settings.properties")
        val good = Files.readString(file)
        Files.writeString(file, good + "display.fps=90\n")

        driving.game.display(CarDisplay(1280, 720, 300))
        assertEquals(first, config.gameDisplay())

        Files.writeString(file, good)
        driving.game.display(CarDisplay(1024, 600, 220))
        assertEquals(1024, config.gameDisplay()?.width)
    }
}
