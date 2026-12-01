package io.github.numberonebot.chairplay

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * NotificationSound: a sound on the iPhone's alternate audio stream that lasts past half a second with the music not
 * ducked is a notification's (a message's 2.4 to 4.2 s; a tap's 0.06 to 0.19 s; a navigation prompt ducks), as the
 * owner's iPhone played them on 2026-12-01.
 */
class NotificationSoundTest {
    private val due = mutableListOf<() -> Unit>()
    private val told = mutableListOf<Boolean>()
    private val sound = NotificationSound(after = { _, task -> due += task }, notified = { told += it })

    private fun halfASecondLater() = due.toList().also { due.clear() }.forEach { it() }

    @Test fun `a sound still playing half a second on, the music not ducked, is a notification until it stops`() {
        sound.sound(true)
        assertEquals(emptyList<Boolean>(), told)
        halfASecondLater()
        assertEquals(listOf(true), told)
        sound.sound(false)
        assertEquals(listOf(true, false), told)
    }

    @Test fun `a tap's sound, over before half a second, is none`() {
        sound.sound(true)
        sound.sound(false)
        halfASecondLater()
        assertEquals(emptyList<Boolean>(), told)
    }

    @Test fun `a sound under ducked music is a voice prompt's, not a notification`() {
        sound.ducked(true)
        sound.sound(true)
        halfASecondLater()
        sound.sound(false)
        sound.ducked(false)
        assertEquals(emptyList<Boolean>(), told)
    }

    // Siri's own sounds come while she speaks, with no music to duck: not a notification.
    @Test fun `a sound while Siri speaks is hers, not a notification`() {
        sound.speaking(true)
        sound.sound(true)
        halfASecondLater()
        sound.sound(false)
        sound.speaking(false)
        assertEquals(emptyList<Boolean>(), told)
    }

    // A tap's sound stopped, and the next one a moment later: the first one's half second is not the second's.
    @Test fun `a check due for an earlier sound does not count a later one`() {
        sound.sound(true)
        sound.sound(false)
        sound.sound(true)
        due.removeAt(0)()
        assertEquals(emptyList<Boolean>(), told)
        halfASecondLater()
        assertEquals(listOf(true), told)
    }
}
