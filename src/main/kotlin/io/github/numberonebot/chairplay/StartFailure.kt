package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.log.AppLog
import io.github.numberonebot.chairplay.platform.Platforms
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Runs the app's [start] and reports its failure, since the app has no console.
 *
 * [start] does the setup, then runs the window loop, which calls `windowsOpen` once every window is open.
 * A failure (a bad setting, no OpenGL, an error in the loop) goes into [log] with its stack. A message box ([show])
 * gives the reason and the log file, and the process [exit]s with code 1. Without the exit, the settings server's
 * thread would keep the process running with no window, and the next start would find ChairPlay already running.
 */
internal fun guardStart(
    log: AppLog,
    show: (String) -> Unit = { Platforms.current.shell.showError(it) },
    exit: (Int) -> Unit = { exitProcess(it) },
    start: (windowsOpen: () -> Unit) -> Unit,
) {
    val open = AtomicBoolean()
    try {
        start { open.set(true) }
    } catch (error: Throwable) {
        val what = if (open.get()) "ChairPlay stopped working" else "ChairPlay could not start"
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString().trimEnd()
        log.error("$what: $stack")
        runCatching { show(failureText(what, error, log.path)) }.onFailure { log.error("the message box did not show: $it") }
        exit(1)
    }
}

/** What the message box says: [what] happened, why, and where the details are ([logFile], null when no log file opened). */
private fun failureText(what: String, error: Throwable, logFile: Path?): String {
    val reason = generateSequence(error) { it.cause }.firstNotNullOfOrNull { it.message?.trim()?.trimEnd('.')?.ifEmpty { null } }
        ?: error.javaClass.simpleName
    val details = if (logFile != null) "The details are in logs\\${logFile.fileName} in the app folder."
    else "No log file was written. Report this message at $ISSUES."
    return "$what: $reason. $details"
}

private const val ISSUES = "https://github.com/NumberOneBot/ChairPlay/issues"
