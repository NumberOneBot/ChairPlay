package io.github.numberonebot.chairplay.input

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.path.name

/**
 * The input profiles in the app folder: sets of bindings, each in input.<name>.properties; Default's are in
 * input.properties itself (owner, 2026-12-11). A name is what the file is called, so only letters, digits, spaces,
 * hyphens and underscores, up to 24, can make one.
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
    @Volatile var name: String? = null

    /**
     * Holds [held], or lets go with null, and puts the bindings it brings in force in [bindings], read from [dir]; files
     * that can't be read leave the bindings as they are, said in the [log]. A profile held [over] it (a cockpit cursor's
     * over a game's, owner 2026-12-12) adds its bindings, its own inputs first, and is the one the Input page shows.
     */
    fun hold(held: String?, over: String?, dir: Path, bindings: AtomicReference<ControlsConfig>, log: (String) -> Unit) {
        val top = over?.takeIf { held != null }
        name = top ?: held
        var config = runCatching { ControlsConfig.load(dir, held) }.getOrElse { return log("input profile $held not read: ${it.message}") }
        if (top != null) {
            config = runCatching { ControlsConfig.load(dir, top).over(config) }.getOrElse { return log("input profile $top not read: ${it.message}") }
        }
        bindings.set(config)
        val under = if (top != null) " over $held" else ""
        log(if (config.held) "input profile ${config.profile}$under, held by another app" else "input profile ${config.profile}$under")
    }
}
