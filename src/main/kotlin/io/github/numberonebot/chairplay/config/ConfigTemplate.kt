package io.github.numberonebot.chairplay.config

import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.exists
import kotlin.io.path.readText

/** A commented group of settings in a template, with their default values. */
internal class SettingBlock(val comment: String, vararg entries: Pair<String, String>) {
    val entries = entries.toList()
}

/**
 * A config file as the app writes it (owner, 2026-11-29): the file holds only what the user changed, as plain lines;
 * every other setting is its default as a commented line under its description, so the file still lists every
 * setting and a changed default reaches everyone who never set it. A value equal to its default is written commented,
 * whatever its spaces; a key the template does not know is kept, at the end.
 */
internal class ConfigTemplate(val header: String, val blocks: List<SettingBlock>) {
    /** Every setting's default, in the file's order. */
    val defaults: Map<String, String> = blocks.flatMap { it.entries }.toMap()

    /** The plain lines that differ from their default, unknown keys among them. */
    fun changed(plain: Map<String, String>): Map<String, String> = plain.filter { (key, value) -> defaults[key]?.trim() != value.trim() }

    /** Every setting's value: the plain lines over the defaults. */
    fun effective(plain: Map<String, String>): Map<String, String> = defaults + plain

    /** The whole file for the plain lines [plain]. */
    fun render(plain: Map<String, String>): String = buildString {
        val changed = changed(plain)
        append(header)
        for (block in blocks) {
            block.comment.lines().forEach { append("# ").append(it).append('\n') }
            for ((key, default) in block.entries) {
                val value = changed[key]
                if (value == null) append('#')
                append(escapeKey(key)).append('=').append(escapeValue(value ?: default)).append('\n')
            }
        }
        val unknown = changed.filterKeys { it !in defaults }
        if (unknown.isNotEmpty()) {
            append("# Not known to this version of ChairPlay; kept as it is.\n")
            for ((key, value) in unknown) append(escapeKey(key)).append('=').append(escapeValue(value)).append('\n')
        }
    }
}

/** Replaces [file] with [text] in one step, so a reader never sees half a file. */
internal fun writeConfigText(file: Path, text: String) {
    Files.createDirectories(file.toAbsolutePath().parent)
    val temporary = file.resolveSibling("${file.fileName}.saving")
    Files.writeString(temporary, text)
    try {
        replaceAtomically(temporary, file)
    } finally {
        Files.deleteIfExists(temporary)
    }
}

/**
 * Moves [temporary] over [file] in one step. Defender or the search indexer may hold [file] for a moment without letting it be
 * replaced: the move is tried again for about half a second, never replaced by a copy a reader could see half written.
 */
internal fun replaceAtomically(temporary: Path, file: Path) {
    repeat(9) {
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            return
        } catch (_: AccessDeniedException) {
            Thread.sleep(50)
        }
    }
    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

/** Writes [template]'s text for [file]'s plain lines when the file is missing or says something else; returns that text. */
internal fun renderConfig(file: Path, template: ConfigTemplate, remedy: String): String {
    val text = template.render(readPlain(file, remedy))
    // readText, as loadProperties reads: bytes that are not UTF-8 are U+FFFD, not an error (DamagedFile).
    if (!file.exists() || file.readText() != text) writeConfigText(file, text)
    return text
}

/** The plain lines of [file] (a commented line is not read); none when there is no file. */
internal fun readPlain(file: Path, remedy: String): Map<String, String> {
    if (!file.exists()) return emptyMap()
    val properties = loadProperties(file, remedy)
    return properties.stringPropertyNames().associateWith { properties.getProperty(it) }
}
