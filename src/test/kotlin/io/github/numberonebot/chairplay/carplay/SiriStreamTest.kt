package io.github.numberonebot.chairplay.carplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siri's stream by its audio type, which DiPlay's engine hands on in lower case ("speechrecognition"). */
class SiriStreamTest {
    @Test
    fun `Siri's stream is told in any case`() {
        assertTrue(siriStream("speechrecognition"))
        assertTrue(siriStream("speechRecognition"))
    }

    @Test
    fun `other streams are not Siri's`() {
        assertFalse(siriStream("media"))
        assertFalse(siriStream("default"))
        assertFalse(siriStream("telephony"))
    }
}
