package io.github.numberonebot.chairplay.notifications

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * The bytes of the iPhone's messages over Bluetooth (OBEX and MAP), against what the owner's iPhone took and sent
 * (2026-12-07, iOS 27.2.1; desktop-docs/2026-12-06-map-messages-research.md).
 */
class MessageAccessTest {
    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private val connection = hex("a7224460")

    @Test fun `the connect request is the one the iPhone answered`() {
        assertEquals("80001a1000ffff460013bb582b40420c11dbb0de0800200c9a66", MessageAccess.connect().hex())
    }

    @Test fun `the iPhone's connect answer gives its code and the connection's id`() {
        val answer = Obex.read(ByteArrayInputStream(hex("a0001f10000fa0cba72244604a0013bb582b40420c11dbb0de0800200c9a66")))!!

        assertEquals(Obex.OK, answer.code)
        assertArrayEquals(connection, answer.headers(skip = Obex.CONNECT_FIELDS)[Obex.CONNECTION_ID])
    }

    @Test fun `a packet is read whole though it comes in pieces, and the stream's end gives none`() {
        val pieces = object : ByteArrayInputStream(hex("a00008cb00000001")) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 2))
        }

        assertEquals("00000001", Obex.read(pieces)!!.headers().getValue(Obex.CONNECTION_ID).hex())
        assertNull(Obex.read(pieces))
    }

    @Test fun `a body sent in parts comes joined`() {
        val packet = Obex.read(ByteArrayInputStream(Obex.packet(Obex.OK, Obex.header(Obex.BODY, "ab".toByteArray()),
            Obex.header(Obex.END_OF_BODY, "c".toByteArray()))))!!

        assertEquals("abc", String(packet.headers().getValue(Obex.BODY)))
    }

    @Test fun `the registration turns the notifications on, under the connection's id`() {
        val request = Obex.read(ByteArrayInputStream(MessageAccess.register(connection)))!!
        val headers = request.headers()

        assertEquals(Obex.PUT_FINAL, request.code)
        assertArrayEquals(connection, headers[Obex.CONNECTION_ID])
        assertEquals("x-bt/MAP-NotificationRegistration\u0000", String(headers.getValue(Obex.TYPE)))
        assertEquals("0e0101", headers.getValue(Obex.APP_PARAMETERS).hex())
    }

    @Test fun `a message is asked for by its handle, as UTF-8 and without attachments`() {
        val request = Obex.read(ByteArrayInputStream(MessageAccess.getMessage(connection, "4F69")))!!
        val headers = request.headers()

        assertEquals(Obex.GET_FINAL, request.code)
        assertEquals("4F69\u0000", String(headers.getValue(Obex.NAME), Charsets.UTF_16BE))
        assertEquals("x-bt/message\u0000", String(headers.getValue(Obex.TYPE)))
        assertEquals("0a0100140101", headers.getValue(Obex.APP_PARAMETERS).hex())
    }

    @Test fun `the records are the ones the iPhone showed its switch for`() {
        val (notifications, contacts) = MessageAccess.records(22)

        assertEquals(
            "354709000135031911330900043511350319010035051900030816350319000809000535031910020900093508350619113409010209010025074d4150204d4e530903170a0000001f",
            notifications.hex(),
        )
        assertEquals("352a090001350319112e09000535031910020900093508350619113009010109010025085042415020504345", contacts.hex())
    }

    @Test fun `an event report gives the new messages' handles, and no other event's`() {
        val report = """<MAP-event-report version="1.0">
            <event type="NewMessage" handle="4F6961E54F71CBA" folder="telecom/msg/inbox" msg_type="SMS_GSM"/>
            <event type="MessageDeleted" handle="11" folder="telecom/msg/inbox" msg_type="SMS_GSM"/>
            </MAP-event-report>"""

        assertEquals(listOf("4F6961E54F71CBA"), MessageAccess.newMessages(report))
    }

    private fun bMessage(sender: String, text: String) = listOf(
        "BEGIN:BMSG", "VERSION:1.0", "STATUS:UNREAD", "TYPE:SMS_GSM", "FOLDER:telecom/msg/inbox", "NOTIFICATION:1",
        "BEGIN:VCARD", "VERSION:2.1", sender, "END:VCARD",
        "BEGIN:BENV", "BEGIN:VCARD", "VERSION:2.1", "N:", "TEL:", "END:VCARD",
        "BEGIN:BBODY", "CHARSET:UTF-8", "LANGUAGE:UNKNOWN", "LENGTH:30", "BEGIN:MSG", text, "END:MSG", "END:BBODY", "END:BENV", "END:BMSG", "",
    ).joinToString("\r\n")

    @Test fun `a message gives its sender's name and its text, line breaks kept`() {
        val message = MessageAccess.message(bMessage("FN;CHARSET=UTF-8:Анна\r\nN;CHARSET=UTF-8:Анна\r\nTEL:+15551234567", "Привет\r\nкак дела?"))

        assertEquals(IphoneMessage("Анна", "Привет\nкак дела?"), message)
    }

    @Test fun `a sender without a name goes by the number`() {
        assertEquals("+15551234567", MessageAccess.message(bMessage("FN:\r\nN:\r\nTEL:+15551234567", "Hi"))?.sender)
    }

    @Test fun `what is no message gives none`() {
        assertNull(MessageAccess.message("BEGIN:BMSG\r\nEND:BMSG\r\n"))
    }
}
