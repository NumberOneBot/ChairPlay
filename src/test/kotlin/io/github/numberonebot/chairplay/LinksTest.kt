package io.github.numberonebot.chairplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A chairplay: link from a call notification's button names the controls window's button to press. */
class LinksTest {
    @Test
    fun `the call buttons answer and end the call`() {
        assertEquals("call.answer", linkControl("chairplay:call/answer"))
        assertEquals("call.end", linkControl("chairplay:call/decline"))
        assertEquals("call.answer", linkControl("chairplay://call/answer/"))
    }

    @Test
    fun `any other link presses nothing`() {
        assertNull(linkControl("chairplay:call/hold"))
        assertNull(linkControl("https://example.com/call/answer"))
        assertNull(linkControl("chairplay:"))
    }
}
