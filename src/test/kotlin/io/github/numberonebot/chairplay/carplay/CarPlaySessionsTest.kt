package io.github.numberonebot.chairplay.carplay

import org.junit.Assert.assertEquals
import org.junit.Test

/** carPlaySessions: CarPlay asking for the car's own screen (its car button, or Back on its home screen). */
class CarPlaySessionsTest {
    @Test
    fun `a request for the car's screen reaches the app while the button is shown`() {
        var asked = 0
        val listener = carPlaySessions({ asked++ }, { true })

        listener.onHostUiRequested(idleSession())

        assertEquals(1, asked)
    }

    // car.button off: the iPhone has no button, and Back on its home screen stays in CarPlay.
    @Test
    fun `with the button off the request opens nothing`() {
        var asked = 0
        val listener = carPlaySessions({ asked++ }, { false })

        listener.onHostUiRequested(idleSession())

        assertEquals(0, asked)
    }

    // Owner 2026-12-13: Back pressed again and again to leave a menu went on past CarPlay's home screen and out of it.
    @Test
    fun `a request right after Back stays in CarPlay unless Back may leave it`() {
        var asked = 0
        CarBack.pressed()
        carPlaySessions({ asked++ }, { true }, backLeaves = { false }).onHostUiRequested(idleSession())
        assertEquals(0, asked)
        carPlaySessions({ asked++ }, { true }, backLeaves = { true }).onHostUiRequested(idleSession())
        assertEquals(1, asked)
    }

    // The car button tapped, a while after any Back: CarPlay leaves as asked.
    @Test
    fun `a request long after Back reaches the app`() {
        var asked = 0
        CarBack.pressed(System.nanoTime() - 2_000_000_000L)
        carPlaySessions({ asked++ }, { true }, backLeaves = { false }).onHostUiRequested(idleSession())
        assertEquals(1, asked)
    }
}
