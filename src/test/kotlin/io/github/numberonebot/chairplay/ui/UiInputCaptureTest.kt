package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.input.Joystick
import io.github.numberonebot.chairplay.input.JoystickInputs
import io.github.numberonebot.chairplay.input.JoystickSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class UiInputCaptureTest : UiControllerFixture() {
    private val guid = "030000006d04000072c2000000000000"
    private class Fake(var present: List<Joystick> = emptyList()) : JoystickSource {
        override fun present() = present
    }
    private fun wheel(vararg down: Int) = Joystick(guid, "Wheel", false, BooleanArray(8) { it in down }, IntArray(0), FloatArray(0))

    @Test
    fun `the capture post answers with the name the window loop found`() {
        val source = Fake(listOf(wheel()))
        val inputs = JoystickInputs(source)
        val api = AppUiApi(controller(), input = inputs.asUiCapture()) { null }
        var answer: Pair<Int, Map<String, Any?>>? = null
        val done = CountDownLatch(1)
        thread { answer = postRoute(api, "input/capture", emptyMap<String, Any>()); done.countDown() }
        // The window loop, on its own thread of work here: passes until the press is seen.
        source.present = listOf(wheel(2))
        repeat(200) { if (done.count > 0) { inputs.pass(); Thread.sleep(10); if (it == 20) source.present = listOf(wheel(3)) } }
        assertEquals(true, done.await(5, TimeUnit.SECONDS))
        assertEquals(200 to mapOf<String, Any?>("name" to "Joy $guid Button 3"), answer)
    }

    @Test
    fun `a capture that nothing answers ends with no name`() {
        val api = AppUiApi(controller(), input = JoystickInputs(Fake()).asUiCapture(timeoutMillis = 50)) { null }
        assertEquals(200 to mapOf<String, Any?>("name" to null), postRoute(api, "input/capture", emptyMap<String, Any>()))
    }

    @Test
    fun `the cancel post ends a waiting capture`() {
        val inputs = JoystickInputs(Fake())
        val api = AppUiApi(controller(), input = inputs.asUiCapture()) { null }
        var name: String? = "none"
        val done = CountDownLatch(1)
        thread { name = api.captureInput(); done.countDown() }
        Thread.sleep(100)
        assertEquals(200, postRoute(api, "input/capture/cancel", emptyMap<String, Any>()).first)
        assertEquals(true, done.await(5, TimeUnit.SECONDS))
        assertNull(name)
    }
}
