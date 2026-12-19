package io.github.numberonebot.chairplay.gps.usb

import io.github.numberonebot.chairplay.drive.GeoPoint
import io.github.numberonebot.chairplay.gps.UsbErrorCode
import io.github.numberonebot.chairplay.gps.UsbResult
import io.github.numberonebot.chairplay.gps.UsbSession
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * One simulation session in a session helper of its own.
 *
 * [offer] only stores the newest point and wakes the sender thread.
 * The sender keeps at most one set in flight and sends the newest point once its reply is in, so a stall brings no burst.
 * [close] drops the waiting point and is written under the lock the sender checks.
 * So no point taken before [close] reaches the helper after it; the helper runs it after the set in flight.
 * The simulated position is never cleared.
 * Every request names this session and generation, so none can act on a later session.
 *
 * [onLost] runs once, unless [close] came first, and the helper is then ended. It runs when:
 *  - the helper reports the phone gone;
 *  - the helper ends;
 *  - a set's reply never comes.
 * It runs on its own thread, never the reader's: its owner may wait for this session's reply under the lock it takes.
 */
internal class ProcessUsbSession(
    private val connection: HelperConnection,
    override val id: String,
    private val generation: Long,
    private val log: (String) -> Unit,
    private val timeouts: HelperTimeouts,
) : UsbSession {
    @Volatile private var acks = 0L
    override val acknowledged: Long get() = acks

    @Volatile override var onLost: (UsbErrorCode) -> Unit = {}

    private val latest = AtomicReference<GeoPoint?>()
    private val wake = ArrayBlockingQueue<Unit>(1)
    private val sendLock = Any()
    private val closing = AtomicBoolean()
    private val lost = AtomicBoolean()
    @Volatile private var fenced = false
    @Volatile private var lastRequest = System.nanoTime()
    @Volatile private var replaced = 0L

    /** Closed or lost: its helper is ended or ending. */
    val finished: Boolean get() = closing.get() || lost.get()

    private val tag = mapOf("session" to id, "generation" to generation)

    fun start() {
        connection.onEvent = { event ->
            if (event["event"] == "lost" && event["session"] == id && event["generation"] == generation) {
                lose(UsbErrorCode.entries.firstOrNull { it.key == event["code"] } ?: UsbErrorCode.LINK_LOST)
            }
        }
        connection.onEnd = { lose(UsbErrorCode.HELPER_FAILED) }
        if (connection.ended) lose(UsbErrorCode.HELPER_FAILED)
        Thread(::pump, "usb-gps-session-$generation").apply { isDaemon = true }.start()
    }

    override fun offer(point: GeoPoint) {
        if (fenced || finished || !valid(point)) return
        latest.set(point)
        wake.offer(Unit)
    }

    override fun close() {
        if (!closing.compareAndSet(false, true)) return
        fenced = true
        latest.set(null)
        wake.offer(Unit)
        if (!lost.get() && connection.alive()) {
            val request = synchronized(sendLock) { connection.send("close", tag) }
            when (val result = request.await(timeouts.closeMillis)) {
                is UsbResult.Ok -> log("USB GPS session $generation closed: $acks sets, $replaced replaced")
                is UsbResult.Failed -> log("USB GPS session $generation close: ${result.code.key}")
            }
        }
        connection.close(timeouts.exitGraceMillis)
    }

    /** Ends this session's helper within [millis], whatever its state, so a new session may start. */
    fun awaitExit(millis: Long) = connection.close(millis)

    private fun pump() {
        while (!finished) {
            wake.poll(timeouts.heartbeatMillis, TimeUnit.MILLISECONDS)
            if (finished) break
            val request = synchronized(sendLock) {
                if (fenced) null
                else latest.getAndSet(null)?.let { point ->
                    connection.send("set", tag + mapOf("latitude" to point.latitude, "longitude" to point.longitude))
                }
            }
            if (request == null) {
                if (System.nanoTime() - lastRequest >= TimeUnit.MILLISECONDS.toNanos(timeouts.heartbeatMillis)) heartbeat()
                continue
            }
            lastRequest = System.nanoTime()
            when (val result = request.await(timeouts.setMillis)) {
                is UsbResult.Ok -> if (result.value["applied"] == true) {
                    (result.value["acknowledged"] as? Long)?.let { acks = it }
                } else {
                    replaced++
                }
                is UsbResult.Failed -> when (result.code) {
                    UsbErrorCode.TIMEOUT, UsbErrorCode.LINK_LOST, UsbErrorCode.HELPER_FAILED, UsbErrorCode.PROTOCOL ->
                        lose(result.code)
                    else -> Unit
                }
            }
        }
    }

    private fun heartbeat() {
        lastRequest = System.nanoTime()
        val result = connection.call("ping", emptyMap(), timeouts.rpcMillis)
        if (result is UsbResult.Failed && !finished) {
            lose(if (result.code == UsbErrorCode.TIMEOUT) UsbErrorCode.TIMEOUT else UsbErrorCode.HELPER_FAILED)
        }
    }

    private fun lose(code: UsbErrorCode) {
        if (closing.get() || !lost.compareAndSet(false, true)) return
        fenced = true
        latest.set(null)
        wake.offer(Unit)
        log("USB GPS session $generation lost: ${code.key} after $acks sets")
        Thread({
            runCatching { onLost(code) }
            connection.close(timeouts.exitGraceMillis)
        }, "usb-gps-lost-$generation").apply { isDaemon = true }.start()
    }

    companion object {
        fun valid(point: GeoPoint) = point.latitude.isFinite() && point.longitude.isFinite() &&
            point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0
    }
}
