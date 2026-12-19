package io.github.numberonebot.chairplay.notifications

import java.nio.ByteBuffer
import java.util.UUID

/** One message of the iPhone's Messages app: who sent it (the name, or the number of one unknown) and its text. */
internal data class IphoneMessage(val sender: String, val text: String)

/**
 * The bytes of Bluetooth's Message Access Profile (MAP): how a car reads the iPhone's SMS and iMessage.
 *
 * It runs over the plain pairing:
 *  - the PC asks the iPhone's message server ([SERVER]) to tell it of new messages;
 *  - the iPhone connects back to the PC's notification server (the first of [records]) with each event;
 *  - the PC asks for the message by the event's handle.
 * Every byte here was checked against a real iPhone on iOS 27.2.1.
 */
internal object MessageAccess {
    val SERVER: UUID = UUID.fromString("00001132-0000-1000-8000-00805f9b34fb")
    private val SERVER_TARGET = bytes(UUID.fromString("bb582b40-420c-11db-b0de-0800200c9a66"))
    private val NOTIFICATION_TARGET = bytes(UUID.fromString("bb582b41-420c-11db-b0de-0800200c9a66"))

    // OBEX 1.0, no flags, packets up to 0xFFFF.
    private val CONNECT_FIELDS = byteArrayOf(0x10, 0x00, 0xFF.toByte(), 0xFF.toByte())

    fun connect(): ByteArray = Obex.packet(Obex.CONNECT, Obex.header(Obex.TARGET, SERVER_TARGET), fields = CONNECT_FIELDS)

    /** Asks for the events; they come for as long as the [connection] stays open. */
    fun register(connection: ByteArray): ByteArray = Obex.packet(
        Obex.PUT_FINAL, Obex.connection(connection), Obex.header(Obex.TYPE, text("x-bt/MAP-NotificationRegistration")),
        Obex.header(Obex.APP_PARAMETERS, byteArrayOf(0x0E, 1, 1)), Obex.header(Obex.END_OF_BODY, "0".toByteArray()),
    )

    /** Asks for the message an event's [handle] names, as UTF-8 and without attachments. */
    fun getMessage(connection: ByteArray, handle: String): ByteArray = Obex.packet(
        Obex.GET_FINAL, Obex.connection(connection), Obex.header(Obex.NAME, "$handle\u0000".toByteArray(Charsets.UTF_16BE)),
        Obex.header(Obex.TYPE, text("x-bt/message")), Obex.header(Obex.APP_PARAMETERS, byteArrayOf(0x0A, 1, 0, 0x14, 1, 1)),
    )

    /** Asks for the rest of an answer that came with [Obex.CONTINUE]. */
    fun more(connection: ByteArray): ByteArray = Obex.packet(Obex.GET_FINAL, Obex.connection(connection))

    fun disconnect(connection: ByteArray): ByteArray = Obex.packet(Obex.DISCONNECT, Obex.connection(connection))

    /** The answer to the iPhone's Connect on the notification server. */
    fun connected(): ByteArray = Obex.packet(
        Obex.OK, Obex.connection(byteArrayOf(0, 0, 0, 1)), Obex.header(Obex.WHO, NOTIFICATION_TARGET), fields = CONNECT_FIELDS,
    )

    /**
     * The service records the PC shows the iPhone, whole, in SDP's own bytes.
     *
     * They are the notification server (0x1133, MAP 1.2) on RFCOMM [channel], and the contacts' client (0x112E),
     * which nothing here serves. With both, the iPhone shows its message switch for this PC; the first alone is untried.
     */
    fun records(channel: Int): List<ByteArray> = listOf(
        record(0x1133, 0x1134, 0x0102, "MAP MNS", channel, uint16(0x0317) + byteArrayOf(0x0A, 0, 0, 0, 0x1F)),
        record(0x112E, 0x1130, 0x0101, "PBAP PCE", null),
    )

    /** The handles of the new messages an event [report] tells of; its other events (read, deleted) are left out. */
    fun newMessages(report: String): List<String> = Regex("<event\\b[^>]*>").findAll(report).mapNotNull { event ->
        val fields = Regex("(\\w+)\\s*=\\s*\"([^\"]*)\"").findAll(event.value).associate { it.groupValues[1] to it.groupValues[2] }
        fields["handle"].takeIf { fields["type"] == "NewMessage" }
    }.toList()

    /** The message a bMessage (the answer to [getMessage]) holds; null when it holds no text part. */
    fun message(bMessage: String): IphoneMessage? {
        val plain = bMessage.replace("\r\n", "\n")
        val text = Regex("BEGIN:MSG\n(.*)\nEND:MSG", RegexOption.DOT_MATCHES_ALL).find(plain)?.groupValues?.get(1) ?: return null
        // The sender's card comes first; the envelope's, after BENV, is the receiver's.
        val card = plain.substringBefore("BEGIN:BENV").lines()
        fun field(name: String) = card.firstOrNull { it.substringBefore(':').substringBefore(';') == name }?.substringAfter(':')?.trim().orEmpty()
        return IphoneMessage(field("FN").ifBlank { field("TEL") }, text)
    }

    private fun text(value: String) = "$value\u0000".toByteArray(Charsets.US_ASCII)

    private fun bytes(uuid: UUID) = ByteBuffer.allocate(16).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()

    // SDP data elements: a sequence, a 16-bit UUID, a 16-bit number.
    private fun seq(vararg parts: ByteArray): ByteArray =
        parts.fold(ByteArray(0)) { all, part -> all + part }.let { byteArrayOf(0x35, it.size.toByte()) + it }
    private fun uuid16(value: Int) = byteArrayOf(0x19, (value shr 8).toByte(), value.toByte())
    private fun uint16(value: Int) = byteArrayOf(0x09, (value shr 8).toByte(), value.toByte())

    /** A record: its class, its protocols (L2CAP, RFCOMM on [channel], OBEX) when it serves, the browse group, its profile and name. */
    private fun record(service: Int, profile: Int, version: Int, name: String, channel: Int?, more: ByteArray = ByteArray(0)): ByteArray {
        val protocols = if (channel == null) ByteArray(0) else uint16(0x0004) +
            seq(seq(uuid16(0x0100)), seq(uuid16(0x0003), byteArrayOf(0x08, channel.toByte())), seq(uuid16(0x0008)))
        return seq(
            uint16(0x0001), seq(uuid16(service)), protocols, uint16(0x0005), seq(uuid16(0x1002)),
            uint16(0x0009), seq(seq(uuid16(profile), uint16(version))),
            uint16(0x0100), byteArrayOf(0x25, name.length.toByte()) + name.toByteArray(), more,
        )
    }
}
