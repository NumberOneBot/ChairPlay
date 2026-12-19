package io.github.numberonebot.chairplay.config

import java.nio.file.Path
import java.util.Properties
import kotlin.io.path.reader

/**
 * One of the app's own files that cannot be read: [file], what is wrong ([problem]), and what to do ([todo]).
 * The start shows it, since Java's own message ("Input length = 1") names no file.
 */
internal class DamagedFileException(val file: Path, problem: String, todo: String, cause: Throwable? = null) :
    IllegalArgumentException("${file.fileName} $problem. $todo", cause)

/**
 * Reads [file] as properties, or throws a [DamagedFileException] saying why.
 *
 * A backslash starts an escape, and \u needs four hex digits after it. A Windows path typed with single backslashes
 * (C:\users) breaks that. [remedy] is the other way out, such as "delete it to get the defaults back".
 * Bytes that are not UTF-8 read as U+FFFD, not as an error.
 */
internal fun loadProperties(file: Path, remedy: String): Properties = try {
    Properties().apply { file.reader().use(::load) }
} catch (error: IllegalArgumentException) {
    // Properties' only refusal: "Malformed \uxxxx encoding."
    throw DamagedFileException(file, "has a \\u without four hexadecimal digits after it",
        "Write each backslash in it as \\\\, or $remedy", error)
}
