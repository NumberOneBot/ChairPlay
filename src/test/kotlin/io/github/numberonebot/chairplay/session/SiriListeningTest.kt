package io.github.numberonebot.chairplay.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiriListeningTest {
    private val heard = mutableListOf<Boolean>()
    private val siri = SiriListening().apply { onChanged = { heard += it } }
    private val session = Any()

    // modesChanged as the owner's iPhone sent it (2026-12-19): the plist's integers come as Long.
    private fun modes(speechMode: Long) = mapOf(
        "appStates" to listOf(
            mapOf("entity" to 0L, "appStateID" to 2L),
            mapOf("entity" to 1L, "speechMode" to speechMode, "appStateID" to 1L),
            mapOf("entity" to 0L, "appStateID" to 3L),
        ),
        "resources" to listOf(mapOf("resourceID" to 2L, "entity" to 1L, "permanentEntity" to 2L)),
    )

    @Test
    fun `Siri listens only while its speech mode is 2`() {
        listOf(-1L, 1L, 1L, 2L, 1L, -1L).forEach { siri.onCommand(session, "modesChanged", modes(it)) }

        assertEquals(listOf(true, false), heard)
        assertFalse(siri.listening)
    }

    @Test
    fun `the session that set it ending stops the listening, another's end does not`() {
        siri.onCommand(session, "modesChanged", modes(2L))
        siri.onSessionEnded(Any())
        assertTrue(siri.listening)

        siri.onSessionEnded(session)

        assertFalse(siri.listening)
        assertEquals(listOf(true, false), heard)
    }

    @Test
    fun `other commands leave it as it was, app states without Siri's say it does not listen`() {
        siri.onCommand(session, "modesChanged", modes(2L))
        siri.onCommand(session, "duckAudio", mapOf("volume" to 0.2))

        assertTrue(siri.listening)

        siri.onCommand(session, "modesChanged", mapOf("appStates" to listOf(mapOf("appStateID" to 2L))))

        assertFalse(siri.listening)
    }
}
