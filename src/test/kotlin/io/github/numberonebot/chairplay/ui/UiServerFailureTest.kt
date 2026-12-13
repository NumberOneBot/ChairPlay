package io.github.numberonebot.chairplay.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CopyOnWriteArrayList

// A request the app fails leaves its path and the failure's stack in the log (issue #19: the settings page said the
// app was not answering, and the log did not say why).
class UiServerFailureTest {
    private val api = FakeUiApi()
    private val logged = CopyOnWriteArrayList<String>()
    private val server = UiServer(api, { null }, log = { logged += it }).also { it.start() }
    private val client = HttpClient.newHttpClient()

    @After
    fun close() = server.close()

    private fun getState(): Int? = runCatching {
        client.send(HttpRequest.newBuilder(URI("http://127.0.0.1:${server.port}/api/state")).build(), HttpResponse.BodyHandlers.ofString()).statusCode()
    }.getOrNull()

    // HttpClient sends a GET whose connection closed unanswered once more, so the log may hold it twice.
    private fun assertLoggedWithStack(error: String) {
        assertTrue(logged.isNotEmpty())
        logged.forEach { assertTrue(it, "/api/state" in it && error in it && "\tat " in it) }
    }

    @Test
    fun `an exception is answered 500 and logged with its stack`() {
        api.stateFailure = IllegalStateException("broken")

        assertEquals(500, getState())
        assertLoggedWithStack("IllegalStateException")
    }

    @Test
    fun `an error is logged with its stack, and the page is left to ask again`() {
        api.stateFailure = StackOverflowError()

        assertEquals(null, getState())
        assertLoggedWithStack("StackOverflowError")
    }
}
