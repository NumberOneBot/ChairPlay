package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.input.JoystickInputs
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** The Keyboard page's "press an input": see [UiApi.captureInput]. */
interface UiInputCapture {
    /** Waits for the next fresh joystick press and gives its name; null when cancelled or when nothing came in time. */
    fun capture(): String?

    fun cancel()
}

/** The joysticks' capture ([JoystickInputs.capture]), which the window loop completes, waited on from an HTTP thread. */
fun JoystickInputs.asUiCapture(timeoutMillis: Long = 30_000) = object : UiInputCapture {
    override fun capture(): String? {
        val wait = this@asUiCapture.capture()
        return try {
            wait.get(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            this@asUiCapture.cancel()
            null
        }
    }

    override fun cancel() = this@asUiCapture.cancel()
}
