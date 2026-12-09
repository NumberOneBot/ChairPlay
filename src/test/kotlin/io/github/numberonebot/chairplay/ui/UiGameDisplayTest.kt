package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.GameDisplays
import io.github.numberonebot.chairplay.phone.Dock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A game's car display on the Display page (owner, 2026-12-08): shown in place of the settings, held while the game
 * gives it; once the game is gone, a display value saved on the page drops it for the file's.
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

    private val scania = CarDisplay(2160, 1182, 355, rightHandDrive = true, dock = Dock.DRIVER, roundedCorners = true)

    @Test
    fun `the state carries the game's display with the height its width and aspect give, and whether it is held`() {
        assertEquals(null, controller().state()["gameDisplay"])

        val ui = controller(game = Game(scania, held = true))

        assertEquals(
            mapOf(
                "width" to 2160, "height" to 1182, "widthMm" to 355, "heightMm" to 194, "rightHandDrive" to true,
                "dock" to "driver", "roundedCorners" to true, "held" to true,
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
    }

    @Test
    fun `while the game gives it, or for another setting, the game's display stays`() {
        val held = Game(scania, held = true)
        controller(game = held).saveSettings(mapOf("display.dock" to "bottom"))
        assertFalse(held.dropped)

        val gone = Game(scania, held = false)
        controller(game = gone).saveSettings(mapOf("display.fps" to "30"))
        assertFalse(gone.dropped)
    }
}
