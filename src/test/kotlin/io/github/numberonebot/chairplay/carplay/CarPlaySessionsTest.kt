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
}
