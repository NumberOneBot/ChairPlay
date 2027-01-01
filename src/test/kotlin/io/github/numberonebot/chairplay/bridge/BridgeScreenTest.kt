package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test

/** What a game's car display shows, decided as a car's head unit decides it. */
class BridgeScreenTest {
    private val published = mutableListOf<Int>()
    private val screen = BridgeScreen { published += it }

    @Test
    fun `the car button gives the screen to the car, and the game's CarPlay button takes it back`() {
        screen.carButton()
        screen.carButton()
        screen.carPlay()
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
    }

    // As CarPlay borrows a car's screen: Siri or a call shows CarPlay for as long as it lasts, then the car's again.
    @Test
    fun `Siri or a call borrows the car's screen for as long as it lasts`() {
        screen.carButton()
        screen.voice(true)
        screen.voice(false)
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY, BridgeScreen.CAR), published)
    }

    @Test
    fun `Siri over CarPlay changes nothing`() {
        screen.voice(true)
        screen.voice(false)
        assertEquals(emptyList<Int>(), published)
    }

    // The game's CarPlay button during a call keeps CarPlay once the call ends.
    @Test
    fun `CarPlay taken back during a call stays after it`() {
        screen.carButton()
        screen.voice(true)
        screen.carPlay()
        screen.voice(false)
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
    }

    // The car button pressed while Siri borrows the screen gives it to the car once Siri ends.
    @Test
    fun `the car button during Siri gives the screen to the car after it`() {
        screen.voice(true)
        screen.carButton()
        assertEquals(emptyList<Int>(), published)
        screen.voice(false)
        assertEquals(listOf(BridgeScreen.CAR), published)
    }

    @Test
    fun `the car screen key flips the choice, and a call defers it`() {
        screen.toggle()
        screen.voice(true)
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
        screen.voice(false)
        screen.toggle()
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY, BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
    }

    @Test
    fun `the car screen key goes round CarPlay, the app's screen, and the car's own`() {
        screen.app(true)
        repeat(3) { screen.toggle() }
        assertEquals(listOf(BridgeScreen.APP, BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
    }

    // With no iPhone the app's screen is there in CarPlay's place: a turn of its own would be a press that changes nothing.
    @Test
    fun `with no iPhone the car screen key goes between CarPlay's place and the car's own screen`() {
        screen.app(true)
        repeat(2) { screen.toggle(phone = false) }
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.CARPLAY), published)
    }

    @Test
    fun `an app's screen offered or taken back leaves what shows, but for the app's own`() {
        screen.app(true)
        screen.app(false)
        screen.carButton()
        screen.app(true)
        assertEquals(listOf(BridgeScreen.CAR), published)
        screen.appButton()
        screen.app(false)
        assertEquals(listOf(BridgeScreen.CAR, BridgeScreen.APP, BridgeScreen.CAR), published)
    }

    @Test
    fun `the app's button shows nothing without its screen, and a call borrows it as the car's`() {
        screen.appButton()
        assertEquals(emptyList<Int>(), published)
        screen.app(true)
        screen.appButton()
        screen.voice(true)
        screen.voice(false)
        assertEquals(listOf(BridgeScreen.APP, BridgeScreen.CARPLAY, BridgeScreen.APP), published)
    }

    @Test
    fun `the car screen toggles the player's choice, shown once a call ends`() {
        screen.voice(true)
        screen.toggle()
        assertEquals(emptyList<Int>(), published)
        screen.voice(false)
        assertEquals(listOf(BridgeScreen.CAR), published)
    }
}
