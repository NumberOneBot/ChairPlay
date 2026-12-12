package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.AreaRect
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.media.DecodedFrame
import io.github.numberonebot.chairplay.phone.ScreenKind
import io.github.numberonebot.chairplay.platform.Platforms
import java.io.Closeable
import java.nio.ByteBuffer
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Publishes the main CarPlay screen for games while [enabled] (bridge.picture). The decoder's thread converts each
 * picture into one of two BGRA buffers and leaves it for the worker, taking back the one still waiting if there is one:
 * the latest picture wins, and the decoder never waits on the worker or a game. The worker alone talks to [sink]: it
 * publishes, and between pictures wakes every 0.5 s to mark a picture over 1 s old frozen while the stream lasts.
 * The first failure is logged and ends publishing until [enabled] is turned off and on. Off holds no thread, buffer or
 * texture. The safe rect ([safe], in the pixels of [screen]) is scaled to a picture of another size.
 */
internal class FrameOutput(
    private val sink: FrameSink = Platforms.current.bridge.frames,
    private val screen: () -> WindowSize,
    private val safe: () -> AreaRect,
    private val log: (String) -> Unit,
    private val nanoTime: () -> Long = System::nanoTime,
    /** Starts the loop on its thread and returns it; the tests return one never started and drive [pass] themselves. */
    private val worker: (Runnable) -> Thread = ::daemon,
    /** A fresh converter for each time sharing turns on. */
    private val converters: () -> PictureConverter = ::BgraConverter,
    /** The splash at a size with its text, as BGRA ([Splash]). */
    private val splash: (Int, Int, String) -> ByteBuffer = Splash::picture,
) : FrameTap, Closeable {
    // Guards the hand-off between the decoder's thread and the worker; nobody holds it during a conversion or a call.
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val free = ArrayList<FrameSlot>(2)
    private var pending: FrameSlot? = null
    private var running = false
    private var streamStopped = false
    private var failure: String? = null
    // Whose screen a game shows ([screen]), and whether the worker has still to write it.
    private var screenShown = BridgeScreen.CARPLAY
    private var screenDue = false
    // ChairPlay's own reconnect over CarPlay's picture: the stream's end shows the splash in place of waiting.
    private var splashWanted = false
    private var splashPicture: Pair<WindowSize, ByteBuffer>? = null
    // Till the next stream starts: the old one's late pictures are not shown over the splash.
    @Volatile private var splashHold = false

    // Keeps a conversion off the converter and buffers while sharing turns on or off.
    private val convertLock = Any()
    // A fresh one per start: a closed converter could miss its colour-space setup if swscale reused the address.
    private var converter: PictureConverter? = null

    @Volatile private var publishing = false
    @Volatile private var streamActive = false

    // The worker's own state; start and stop touch it only while no worker runs.
    private var sinkOpen = false
    private var lastPicture: Long? = null
    private var frozen = false
    private var splashAt: Long? = null

    private val toggleLock = Any()
    private var thread: Thread? = null
    @Volatile private var on = false

    var enabled: Boolean
        get() = on
        set(value) {
            var turnedOn = false
            synchronized(toggleLock) {
                if (value == on) return
                on = value
                if (value) start() else stop()
                turnedOn = value && publishing
            }
            // CarPlay sends nothing while its screen is still, so ask for a picture; with no lock of ours held.
            if (turnedOn && streamActive) requestPicture()
        }

    @Volatile private var requestPicture: () -> Unit = {}

    override fun attach(requestPicture: () -> Unit) {
        this.requestPicture = requestPicture
    }

    override fun frame(screen: ScreenKind, frame: DecodedFrame) {
        // The old session's pictures, which come for seconds after a reconnect cleared it, leave the splash.
        if (screen != ScreenKind.MAIN || !publishing || splashHold) return
        synchronized(convertLock) {
            val converter = converter
            if (!publishing || converter == null) return
            // Two buffers suffice: the worker holds at most one, so the other is free or the one still waiting.
            val slot = lock.withLock { pending.also { pending = null } ?: free.removeLastOrNull() } ?: return
            // An Error too (out of direct or native memory): the decoder's thread must go on to show the picture.
            val filled = try {
                slot.fill(frame, converter)
            } catch (e: Throwable) {
                lock.withLock { free += slot; if (failure == null) failure = "cannot convert the picture: $e"; wake.signal() }
                return
            }
            lock.withLock { pending = filled; wake.signal() }
        }
    }

    /**
     * Whose screen a game shows now ([BridgeScreen]): the worker writes the latest to the status, and again each time
     * sharing turns on, as each open starts at CarPlay's.
     */
    fun screen(screen: Int) {
        lock.withLock {
            screenShown = screen
            if (!running) return
            screenDue = true
            wake.signal()
        }
    }

    /**
     * ChairPlay connects again of its own (a reconnect asked for, a game's display taken; owner, 2026-12-08): while a
     * game's car screen shows CarPlay's picture, the stream's end shows the splash until CarPlay's next picture.
     */
    fun reconnecting() {
        splashOver(Splash.CONNECTING)
    }

    /**
     * ChairPlay closes, before the JVM exits (owner, 2026-12-12): over CarPlay's picture the stream ends here for the
     * picture, its splash saying so kept till the process ends; else the picture closes at once (state 0 for a game).
     */
    fun closing() {
        if (splashOver(Splash.SHUTTING_DOWN)) active(ScreenKind.MAIN, false) else close()
    }

    /** Whether the stream's end is to show the splash saying [text], drawn here by the caller: over CarPlay's only. */
    private fun splashOver(text: String): Boolean {
        val wanted = lock.withLock { publishing && streamActive && screenShown == BridgeScreen.CARPLAY }
        val picture = if (wanted) screen().let { it to splash(it.width, it.height, text) } else null
        lock.withLock { splashWanted = picture != null; splashHold = splashWanted; splashPicture = picture }
        return picture != null
    }

    override fun active(screen: ScreenKind, active: Boolean) {
        if (screen != ScreenKind.MAIN) return
        streamActive = active
        if (active) splashHold = false
        if (active || !publishing) return
        lock.withLock {
            pending?.let { free += it }
            pending = null
            streamStopped = true
            wake.signal()
        }
    }

    /**
     * One turn of the worker: waits up to [waitNanos] for something to do, then does it: tells a stopped stream, publishes
     * the waiting picture, or marks an old one frozen. False once the loop is to end.
     */
    internal fun pass(waitNanos: Long = WAKE_NANOS): Boolean {
        val job: FrameSlot?
        val stopped: Boolean
        val failed: String?
        val screen: Int?
        val showSplash: Boolean
        lock.withLock {
            var left = waitNanos
            while (running && pending == null && !streamStopped && failure == null && !screenDue && left > 0) {
                left = wake.awaitNanos(left)
            }
            if (!running) return false
            failed = failure.also { failure = null }
            stopped = streamStopped.also { streamStopped = false }
            showSplash = stopped && splashWanted
            if (stopped) splashWanted = false
            job = pending.also { pending = null }
            screen = screenShown.takeIf { screenDue }
            screenDue = false
        }
        try {
            if (failed != null) return fail(failed)
            screen?.let(sink::screen)
            if (stopped) {
                lastPicture = null
                // A splash showing stays through the stream's other stops, till CarPlay's picture or its 30 s.
                if (showSplash) splash()?.let { return fail(it) } else if (splashAt == null) sink.state(WAITING)
            }
            if (job != null) {
                val area = scaledSafe(safe(), screen(), job.width, job.height)
                sink.publish(checkNotNull(job.buffer), job.width, job.height, area)?.let { return fail(it) }
                lastPicture = nanoTime()
                frozen = false
                splashAt = null
            } else if (!stopped) {
                freezeIfOld()
                // CarPlay not back in 30 s: the car's own screen again, as without the splash.
                splashAt?.takeIf { nanoTime() - it > SPLASH_NANOS }?.let { sink.state(WAITING); splashAt = null }
            }
            return true
        } catch (e: Throwable) {
            // An Error too: an ended worker would leave the status saying a picture flows.
            return fail(e.toString())
        } finally {
            if (job != null) lock.withLock { free += job }
        }
    }

    /** Publishes the splash drawn for the display's size as a still picture; the sink's error, or null. */
    private fun splash(): String? {
        val (size, picture) = lock.withLock { splashPicture } ?: return null
        val area = scaledSafe(safe(), size, size.width, size.height)
        sink.publish(picture, size.width, size.height, area)?.let { return it }
        sink.state(FROZEN)
        frozen = true
        splashAt = nanoTime()
        return null
    }

    private fun freezeIfOld() {
        val last = lastPicture ?: return
        if (streamActive && !frozen && nanoTime() - last > FROZEN_NANOS) {
            sink.state(FROZEN)
            frozen = true
        }
    }

    /** Logs [reason] and lets the native side go (state 0 for a game) until sharing is turned off and on; false. */
    private fun fail(reason: String): Boolean {
        log("picture sharing: $reason; the picture is no longer shared until sharing is turned off and on")
        publishing = false
        lock.withLock { running = false }
        closeSink()
        return false
    }

    private fun closeSink() {
        if (!sinkOpen) return
        sinkOpen = false
        runCatching { sink.close() }.onFailure { log("picture sharing: cannot close: $it") }
    }

    private fun start() {
        val error = runCatching { sink.open() }.getOrElse { it.toString() }
        if (error != null) {
            log("picture sharing: cannot share the picture: $error; turn sharing off and on to try again")
            return
        }
        sinkOpen = true
        lastPicture = null
        frozen = false
        synchronized(convertLock) {
            converter = converters()
            lock.withLock {
                free.clear()
                free += FrameSlot()
                free += FrameSlot()
                pending = null
                streamStopped = false
                failure = null
                screenDue = screenShown != BridgeScreen.CARPLAY
                running = true
            }
            publishing = true
        }
        thread = worker(Runnable { while (pass()) Unit })
        log("picture sharing: sharing the picture")
    }

    private fun stop() {
        publishing = false
        lock.withLock { running = false; wake.signal() }
        thread?.join()
        thread = null
        synchronized(convertLock) {
            converter?.close()
            converter = null
            lock.withLock { free.clear(); pending = null }
        }
        if (sinkOpen) log("picture sharing: picture no longer shared")
        closeSink()
    }

    override fun close() {
        enabled = false
    }

    companion object {
        /** The default worker: the loop on a daemon thread of its own. */
        fun daemon(loop: Runnable): Thread = Thread(loop, "game-bridge").apply { isDaemon = true; start() }

        private const val WAITING = 1
        private const val FROZEN = 3
        private const val WAKE_NANOS = 500_000_000L
        private const val FROZEN_NANOS = 1_000_000_000L
        private const val SPLASH_NANOS = 30_000_000_000L
    }
}
