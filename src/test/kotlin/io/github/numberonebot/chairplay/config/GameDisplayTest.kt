package io.github.numberonebot.chairplay.config

import com.shilapi.xcertplay.airplay.AirPlayInfoPlist
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.Insets
import io.github.numberonebot.chairplay.phone.SafeArea
import io.github.numberonebot.chairplay.phone.TouchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A game's car display (telemetry bit 10) overrides display.* for the next connections.
 * It lasts until the app restarts and is never written to the file.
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

    // Two cars' screens can share their pixels and width; the iPhone is told the height too.
    @Test
    fun `a game's display of another height in millimetres alone is taken`() {
        val config = configWith()
        val display = CarDisplay(800, 480, 180, heightMmGiven = 90)

        assertTrue(config.takeGameDisplay(display))
        assertTrue(config.takeGameDisplay(display.copy(heightMmGiven = 120)))
        assertEquals(120, config.airPlayNow().main.heightPhysicalMm)
    }

    // The driving side and the dock (a record of 144 bytes) override display.right.hand.drive and display.dock.
    // A change of either alone counts as a change of display.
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

    // Rounded corners from the game override display.corners, and a change of them is a change of display.
    // A game that says nothing of them leaves the file's.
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

    @Test
    fun `a game's frame rate is in force over the file's, which stands when the game asks for none`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.fps=60")
        val display = CarDisplay(800, 480, 180, fps = 30)

        assertTrue(config.takeGameDisplay(display))
        assertEquals(30, config.airPlayNow().main.fps)
        assertFalse(config.takeGameDisplay(display))
        assertTrue(config.takeGameDisplay(display.copy(fps = null)))
        assertEquals(60, config.airPlayNow().main.fps)
    }

    @Test
    fun `a game asking for the file's own frame rate changes nothing`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.fps=30")

        assertFalse(config.takeGameDisplay(CarDisplay(800, 480, 180, fps = 30)))
    }

    @Test
    fun `a game's touchscreen is in force over the file's, which stands when the game says nothing of it`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.touch=none")
        val display = CarDisplay(800, 480, 180, touch = TouchMode.SWIPE)

        assertTrue(config.takeGameDisplay(display))
        assertEquals(1, config.airPlayNow().main.primaryInputDevice)
        assertFalse(config.takeGameDisplay(display))
        assertTrue(config.takeGameDisplay(display.copy(touch = null)))
        assertEquals(3, config.airPlayNow().main.primaryInputDevice)
    }

    // A game without a safe area has none, whatever the file says: its margins are for another screen.
    @Test
    fun `a game's safe area and what is drawn outside it are in force over the file's`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180", "display.safe.top=20")
        val display = CarDisplay(800, 480, 180, safe = Insets(left = 40), drawOutsideSafe = false)

        assertTrue(config.takeGameDisplay(display))
        assertEquals(Insets(left = 40) to false, config.now().screen.let { it.safe to it.drawOutsideSafe })
        assertFalse(config.takeGameDisplay(display))
        assertTrue(config.takeGameDisplay(display.copy(drawOutsideSafe = true)))
        assertTrue(config.takeGameDisplay(CarDisplay(800, 480, 180)))
        assertEquals(Insets(), config.now().screen.safe)
    }

    @Test
    fun `a game's layouts keep their own docks, and a dock set in the file is every layout's`() {
        val left = SafeArea(Insets(left = 40), Dock.BOTTOM)
        val right = SafeArea(Insets(right = 40), Dock.DRIVER)
        val display = CarDisplay(800, 480, 180, dock = right.dock, safe = right.insets, safes = listOf(left, right))
        val auto = configWith("display.dock=auto").apply { takeGameDisplay(display) }
        val set = configWith("display.dock=bottom").apply { takeGameDisplay(display) }

        assertEquals(listOf(left, right), auto.now().screen.safes)
        assertEquals(listOf(left, right.copy(dock = Dock.BOTTOM)), set.now().screen.safes)
    }

    // Held while the game sends it. When the game quits it stays in force, no longer held,
    // until the Display page saves a value of its own; then the file's is in force again.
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

    // A game's display taken before the iPhone asks for its screens is the one it gets, though the connection began earlier.
    // Started by Bridge, ChairPlay hears the game's display about a second after connecting.
    @Test
    fun `a reading is current until a game's display is taken after it`() {
        val config = configWith("display.width=800", "display.height=480", "display.physical.width.mm=180")
        val reading = config.now()
        assertTrue(reading.current() === reading)

        config.takeGameDisplay(CarDisplay(2164, 1184, 355))

        assertEquals(2164, reading.current().display.width)
        assertTrue(reading.current().current().let { it.current() === it })
    }

    // A dock set in the file (driver or bottom) keeps its dock and side over the game's.
    // The game's apply only while display.dock is auto. An older record without them leaves the file's too.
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
