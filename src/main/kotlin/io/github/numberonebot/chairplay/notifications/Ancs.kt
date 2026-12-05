package io.github.numberonebot.chairplay.notifications

import java.io.ByteArrayOutputStream

/**
 * The bytes of Apple's Notification Center Service (ANCS): the iPhone tells of each notification on Notification
 * Source, gives its text on Data Source when Control Point asks. Numbers are little-endian, strings UTF-8.
 */
internal object Ancs {
    private const val GET_NOTIFICATION_ATTRIBUTES = 0
    private const val GET_APP_ATTRIBUTES = 1
    const val APP_IDENTIFIER = 0
    const val TITLE = 1
    const val MESSAGE = 3
    private const val DISPLAY_NAME = 0
    private const val TITLE_MAX = 100
    private const val MESSAGE_MAX = 300

    /** Asks for notification [uid]'s app, title, and message (the last two cut at their maximum). */
    fun attributesRequest(uid: Long): ByteArray = ByteArrayOutputStream().apply {
        write(GET_NOTIFICATION_ATTRIBUTES)
        for (shift in 0 until 32 step 8) write((uid shr shift).toInt() and 0xFF)
        write(APP_IDENTIFIER)
        write(TITLE)
        short(TITLE_MAX)
        write(MESSAGE)
        short(MESSAGE_MAX)
    }.toByteArray()

    /** Asks for the display name of the app [appId] names. */
    fun appNameRequest(appId: String): ByteArray = ByteArrayOutputStream().apply {
        write(GET_APP_ATTRIBUTES)
        write(appId.toByteArray())
        write(0)
        write(DISPLAY_NAME)
    }.toByteArray()

    private fun ByteArrayOutputStream.short(value: Int) {
        write(value and 0xFF)
        write(value shr 8)
    }
}

/** One Notification Source event: what happened to notification [uid]. */
internal data class AncsEvent(val kind: Kind, val flags: Int, val category: Int, val uid: Long) {
    enum class Kind { ADDED, MODIFIED, REMOVED }

    /** Delivered quietly on the iPhone: no sound. */
    val silent: Boolean get() = flags and 0x01 != 0

    /** On the iPhone before this connection: told once as it starts. */
    val preExisting: Boolean get() = flags and 0x04 != 0

    /** An incoming or missed call, which the CarPlay session's call notices show already. */
    val call: Boolean get() = category == 1 || category == 2

    companion object {
        fun parse(bytes: ByteArray): AncsEvent? {
            if (bytes.size < 8) return null
            val kind = Kind.entries.getOrNull(bytes[0].toInt()) ?: return null
            val uid = (0 until 4).fold(0L) { acc, i -> acc or ((bytes[4 + i].toLong() and 0xFF) shl (8 * i)) }
            return AncsEvent(kind, bytes[1].toInt() and 0xFF, bytes[2].toInt() and 0xFF, uid)
        }
    }
}

internal sealed interface AncsAnswer {
    data class Attributes(val uid: Long, val appId: String, val title: String, val message: String) : AncsAnswer
    data class AppName(val appId: String, val name: String) : AncsAnswer
}

/** Data Source answers put back together: one may come in several packets, and only one is asked for at a time. */
internal class AncsAnswers {
    private var buffer = ByteArray(0)

    /** The answer [bytes] completes, or null while parts are missing. */
    fun add(bytes: ByteArray): AncsAnswer? {
        buffer += bytes
        val answer = when (buffer.firstOrNull()?.toInt()) {
            0 -> attributes()
            1 -> appName()
            null -> null
            else -> null.also { buffer = ByteArray(0) }
        }
        if (answer != null) buffer = ByteArray(0)
        return answer
    }

    fun reset() {
        buffer = ByteArray(0)
    }

    private fun attributes(): AncsAnswer? {
        if (buffer.size < 5) return null
        val uid = (0 until 4).fold(0L) { acc, i -> acc or ((buffer[1 + i].toLong() and 0xFF) shl (8 * i)) }
        val values = tuples(5, 3) ?: return null
        return AncsAnswer.Attributes(uid, values[Ancs.APP_IDENTIFIER] ?: "", values[Ancs.TITLE] ?: "", values[Ancs.MESSAGE] ?: "")
    }

    private fun appName(): AncsAnswer? {
        val end = (1 until buffer.size).firstOrNull { buffer[it] == 0.toByte() } ?: return null
        val appId = String(buffer, 1, end - 1, Charsets.UTF_8)
        val values = tuples(end + 1, 1) ?: return null
        return AncsAnswer.AppName(appId, values.values.single())
    }

    /** [count] attribute tuples (ID, 16-bit length, value) from [start], by ID; null while one is cut. */
    private fun tuples(start: Int, count: Int): Map<Int, String>? {
        var at = start
        val values = HashMap<Int, String>()
        repeat(count) {
            if (buffer.size < at + 3) return null
            val length = (buffer[at + 1].toInt() and 0xFF) or ((buffer[at + 2].toInt() and 0xFF) shl 8)
            if (buffer.size < at + 3 + length) return null
            values[buffer[at].toInt() and 0xFF] = String(buffer, at + 3, length, Charsets.UTF_8)
            at += 3 + length
        }
        return values
    }
}
