package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.FakeFrameSink
import io.github.numberonebot.chairplay.bridge.GameBrightnessSet
import io.github.numberonebot.chairplay.config.configWith
import org.junit.Assert.assertEquals
import org.junit.Test

// Each brightness value goes to the status file once and is drawn once, with its pill,
// not first without it and again with it.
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

    // Another copy may still share its picture: the status file is one for the whole PC.
    @Test
    fun `the picture is shared only once this copy is the only one, whatever is saved before`() {
        val config = configWith("bridge.picture=true")
        val game = GameScreens(config, sink) { _, _ -> }
        game.saved(setOf("bridge.picture"), config.now())
        assertEquals(emptyList<String>(), sink.events)
        game.share()
        assertEquals(listOf("open"), sink.events)
        game.frameOutput.close()
    }

    @Test
    fun `the only copy shares nothing while bridge_picture is off`() {
        game.share()
        assertEquals(emptyList<String>(), sink.events)
    }
}
