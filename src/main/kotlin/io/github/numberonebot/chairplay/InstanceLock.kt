package io.github.numberonebot.chairplay

import java.io.Closeable
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/**
 * One ChairPlay at a time per app folder.
 *
 * A closed run's window goes at once, but it ends its CarPlay session for a few more seconds and holds Bluetooth.
 * A run started then finds the iPhone busy. A file lock is freed by the system however the run ends.
 */
internal class InstanceLock private constructor(private val channel: FileChannel, private val lock: FileLock?) : Closeable {
    override fun close() {
        runCatching { lock?.release() }
        channel.close()
    }

    companion object {
        const val FILE = "ChairPlay.lock"
        private const val POLL_MILLIS = 200L

        /**
         * Takes the lock in [dir], calling [onWait] and waiting up to [timeoutMillis] while another run holds it.
         * After that it goes on without the lock rather than not start at all.
         */
        fun acquire(dir: Path, timeoutMillis: Long, onWait: () -> Unit = {}): InstanceLock {
            val channel = FileChannel.open(dir.resolve(FILE), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
            val deadline = System.nanoTime() + timeoutMillis * 1_000_000
            var waited = false
            while (true) {
                val lock = try {
                    channel.tryLock()
                } catch (_: OverlappingFileLockException) {
                    null
                }
                if (lock != null) return InstanceLock(channel, lock)
                if (System.nanoTime() >= deadline) return InstanceLock(channel, null)
                if (!waited) {
                    waited = true
                    onWait()
                }
                Thread.sleep(POLL_MILLIS)
            }
        }
    }
}
