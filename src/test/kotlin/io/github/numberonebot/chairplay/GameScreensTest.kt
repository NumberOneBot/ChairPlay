package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.FakeFrameSink
import io.github.numberonebot.chairplay.bridge.GameBrightnessSet
import io.github.numberonebot.chairplay.config.configWith
import org.junit.Assert.assertEquals
import org.junit.Test

// The game screens' brightness (owner, 2026-12-12): each value taken goes to the status file once and is drawn once,
// a step with its pill, not first without it and again with it.
class GameScreensTest {
    private val sink = FakeFrameSink()
    private val game = GameScreens(configWith(), sink) { _, _ -> }

    @Test
    fun `a brightness step draws the look once and tells the status file once`() {
        game.brightness.given(GameBrightnessSet(80, 1))
        assertEquals(listOf("brightness 80", "look 80"), sink.events)
        sink.events.clear()
        game.brightness.step(-1)
        assertEquals(listOf("brightness 75", "look 75"), sink.events)
    }
}
