package io.github.numberonebot.chairplay

import org.junit.Assert.*
import org.junit.Test

/** The feedback expires even without input; another press restarts its lifetime, including at a volume limit. */
class VolumeTitleTest {
    private var now = 0L
    private val titles = mutableListOf<String?>()
    private val mainTitles = mutableListOf<String?>()
    private val feedback = VolumeTitle(titles::add, mainTitles::add) { now }

    @Test
    fun `idle feedback leaves the title alone and active feedback expires`() {
        assertNull(feedback.pass())
        assertTrue(titles.isEmpty())
        feedback.show(65, false)
        assertEquals(1, titles.size)
        val remaining = feedback.pass()!!
        assertTrue(remaining > 0)
        now += (remaining * 1_000_000_000).toLong() + 1
        assertNull(feedback.pass())
        assertEquals(2, titles.size)
        assertNull(feedback.pass())
        assertEquals(2, titles.size)
    }

    @Test
    fun `another press at the same level postpones expiry`() {
        feedback.show(100, false)
        val lifetime = feedback.pass()!!
        now += (lifetime * 500_000_000).toLong()
        feedback.show(100, false)
        now += (lifetime * 500_000_000).toLong() + 1
        assertNotNull(feedback.pass())
        now += (lifetime * 1_000_000_000).toLong()
        assertNull(feedback.pass())
    }

    @Test
    fun `mute feedback replaces pending feedback and restarts expiry`() {
        feedback.show(65, false)
        val lifetime = feedback.pass()!!
        now += (lifetime * 500_000_000).toLong()
        feedback.show(65, true)
        assertEquals(2, titles.size)
        now += (lifetime * 500_000_000).toLong() + 1
        assertNotNull(feedback.pass())
        now += (lifetime * 1_000_000_000).toLong()
        assertNull(feedback.pass())
        assertEquals(3, titles.size)
    }

    @Test
    fun `feedback shows in both windows and clears both on expiry`() {
        feedback.show(65, false)
        assertNotNull(titles.single())
        assertNotNull(mainTitles.single())
        now += (feedback.pass()!! * 1_000_000_000).toLong() + 1
        assertNull(feedback.pass())
        assertNull(titles.last())
        assertNull(mainTitles.last())
    }
}
