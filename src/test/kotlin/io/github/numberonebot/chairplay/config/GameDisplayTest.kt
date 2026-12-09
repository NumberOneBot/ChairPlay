package io.github.numberonebot.chairplay.config

import com.shilapi.xcertplay.airplay.AirPlayInfoPlist
import io.github.numberonebot.chairplay.phone.Dock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A game's car display (telemetry bit 10) over display.* for the next connections, until the app restarts, never
 * written to the file (owner, 2026-11-24).
 */
class GameDisplayTest {
    // Its millimetres give the width; the height follows the picture's aspect, whatever the file says of either.
    @Test
    fun `a game's car display is in force at the next connections, the file untouched`() {
        val config = configWith("display.width=1280", "display.height=720", "display.physical.height.mm=90", "display.ppi=150")

        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180)))
        val main = config.airPlayNow().main
        assertEquals(800 to 480, main.widthPixels to main.heightPixels)
        assertEquals(180 to 108, main.widthPhysicalMm to main.heightPhysicalMm)
        // What the page compares its values with stays the file's: nothing there waits for a reconnect.
        assertEquals("1280", config.now().values["display.width"])
    }

    @Test
    fun `the display in force is not taken again`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180")

        assertFalse(config.takeGameDisplay(CarDisplay(800, 480, 180)))
        assertTrue(config.takeGameDisplay(CarDisplay(1280, 720, 300)))
        assertFalse(config.takeGameDisplay(CarDisplay(1280, 720, 300)))
        assertTrue(config.now().takeGameDisplay(CarDisplay(800, 480, 180)))
        assertEquals(800, config.now().display.width)
    }

    // The driving side and the dock (a record of 144 bytes) over display.right.hand.drive and display.dock, a change of
    // either alone a change of display.
    @Test
    fun `a game's driving side and dock are in force at the next connections`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180")

        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = true, dock = Dock.BOTTOM)))
        val next = config.airPlayNow()
        assertTrue(next.rightHandDrive)
        assertEquals(AirPlayInfoPlist.DOCK_EDGE_BOTTOM, next.main.viewAreas!!.single().dockEdge)
        assertFalse(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = true, dock = Dock.BOTTOM)))
        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = true, dock = Dock.DRIVER)))
        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = false, dock = Dock.DRIVER)))
        assertEquals(AirPlayInfoPlist.DOCK_EDGE_DRIVER_SIDE, config.airPlayNow().main.viewAreas!!.single().dockEdge)
    }

    // Rounded corners from the game over display.corners, a change of them a change of display; a game that says nothing
    // of them leaves the file's (owner, 2026-12-09).
    @Test
    fun `a game's rounded corners are in force, and the file's corners when the game says nothing of them`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.corners=square")

        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180, roundedCorners = true)))
        assertEquals(null, config.airPlayNow().main.mainDisplayCornerMasks)
        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180)))
        assertEquals(true, config.airPlayNow().main.mainDisplayCornerMasks)
        val rounded = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.corners=rounded")
        assertTrue(rounded.takeGameDisplay(CarDisplay(640, 480, 180)))
        assertEquals(null, rounded.airPlayNow().main.mainDisplayCornerMasks)
    }

    // Held while the game gives it; the game gone, still in force but no longer held, until dropped (the Display page saved
    // a value of its own): then the file's is in force again (owner, 2026-12-08).
    @Test
    fun `a game's display is held while the game gives it, and dropped for the file's`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180")

        config.takeGameDisplay(CarDisplay(1280, 720, 300))
        assertTrue(config.gameDisplayHeld())
        config.leaveGameDisplay()
        assertFalse(config.gameDisplayHeld())
        assertEquals(1280, config.now().display.width)
        config.dropGameDisplay()
        assertEquals(null, config.gameDisplay())
        assertEquals(800, config.now().display.width)
    }

    // A connection reads the file once as it starts; a game's display taken before the iPhone asks for its screens is
    // the one it gets (2026-12-08: ChairPlay started by Bridge told the iPhone 1280x720, the game's 2164x1184 a second late).
    @Test
    fun `a reading is current until a game's display is taken after it`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180")
        val reading = config.now()
        assertTrue(reading.current() === reading)

        config.takeGameDisplay(CarDisplay(2164, 1184, 355))

        assertEquals(2164, reading.current().display.width)
        assertTrue(reading.current().current().let { it.current() === it })
    }

    // The file's own dock (driver or bottom) keeps its dock and side over the game's (owner, 2026-12-08): the game's are
    // in force only while display.dock is auto. An older record, without them, leaves the file's too.
    @Test
    fun `a dock of the file's own keeps its dock and driving side over the game's`() {
        val config = configWith(
            "display.width=800", "display.height=480", "display.physical.width.mm=180",
            "display.right.hand.drive=true", "display.dock=driver",
        )

        assertFalse(config.takeGameDisplay(CarDisplay(800, 480, 180)))
        assertFalse(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = false, dock = Dock.BOTTOM)))
        assertTrue(config.takeGameDisplay(CarDisplay(1280, 720, 300, rightHandDrive = false, dock = Dock.BOTTOM)))
        val next = config.airPlayNow()
        assertTrue(next.rightHandDrive)
        assertEquals(AirPlayInfoPlist.DOCK_EDGE_DRIVER_SIDE, next.main.viewAreas!!.single().dockEdge)
    }

    @Test
    fun `with the file's dock auto, the game's dock and side are in force`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.right.hand.drive=false")

        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180, rightHandDrive = true, dock = Dock.DRIVER)))
        assertTrue(config.airPlayNow().rightHandDrive)
        assertEquals(AirPlayInfoPlist.DOCK_EDGE_DRIVER_SIDE, config.airPlayNow().main.viewAreas!!.single().dockEdge)
    }
}
