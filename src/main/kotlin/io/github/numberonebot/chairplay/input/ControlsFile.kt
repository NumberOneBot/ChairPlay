package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.config.readPlain
import io.github.numberonebot.chairplay.config.writeConfigText
import java.nio.file.Path

/** What a save of the Keyboard page's changes came to. */
sealed interface ControlsSave {
    /** Written: the bindings as they now are, and every setting written, the actions keys were taken from among them. */
    class Saved(val config: ControlsConfig, val changes: Map<String, String>) : ControlsSave

    /** Not written: the start would refuse the file for [message], about the change to [key]. */
    class Refused(val key: String, val message: String) : ControlsSave
}

/**
 * input.properties as the Keyboard page changes it, written whole from [CONTROLS_TEMPLATE]: a changed action is a plain
 * line, one back at its defaults a comment again. A key that another action has moves at once: that action loses it in
 * the same write. Every change is checked with the start's own parser first, so its reasons read as the file's do.
 */
class ControlsFile(private val dir: Path) {
    private val path = dir.resolve(ControlsConfig.FILE)

    /** The bindings as the file has them now. */
    fun read(): ControlsConfig = ControlsConfig.load(dir)

    @Synchronized
    fun save(changes: Map<String, String>): ControlsSave {
        require(changes.isNotEmpty()) { "nothing to save" }
        val plain = runCatching { readPlain(path, ControlsConfig.REMEDY) }.getOrElse { return refused(changes, it) }
        val current = runCatching { ControlsConfig.parse(CONTROLS_TEMPLATE.render(plain)) }.getOrElse { return refused(changes, it) }
        val all = LinkedHashMap(changes)
        for ((key, value) in changes) {
            val action = ControlAction.entries.firstOrNull { it.key == key } ?: continue
            val taken = names(value).mapNotNull(InputNames::parse).toSet()
            for (other in ControlAction.entries) {
                // An action the user never wrote stays unwritten: it gives the key up by the user's line winning.
                if (other == action || other.drive != action.drive || other.key in changes || (other.key !in plain && other.key !in all)) continue
                val keys = all[other.key]?.let(::names) ?: current.keys(other)
                val kept = keys.filter { InputNames.parse(it) !in taken }
                if (kept.size != keys.size) all[other.key] = kept.joinToString(", ")
            }
        }
        // The exact text that will be written is what is checked: a value equal to its default goes back to a comment.
        val text = CONTROLS_TEMPLATE.render(LinkedHashMap(plain).apply { putAll(all) })
        val config = runCatching { ControlsConfig.parse(text) }.getOrElse { return refused(changes, it) }
        writeConfigText(path, text)
        return ControlsSave.Saved(config, all)
    }

    private fun names(value: String) = value.split(',').map(String::trim).filter(String::isNotEmpty)

    /** The parser names the setting it refuses; the change it names, or else the first, carries the reason. */
    private fun refused(changes: Map<String, String>, error: Throwable): ControlsSave.Refused {
        val message = error.message ?: error.javaClass.simpleName
        val key = changes.keys.firstOrNull { Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(message) } ?: changes.keys.first()
        return ControlsSave.Refused(key, message)
    }
}
