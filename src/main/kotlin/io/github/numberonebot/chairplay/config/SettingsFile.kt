package io.github.numberonebot.chairplay.config

import java.nio.file.Path

/**
 * settings.properties as the start screen and the settings screen change it, written whole from [SETTINGS_TEMPLATE]:
 * a changed setting is a plain line, one back at its default a comment again (owner, 2026-11-29). The file is read
 * as UTF-8, as [DesktopConfig] reads it.
 */
class SettingsFile(private val file: Path) {
    /** Every setting: the file's own values over the template's defaults. */
    @Synchronized
    fun read(): Map<String, String> = SETTINGS_TEMPLATE.effective(readPlain(file, DesktopConfig.SETTINGS_REMEDY))

    /** Writes [changes] over the file's own values; the file is replaced in one step. */
    @Synchronized
    fun write(changes: Map<String, String>) {
        for ((key, value) in changes) {
            require(value.none { it == '\n' || it == '\r' }) { "$key: a value cannot hold a line break" }
        }
        val plain = readPlain(file, DesktopConfig.SETTINGS_REMEDY) + changes
        writeConfigText(file, SETTINGS_TEMPLATE.render(plain))
    }
}

/** Properties' escapes for a value: backslashes, leading spaces and tabs; other characters go as UTF-8. */
internal fun escapeValue(value: String): String {
    val out = StringBuilder()
    // Properties skips the spaces that start a value unless they are escaped.
    var leading = true
    for (c in value) {
        when (c) {
            '\\' -> out.append("\\\\")
            '\t' -> out.append("\\t")
            '\u000c' -> out.append("\\f")
            // A hand-typed `\n` reads as a line break; written raw it would split the line in two.
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            ' ' -> out.append(if (leading) "\\ " else " ")
            else -> out.append(c)
        }
        if (c != ' ') leading = false
    }
    return out.toString()
}

internal fun escapeKey(key: String): String = buildString {
    for (c in key) {
        when (c) {
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '=', ':', ' ', '#', '!', '\\' -> append('\\').append(c)
            else -> append(c)
        }
    }
}
