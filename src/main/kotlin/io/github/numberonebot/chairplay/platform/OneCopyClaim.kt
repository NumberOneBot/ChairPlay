package io.github.numberonebot.chairplay.platform

import java.io.Closeable

/** A system-wide claim on a name that keeps a second copy of the app from running. */
internal fun interface OneCopyClaim {
    /**
     * Claims [name], waiting up to [timeoutMillis] for a closing copy; null if another copy holds it.
     *
     * The claim lasts until it is closed or the process ends.
     */
    fun claim(name: String, timeoutMillis: Long): Closeable?
}
