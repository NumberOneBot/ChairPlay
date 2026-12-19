package io.github.numberonebot.chairplay.notifications

import java.io.InputStream

/**
 * OBEX, the requests and answers the iPhone's messages ride on.
 *
 * A packet is a code, its whole length (two bytes, big-endian), and headers. A header is an id followed by
 * a length and bytes, one byte, or four bytes; the id's top bits say which.
 */
internal object Obex {
    const val CONNECT = 0x80
    const val DISCONNECT = 0x81
    const val PUT = 0x02
    const val PUT_FINAL = 0x82
    const val GET_FINAL = 0x83
    const val CONTINUE = 0x90
    const val OK = 0xA0
    const val FORBIDDEN = 0xC3
    const val NOT_IMPLEMENTED = 0xD1

    const val NAME = 0x01
    const val TYPE = 0x42
    const val TARGET = 0x46
    const val BODY = 0x48
    const val END_OF_BODY = 0x49
    const val WHO = 0x4A
    const val APP_PARAMETERS = 0x4C
    const val CONNECTION_ID = 0xCB

    /** The bytes a Connect and its answer carry before their headers: version, flags, the largest packet. */
    const val CONNECT_FIELDS = 4

    fun header(id: Int, data: ByteArray): ByteArray = sized(id, data)

    /** The four-byte [id] of a connection, the first header of each request on it. */
    fun connection(id: ByteArray): ByteArray = byteArrayOf(CONNECTION_ID.toByte()) + id

    fun packet(code: Int, vararg headers: ByteArray, fields: ByteArray = ByteArray(0)): ByteArray =
        sized(code, headers.fold(fields) { all, header -> all + header })

    /** The next packet of [input], waited for; null when the stream ends first. */
    fun read(input: InputStream): ObexPacket? {
        val head = input.readNBytes(3)
        if (head.size < 3) return null
        val length = ((head[1].toInt() and 0xFF) shl 8) or (head[2].toInt() and 0xFF)
        if (length < 3) return null
        val content = input.readNBytes(length - 3)
        return if (content.size == length - 3) ObexPacket(head[0].toInt() and 0xFF, content) else null
    }

    private fun sized(first: Int, data: ByteArray): ByteArray =
        byteArrayOf(first.toByte(), ((data.size + 3) shr 8).toByte(), (data.size + 3).toByte()) + data
}

/** One packet: its [code] and what follows its length. */
internal class ObexPacket(val code: Int, private val content: ByteArray) {
    /** The headers by id, past the first [skip] bytes; a body's parts (Body, End of Body) come joined under Body. */
    fun headers(skip: Int = 0): Map<Int, ByteArray> {
        val found = HashMap<Int, ByteArray>()
        var at = skip
        while (at < content.size) {
            val id = content[at].toInt() and 0xFF
            val size = when (id and 0xC0) {
                0x80 -> 2
                0xC0 -> 5
                else -> if (at + 3 > content.size) break else ((content[at + 1].toInt() and 0xFF) shl 8) or (content[at + 2].toInt() and 0xFF)
            }
            val start = if (id and 0x80 != 0) at + 1 else at + 3
            if (size < start - at || at + size > content.size) break
            val value = content.copyOfRange(start, at + size)
            if (id == Obex.BODY || id == Obex.END_OF_BODY) found[Obex.BODY] = (found[Obex.BODY] ?: ByteArray(0)) + value else found[id] = value
            at += size
        }
        return found
    }
}
