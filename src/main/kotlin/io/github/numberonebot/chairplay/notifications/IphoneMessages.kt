package io.github.numberonebot.chairplay.notifications

import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.platform.Bluetooth
import io.github.numberonebot.chairplay.platform.RfcommLink
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The iPhone's messages (SMS and iMessage) as notifications, over the plain Bluetooth pairing ([MessageAccess]).
 *
 * Works with or without a CarPlay session. While the [iphone] (its address) is connected over Bluetooth,
 * one session is kept; the app never calls the iPhone up itself. In the session:
 *  - the iPhone's message server is asked for its events;
 *  - the iPhone connects back to the PC's own service with each event;
 *  - a new message is fetched and [show]n.
 * [status] tells the pages how it is: "receiving", "forbidden" while the iPhone's switch for this PC is off, or null.
 * Messages that came while no session was open are lost: the iPhone does not send them later.
 */
internal class IphoneMessages(
    private val bluetooth: Bluetooth,
    private val iphone: () -> String?,
    private val show: (IphoneNotice) -> Unit,
    private val status: (String?) -> Unit,
    /** How long the iPhone has to connect back once it is asked for its events; it did within a second. */
    private val backWaitMillis: Long = 30_000,
) {
    private sealed interface Told {
        data object Connected : Told
        data class New(val handle: String) : Told
        data object Closed : Told
    }

    private val told = LinkedBlockingQueue<Told>()
    private var serving = false
    private var last: String? = null

    /** Keeps the sessions for as long as the app runs. */
    fun start() {
        thread(isDaemon = true, name = "iphone-messages") {
            while (true) {
                val address = runCatching(iphone).getOrNull()
                tell(if (address == null) null else runCatching {
                    serve()
                    session(address)
                }.onFailure { log("iPhone messages: $it") }.getOrNull())
                // The iPhone forbids a session asked for soon after the one before.
                Thread.sleep(if (address == null) WATCH_MILLIS else RETRY_MILLIS)
            }
        }
    }

    /** The status to the pages, and each change of it to the log. */
    private fun tell(now: String?) {
        if (now != last) log("iPhone messages: ${now ?: "no session"}")
        last = now
        status(now)
    }

    /** The PC's own service, opened once: each connection of the iPhone's is answered on a thread of its own. */
    private fun serve() {
        if (serving) return
        val server = bluetooth.listenRfcomm(MessageAccess::records)
        serving = true
        thread(isDaemon = true, name = "iphone-message-events") {
            runCatching { while (true) server.accept().use(::events) }.onFailure { log("iPhone messages: service closed: $it") }
            serving = false
        }
    }

    /**
     * One session with the iPhone at [address], until the iPhone ends it; what the status is after: "forbidden" when
     * the iPhone let the PC at no messages, null otherwise.
     */
    fun session(address: String): String? {
        told.clear()
        val link = try {
            bluetooth.connectRfcomm(address, MessageAccess.SERVER)
        } catch (_: IOException) {
            return null
        }
        link.use {
            fun ask(request: ByteArray): ObexPacket {
                link.output.write(request)
                link.output.flush()
                return Obex.read(link.input) ?: throw IOException("the iPhone closed its message server")
            }
            val answer = ask(MessageAccess.connect())
            if (answer.code != Obex.OK) return "forbidden".takeIf { answer.code == Obex.FORBIDDEN }
            val connection = answer.headers(skip = Obex.CONNECT_FIELDS)[Obex.CONNECTION_ID] ?: return null
            if (ask(MessageAccess.register(connection)).code != Obex.OK) return null
            if (told.poll(backWaitMillis, TimeUnit.MILLISECONDS) != Told.Connected) return null
            tell("receiving")
            try {
                while (true) {
                    when (val next = told.take()) {
                        is Told.New -> message(next.handle, connection, ::ask)?.let(show)
                        Told.Closed -> return null
                        Told.Connected -> {}
                    }
                }
            } finally {
                runCatching { ask(MessageAccess.disconnect(connection)) }
            }
        }
    }

    /** The message of [handle], asked of the iPhone in as many parts as it sends, as a notification. */
    private fun message(handle: String, connection: ByteArray, ask: (ByteArray) -> ObexPacket): IphoneNotice? {
        var answer = ask(MessageAccess.getMessage(connection, handle))
        var body = answer.headers()[Obex.BODY] ?: ByteArray(0)
        while (answer.code == Obex.CONTINUE) {
            answer = ask(MessageAccess.more(connection))
            body += answer.headers()[Obex.BODY] ?: ByteArray(0)
        }
        if (answer.code != Obex.OK) return null
        val message = MessageAccess.message(String(body, Charsets.UTF_8)) ?: return null
        // The handle, a hexadecimal number, names the notification, as an LE notification's UID does.
        val uid = handle.toULongOrNull(16)?.toLong() ?: handle.hashCode().toLong()
        return IphoneNotice(uid, "Messages", message.sender, message.text, popup = true)
    }

    /** One connection of the iPhone's to the PC's service: its Connect answered, each event report taken and told. */
    fun events(peer: RfcommLink) {
        told += Told.Connected
        try {
            var report = ByteArray(0)
            while (true) {
                val request = Obex.read(peer.input) ?: return
                when (request.code) {
                    Obex.CONNECT -> peer.output.write(MessageAccess.connected())
                    Obex.PUT, Obex.PUT_FINAL -> {
                        report += request.headers()[Obex.BODY] ?: ByteArray(0)
                        peer.output.write(Obex.packet(if (request.code == Obex.PUT_FINAL) Obex.OK else Obex.CONTINUE))
                        if (request.code == Obex.PUT_FINAL) {
                            MessageAccess.newMessages(String(report, Charsets.UTF_8)).forEach { told += Told.New(it) }
                            report = ByteArray(0)
                        }
                    }
                    Obex.DISCONNECT -> peer.output.write(Obex.packet(Obex.OK))
                    else -> peer.output.write(Obex.packet(Obex.NOT_IMPLEMENTED))
                }
                peer.output.flush()
            }
        } finally {
            told += Told.Closed
        }
    }

    private companion object {
        const val WATCH_MILLIS = 10_000L
        const val RETRY_MILLIS = 30_000L
    }
}
