package io.github.numberonebot.chairplay.notifications

import io.github.numberonebot.chairplay.platform.FakeBluetooth
import io.github.numberonebot.chairplay.platform.FakeRfcommLink
import io.github.numberonebot.chairplay.platform.RfcommLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import kotlin.concurrent.thread

/**
 * IphoneMessages: each new iPhone message becomes a Windows notification, over the plain Bluetooth pairing.
 *
 * The app asks the iPhone's message server for its events, and the iPhone connects back with each.
 * The message is fetched by the event's handle. An iPhone whose switch for this PC is off forbids it.
 */
class IphoneMessagesTest {
    /** The iPhone's message server: each request the app sends gets what [answer] gives for it. */
    private class Server(private val answer: (ObexPacket) -> ByteArray?) : RfcommLink {
        private val toApp = PipedOutputStream()
        val requests = mutableListOf<Int>()
        var closed = false

        override val input = PipedInputStream(toApp, 4096)
        override val output = object : OutputStream() {
            private val pending = ByteArrayOutputStream()

            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

            override fun write(b: ByteArray, off: Int, len: Int) {
                pending.write(b, off, len)
                val request = Obex.read(ByteArrayInputStream(pending.toByteArray())) ?: return
                pending.reset()
                requests += request.code
                answer(request)?.let(toApp::write)
            }
        }

        override fun close() {
            closed = true
            toApp.close()
        }
    }

    private val id = byteArrayOf(1, 2, 3, 4)
    private val connected = Obex.packet(Obex.OK, Obex.connection(id), fields = byteArrayOf(0x10, 0, 0x0F, 0xA0.toByte()))
    private val shown = mutableListOf<IphoneNotice>()
    private val statuses = mutableListOf<String?>()

    private fun messages(server: Server, backWait: Long = 5_000) =
        IphoneMessages(FakeBluetooth(link = { server }), { "AA:BB:CC:DD:EE:FF" }, shown::add, statuses::add, backWait)

    private val bMessage = listOf(
        "BEGIN:BMSG", "VERSION:1.0", "BEGIN:VCARD", "FN:Anna", "TEL:+15551234567", "END:VCARD", "BEGIN:BENV", "BEGIN:BBODY",
        "BEGIN:MSG", "On my way", "END:MSG", "END:BBODY", "END:BENV", "END:BMSG", "",
    ).joinToString("\r\n").toByteArray()

    @Test fun `an iPhone that forbids its messages is reported so, and asked nothing more`() {
        val server = Server { Obex.packet(Obex.FORBIDDEN) }

        assertEquals("forbidden", messages(server).session("AA:BB:CC:DD:EE:FF"))

        assertEquals(listOf(Obex.CONNECT), server.requests)
        assertTrue(server.closed)
        assertEquals(emptyList<String?>(), statuses)
    }

    @Test fun `a new message is fetched by its event's handle and shown popping up, under its sender's name`() {
        val back = FakeRfcommLink()
        lateinit var messages: IphoneMessages
        var gets = 0
        val server = Server { request ->
            when (request.code) {
                Obex.CONNECT -> connected
                Obex.PUT_FINAL -> Obex.packet(Obex.OK).also {
                    // Registered: the iPhone connects back and tells of one new message and one deleted.
                    thread { messages.events(back) }
                    back.receive(Obex.packet(Obex.CONNECT, fields = byteArrayOf(0x10, 0, 0x0F, 0xA0.toByte())))
                    val reportStart = """<MAP-event-report version="1.0"><event type="NewMessage" """
                    val reportEnd = """handle="4F69" folder="telecom/msg/inbox" msg_type="SMS_GSM"/></MAP-event-report>"""
                    back.receive(Obex.packet(Obex.PUT, Obex.header(Obex.BODY, reportStart.toByteArray())))
                    back.receive(Obex.packet(Obex.PUT_FINAL, Obex.header(Obex.END_OF_BODY, reportEnd.toByteArray())))
                }
                // The message comes in two parts.
                Obex.GET_FINAL -> if (gets++ == 0) Obex.packet(Obex.CONTINUE, Obex.header(Obex.BODY, bMessage.copyOf(40)))
                else Obex.packet(Obex.OK, Obex.header(Obex.END_OF_BODY, bMessage.copyOfRange(40, bMessage.size)))
                else -> Obex.packet(Obex.OK)
            }
        }
        messages = IphoneMessages(FakeBluetooth(link = { server }), { "AA:BB:CC:DD:EE:FF" }, { shown += it; back.close() }, statuses::add)

        // The iPhone hangs up once its message is shown, which ends the session.
        assertEquals(null, messages.session("AA:BB:CC:DD:EE:FF"))

        assertEquals(listOf(IphoneNotice(0x4F69, "Messages", "Anna", "On my way", popup = true)), shown)
        assertEquals(listOf<String?>("receiving"), statuses)
        assertEquals(listOf(Obex.CONNECT, Obex.PUT_FINAL, Obex.GET_FINAL, Obex.GET_FINAL, Obex.DISCONNECT), server.requests)
        assertTrue(server.closed)
        // The iPhone's Connect and both parts of its report were answered.
        val answers = ByteArrayInputStream(back.output.toByteArray())
        assertEquals(listOf(Obex.OK, Obex.CONTINUE, Obex.OK), List(3) { Obex.read(answers)!!.code })
    }

    @Test fun `an iPhone that does not connect back gets no session`() {
        val server = Server { if (it.code == Obex.CONNECT) connected else Obex.packet(Obex.OK) }

        assertEquals(null, messages(server, backWait = 50).session("AA:BB:CC:DD:EE:FF"))

        assertEquals(emptyList<String?>(), statuses)
        assertTrue(server.closed)
    }

    @Test fun `an iPhone out of reach gets no session`() {
        val bluetooth = FakeBluetooth(link = { throw java.io.IOException("out of reach") })

        assertEquals(null, IphoneMessages(bluetooth, { null }, shown::add, statuses::add).session("AA:BB:CC:DD:EE:FF"))
    }
}
