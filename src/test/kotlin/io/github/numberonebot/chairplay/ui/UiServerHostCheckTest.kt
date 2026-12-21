package io.github.numberonebot.chairplay.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The API answers only a request that names this server's own host. */
class UiServerHostCheckTest {
    private val api = FakeUiApi()
    private val logged = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val server = UiServer(api, { null }, log = { logged += it }).also { it.start() }
    private val host = "127.0.0.1:${server.port}"

    @After
    fun close() = server.close()

    @Test
    fun `the API answers without a token`() {
        assertEquals(200, rawRequest(server.port, "GET", "/api/state", host).first)
    }

    // Another site's page reaching 127.0.0.1 through a name of its own (DNS rebinding) sends its own Host.
    @Test
    fun `requests for another host are refused`() {
        assertEquals(403, rawRequest(server.port, "GET", "/api/state", "evil.example:${server.port}").first)
    }

    // A page opened by the PC's name or IP is refused; the log names that Host once, however often the page asks.
    @Test
    fun `a refused host is logged once`() {
        val wrong = "my-pc:${server.port}"
        repeat(2) { rawRequest(server.port, "GET", "/api/state", wrong) }
        assertEquals(1, logged.count { wrong in it })
    }

    // Whoever may open the settings may see the password: the home network knows it anyway.
    @Test
    fun `the saved password answers a request for this host`() {
        val (status, body) = rawRequest(server.port, "GET", "/api/passphrase", host)
        assertEquals(200, status)
        assertEquals(mapOf("passphrase" to "secret123"), Json.parse(body))
    }
}
