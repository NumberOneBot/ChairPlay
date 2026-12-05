package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.notifications.IphoneNotices
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The paired iPhone's notifications over Bluetooth LE (ANCS), through the desktop UI DLL (ancs.cc): the channel opened
 * as ChairPlay starts and tried again every 30 s while no iPhone is paired over LE or it is out of reach. Its packets
 * and [notices]' requests take turns on one thread; an answer not come in 5 s is given up ([IphoneNotices.stalled]).
 */
internal class WindowsAncs(
    private val status: (String) -> Unit,
    private val notices: (write: (ByteArray) -> Unit) -> IphoneNotices,
) : AutoCloseable {
    private interface Data : Callback {
        fun invoke(channel: Int, data: Pointer, length: Int)
    }

    private interface Api : Library {
        fun cpw_ancs_open(callback: Data, detail: IntByReference, handle: PointerByReference): Int
        fun cpw_ancs_write(handle: Pointer, data: ByteArray, length: Int): Int
        fun cpw_ancs_close(handle: Pointer)
    }

    private val api: Api by lazy {
        val dll = WindowsWebView.library() ?: error("chairplay_webview.dll was not found")
        Native.load(dll.absolutePath, Api::class.java)
    }
    private val thread = Executors.newSingleThreadScheduledExecutor { Thread(it, "iphone-notifications").apply { isDaemon = true } }
    private var handle: Pointer? = null
    private var lastOutcome: Int? = null
    private var answers = 0L
    private val listener = notices(::write)

    // Kept here: JNA lets a callback go once nothing holds it, and the DLL calls it for as long as the channel is open.
    private val callback = object : Data {
        override fun invoke(channel: Int, data: Pointer, length: Int) {
            val bytes = data.getByteArray(0, length)
            thread.execute {
                if (channel == 0) listener.source(bytes) else {
                    answers++
                    listener.data(bytes)
                }
            }
        }
    }

    fun start() {
        running = this
        thread.execute(::open)
    }

    companion object {
        /** The channel started, opened again as the iPhone's LE pairing comes or goes. */
        @Volatile var running: WindowsAncs? = null
            private set
    }

    /** Opens the channel again at once: the iPhone's LE pairing came or went. */
    fun reopen() = thread.execute {
        handle?.let(api::cpw_ancs_close)
        handle = null
        retry?.cancel(false)
        open()
    }

    private var retry: java.util.concurrent.ScheduledFuture<*>? = null

    private fun open() {
        if (handle != null) return
        val detail = IntByReference()
        val opened = PointerByReference()
        val outcome = runCatching { api.cpw_ancs_open(callback, detail, opened) }.getOrElse {
            log("iPhone notifications: $it")
            return
        }
        if (outcome != lastOutcome) log("iPhone notifications: ${describe(outcome, detail.value)}")
        lastOutcome = outcome
        runCatching { status(if (outcome == 0) "receiving" else if (outcome == 1) "unpaired" else "out-of-reach") }
        if (outcome == 0) handle = opened.value else retry = thread.schedule(::open, 30, TimeUnit.SECONDS)
    }

    private fun write(bytes: ByteArray) {
        val open = handle ?: return
        val status = api.cpw_ancs_write(open, bytes, bytes.size)
        if (status != 0) log("iPhone notifications: request refused (0x${status.toUInt().toString(16)})")
        val before = answers
        thread.schedule({ if (listener.busy && answers == before) listener.stalled() }, 5, TimeUnit.SECONDS)
    }

    override fun close() {
        thread.submit { handle?.let(api::cpw_ancs_close) }.get(5, TimeUnit.SECONDS)
        thread.shutdownNow()
    }

    private fun describe(outcome: Int, detail: Int) = when (outcome) {
        0 -> "receiving"
        1 -> "no iPhone paired over Bluetooth LE"
        2 -> "iPhone out of reach"
        3 -> "the iPhone refused them (status ${detail and 0xFF}, ATT error ${detail shr 8})"
        else -> "failed (HRESULT 0x${outcome.toUInt().toString(16)})"
    }
}
