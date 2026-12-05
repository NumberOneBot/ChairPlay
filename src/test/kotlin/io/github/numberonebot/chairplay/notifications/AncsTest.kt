package io.github.numberonebot.chairplay.notifications

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** ANCS's bytes (Apple's ANCS specification): Notification Source events, Control Point requests, Data Source answers. */
class AncsTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun `an event's kind, flags, category, and little-endian uid are read`() {
        val event = AncsEvent.parse(bytes(0, 0x14, 4, 1, 0x95, 0x01, 0, 0))!!
        assertEquals(AncsEvent.Kind.ADDED, event.kind)
        assertEquals(true, event.preExisting)
        assertEquals(4, event.category)
        assertEquals(405L, event.uid)
    }

    @Test fun `a removal and a short packet`() {
        assertEquals(AncsEvent.Kind.REMOVED, AncsEvent.parse(bytes(2, 0, 4, 0, 1, 0, 0, 0))!!.kind)
        assertNull(AncsEvent.parse(bytes(0, 0, 4)))
    }

    @Test fun `the attributes request asks for app, title, and message, with their maximum lengths`() {
        assertArrayEquals(bytes(0, 0x95, 0x01, 0, 0, 0, 1, 100, 0, 3, 0x2C, 0x01), Ancs.attributesRequest(405L))
    }

    @Test fun `the app name request names the app, NUL-ended, and asks for its display name`() {
        assertArrayEquals(bytes(1, 'a'.code, 'b'.code, 0, 0), Ancs.appNameRequest("ab"))
    }

    private val answer = bytes(0, 7, 0, 0, 0) + bytes(0, 3, 0) + "app".toByteArray() + bytes(1, 2, 0) + "Hi".toByteArray() +
        bytes(3, 5, 0) + "there".toByteArray()

    @Test fun `an attributes answer split over two packets is put back together`() {
        val answers = AncsAnswers()
        assertNull(answers.add(answer.copyOfRange(0, 9)))
        assertEquals(AncsAnswer.Attributes(7L, "app", "Hi", "there"), answers.add(answer.copyOfRange(9, answer.size)))
    }

    @Test fun `an app name answer`() {
        val packet = bytes(1) + "app".toByteArray() + bytes(0, 0, 8, 0) + "Telegram".toByteArray()
        assertEquals(AncsAnswer.AppName("app", "Telegram"), AncsAnswers().add(packet))
    }

    @Test fun `after a whole answer the next one starts afresh`() {
        val answers = AncsAnswers()
        answers.add(answer)
        assertEquals(AncsAnswer.Attributes(7L, "app", "Hi", "there"), answers.add(answer))
    }
}
