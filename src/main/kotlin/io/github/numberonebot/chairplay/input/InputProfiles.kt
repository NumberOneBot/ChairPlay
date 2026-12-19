package io.github.numberonebot.chairplay.input

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name

/**
 * The input profiles in the app folder: sets of bindings, each in input.<name>.properties; Default's are in
 * input.properties itself (owner, 2026-12-11). A name is what the file is called, so only letters, digits, spaces,
 * hyphens and underscores, up to [MAX], can make one.
 */
class InputProfiles(private val dir: Path) {
    fun file(name: String): Path = if (isDefault(name)) dir.resolve(ControlsConfig.FILE) else dir.resolve("input.$name.properties")

    /** Default first, then every profile file's name, ignoring case in their order. */
    fun names(): List<String> {
        val found = Files.list(dir).use { files ->
            files.map { FILE.matchEntire(it.name)?.groupValues?.get(1) }.toList().filterNotNull().filter { NAME.matches(it) }
        }
        return listOf(DEFAULT) + found.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    /** The profile's name as its file spells it, ignoring case; null for none. */
    fun find(name: String): String? = names().firstOrNull { it.equals(name.trim(), ignoreCase = true) }

    fun exists(name: String): Boolean = find(name) != null

    /** Why [name] can't name a profile, or null when it can; [except] is the profile being renamed, which may keep it. */
    fun problem(name: String, except: String? = null): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> "Enter a name"
            trimmed.length > MAX -> "Use $MAX characters at most"
            !NAME.matches(trimmed) -> "Use Latin letters, digits, spaces, hyphens, and underscores"
            isDefault(trimmed) -> "Default is the profile in input.properties"
            find(trimmed)?.takeIf { !it.equals(except, ignoreCase = true) } != null -> "Another profile is named ${find(trimmed)}"
            else -> null
        }
    }

    /** A copy's name: its base, the name without a _number at its end, and the first free number from 2, cut to fit. */
    fun copyName(from: String): String {
        val base = from.trim().replace(NUMBERED, "")
        var number = 2
        while (true) {
            val suffix = "_$number"
            val name = base.take(MAX - suffix.length).trimEnd() + suffix
            if (!exists(name)) return name
            number++
        }
    }

    companion object {
        const val DEFAULT = "Default"
        // Latin only and 15 at most, so a name fits the telemetry's 16-byte profile fields with its zero (owner, 2026-12-13).
        const val MAX = 15
        private val NAME = Regex("[A-Za-z0-9 _-]{1,$MAX}")
        private val FILE = Regex("input\\.(.+)\\.properties")
        private val NUMBERED = Regex("_\\d+$")

        fun isDefault(name: String) = name.trim().equals(DEFAULT, ignoreCase = true)
    }
}

/** The profile another app holds through its telemetry while it runs, over the one chosen; null for none. */
object HeldProfile {
    /** The profile the Input page shows and saves to. */
    @Volatile var name: String? = null
        private set

    /** The profile [name] is held over, whose bindings it adds to; null for none. */
    @Volatile var under: String? = null
        private set

    /**
     * The bindings in force from [dir]: [name]'s, and over [under]'s when it is held over one (a cockpit cursor's over a
     * game's, owner 2026-12-12), its own inputs first. A file that can't be read throws.
     */
    fun config(dir: Path, name: String? = this.name, under: String? = this.under): ControlsConfig {
        val base = ControlsConfig.load(dir, under ?: name)
        return if (under == null) base else ControlsConfig.load(dir, name).over(base)
    }

    /**
     * Holds [held], or lets go with null, and puts the bindings it brings in force through [set], read from [dir]; files
     * that can't be read leave the bindings as they are, said in the [log]. A profile held [over] it adds its bindings
     * ([config]) and is the one the Input page shows.
     */
    fun hold(held: String?, over: String?, dir: Path, set: (ControlsConfig) -> Unit, log: (String) -> Unit) {
        val top = over?.takeIf { held != null }
        under = held.takeIf { top != null }
        name = top ?: held
        val beneath = if (top != null) " over $held" else ""
        val config = runCatching { config(dir) }.getOrElse { return log("input profile $name$beneath not read: ${it.message}") }
        set(config)
        log(if (config.held) "input profile ${config.profile}$beneath, held by another app" else "input profile ${config.profile}$beneath")
    }
}
