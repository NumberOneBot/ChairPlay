package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.GameDisplays
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.TouchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A game's car display on the Display page: shown in place of the settings, held while the game sends it.
 * Once the game quits, a display value saved on the page drops it for the file's.
 */
class UiGameDisplayTest : UiControllerFixture() {
    private class Game(var display: CarDisplay?, var held: Boolean) : GameDisplays {
        var dropped = false
        override fun gameDisplay() = display
        override fun gameDisplayHeld() = held
        override fun dropGameDisplay() {
            dropped = true
            display = null
            held = false
        }
    }

    private val scania = CarDisplay(2160, 1182, 355, rightHandDrive = true, dock = Dock.DRIVER, roundedCorners = true, fps = 30,
        touch = TouchMode.SWIPE)

    @Test
    fun `the state carries the game's display with the height its width and aspect give, and whether it is held`() {
        assertEquals(null, controller().state()["gameDisplay"])

        val ui = controller(game = Game(scania, held = true))

        assertEquals(
            mapOf(
                "width" to 2160, "height" to 1182, "widthMm" to 355, "heightMm" to 194, "rightHandDrive" to true,
                "dock" to "driver", "roundedCorners" to true,
                "safe" to mapOf("top" to 0, "left" to 0, "right" to 0, "bottom" to 0), "drawOutsideSafe" to true, "fps" to 30, "touch" to "swipe",
                "held" to true,
            ),
            ui.state()["gameDisplay"],
        )
    }

    @Test
    fun `a display value saved once the game is gone drops the game's display`() {
        val game = Game(scania, held = false)
        val ui = controller(game = game)

        ui.saveSettings(mapOf("display.width" to "1920"))

        assertTrue(game.dropped)
        assertEquals(null, ui.state()["gameDisplay"])

        for (setting in listOf("display.fps" to "45", "display.touch" to "tap")) {
            val another = Game(scania, held = false)
            controller(game = another).saveSettings(mapOf(setting))
            assertTrue(another.dropped)
        }
    }

    @Test
    fun `while the game gives it, or for another setting, the game's display stays`() {
        val held = Game(scania, held = true)
        controller(game = held).saveSettings(mapOf("display.dock" to "bottom"))
        assertFalse(held.dropped)

        val gone = Game(scania, held = false)
        controller(game = gone).saveSettings(mapOf("display.theme" to "dark"))
        assertFalse(gone.dropped)
    }
}
