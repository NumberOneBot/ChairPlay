package io.github.numberonebot.chairplay.hud

import org.junit.Assert.assertEquals
import org.junit.Test

/** Letters are written as escapes: an editor reorders Hebrew and Arabic on its screen. */
class DrawnOrderTest {
    @Test
    fun `left-to-right text stays as it is`() {
        for (text in listOf("", "Abbey Road", "Київ", "音楽 (Live)", "Beyonce\u0301")) assertEquals(text, drawnOrder(text))
    }

    @Test
    fun `Hebrew is drawn from its last letter to its first`() {
        assertEquals("\u05DD\u05D5\u05DC\u05E9", drawnOrder("\u05E9\u05DC\u05D5\u05DD"))
    }

    @Test
    fun `numbers and Latin words inside Hebrew keep their order`() {
        assertEquals("CarPlay 25 \u05D1\u05D0", drawnOrder("\u05D0\u05D1 25 CarPlay"))
    }

    @Test
    fun `Hebrew inside Latin text turns around in its place`() {
        assertEquals("Live \u05D1\u05D0 mix", drawnOrder("Live \u05D0\u05D1 mix"))
        // A number after a Hebrew word belongs to it.
        assertEquals("Live 2026 \u05D1\u05D0", drawnOrder("Live \u05D0\u05D1 2026"))
    }

    @Test
    fun `brackets around Hebrew still open and close it`() {
        assertEquals("(\u05D1) \u05D0", drawnOrder("\u05D0 (\u05D1)"))
    }

    @Test
    fun `the ellipsis of a cut Hebrew title is at its left end`() {
        assertEquals("…\u05D1\u05D0", drawnOrder("\u05D0\u05D1…"))
    }

    // Beh has four shapes; the same letter takes the first, middle, last and lone one.
    @Test
    fun `Arabic letters take the shape their neighbours ask for`() {
        assertEquals("\uFE90\uFE92\uFE91", drawnOrder("\u0628\u0628\u0628"))
        assertEquals("\uFE8F", drawnOrder("\u0628"))
    }

    // Dal joins only the letter before it, so the beh after it stands alone.
    @Test
    fun `an Arabic letter that joins one side breaks the word`() {
        assertEquals("\uFE8F\uFEAA\uFE91", drawnOrder("\u0628\u062F\u0628"))
    }

    @Test
    fun `lam and alef become one letter`() {
        assertEquals("\uFEFB", drawnOrder("\u0644\u0627"))
        assertEquals("\uFEFC\uFE91", drawnOrder("\u0628\u0644\u0627"))
    }

    @Test
    fun `Persian letters join as Arabic ones do`() {
        assertEquals("\uFB57\uFB58", drawnOrder("\u067E\u067E"))
        // The zero-width non-joiner keeps two letters of a word apart, and is not drawn.
        assertEquals("\uFE8F\uFE8F", drawnOrder("\u0628\u200C\u0628"))
    }

    @Test
    fun `a stretched Arabic letter joins both sides`() {
        assertEquals("\uFE90\u0640\uFE91", drawnOrder("\u0628\u0640\u0628"))
    }

    // The marks need a position over their letter, which NanoVG does not give.
    @Test
    fun `vowel marks are left out and do not part the letters`() {
        assertEquals("\uFE90\uFE91", drawnOrder("\u0628\u064E\u0628\u064F"))
        assertEquals("\u05D1\u05D0", drawnOrder("\u05D0\u05B7\u05D1"))
    }

    @Test
    fun `a letter and its hamza sent apart become one`() {
        assertEquals("\uFE83", drawnOrder("\u0627\u0654"))
    }
}
