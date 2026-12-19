package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test

// The game screens' brightness (owner, 2026-12-12): the app sets it once per sequence, ChairPlay's bindings step it,
// ChairPlay tells the status file each value it takes; no app, full.
class GameBrightnessTest {
    private val told = mutableListOf<Int>()
    private val steps = mutableListOf<Int>()
    private val brightness: GameBrightness = GameBrightness({ told += it }, { stepped -> if (stepped) steps += brightness.percent })

    @Test
    fun `an app's value is taken once per sequence`() {
        brightness.given(GameBrightnessSet(80, 1))
        brightness.step(-1)
        brightness.given(GameBrightnessSet(80, 1))  // the same sequence again: the step holds
        assertEquals(75, brightness.percent)
        brightness.given(GameBrightnessSet(90, 2))
        assertEquals(90, brightness.percent)
        assertEquals(listOf(80, 75, 90), told)
        assertEquals(listOf(75, 90), steps)  // the app's second value shown too, not its first
    }

    @Test
    fun `steps hold to 50 to 100 and act only while an app sends`() {
        brightness.step(-1)
        assertEquals(100, brightness.percent)
        brightness.given(GameBrightnessSet(55, 1))
        brightness.step(-3)
        assertEquals(50, brightness.percent)
        brightness.step(20)
        assertEquals(100, brightness.percent)
        brightness.given(null, sending = true)  // an app without a brightness: the step holds, steps go on
        brightness.step(-1)
        assertEquals(95, brightness.percent)
    }

    // Owner 2026-12-12: the darkest the bindings go is bridge.brightness.min; an app's lower value is raised to it.
    @Test
    fun `the brightness keeps to the minimum set`() {
        val held = GameBrightness({}, {}, min = { 30 })
        held.given(GameBrightnessSet(20, 1))
        assertEquals(30, held.percent)
        held.step(2)
        held.step(-5)
        assertEquals(30, held.percent)
    }

    @Test
    fun `no app goes back to full, and the next one's value is taken again`() {
        brightness.given(GameBrightnessSet(70, 4))
        brightness.given(null, sending = false)
        assertEquals(100, brightness.percent)
        brightness.given(GameBrightnessSet(70, 4))
        assertEquals(70, brightness.percent)
        assertEquals(listOf(70, 100, 70), told)
    }
}
