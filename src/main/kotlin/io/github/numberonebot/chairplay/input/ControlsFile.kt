package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.config.readPlain
import io.github.numberonebot.chairplay.config.writeConfigText
import java.nio.file.Files
import java.nio.file.Path

/** What a save of the Keyboard page's changes came to. */
sealed interface ControlsSave {
    /** Written: the bindings now in force, and every setting written, including actions that lost a key to the change. */
    class Saved(val config: ControlsConfig, val changes: Map<String, String>) : ControlsSave

    /** Not written: the start would refuse the file for [message], about the change to [key]. */
    class Refused(val key: String, val message: String) : ControlsSave
}

/**
 * Writes the Keyboard page's changes to input.properties and the profile files.
 *
 *  - The file is written whole from [CONTROLS_TEMPLATE]: a changed action is a plain line, one back at its defaults a comment.
 *  - A key another action has moves at once: that action loses it in the same write.
 *  - Each change is checked with the start's own parser first, so its reasons read as the file's do.
 *  - Keys go to the profile the page shows, or else the one in force: [gameProfile] or the one chosen.
 *    It has its own file ([PROFILE_TEMPLATE]) unless it is Default.
 * The page also copies, renames and deletes profiles here.
 */
class ControlsFile(
    private val dir: Path,
    private val gameProfile: () -> String? = { GameProfile.name },
    /** The profile [gameProfile] is held over ([GameProfile.under]): its bindings stay in force under the page's. */
    private val under: () -> String? = { GameProfile.under },
) {
    private val path = dir.resolve(ControlsConfig.FILE)
    private val profiles = InputProfiles(dir)

    /** The bindings as the files have them now: [shown]'s while another app holds a profile, or else those in force. */
    fun read(shown: String? = null): ControlsConfig =
        ControlsConfig.load(dir, gameProfile()?.let { held -> shown?.let(profiles::find) ?: held })

    /** The profiles another app holds, the one whose bindings win first; none while no app holds any. */
    fun held(): List<String> = listOfNotNull(gameProfile(), under()).mapNotNull(profiles::find)

    /** What a change leaves in force: [gameProfile]'s bindings over [under]'s. */
    private fun saved(changes: Map<String, String>) = ControlsSave.Saved(GameProfile.config(dir, gameProfile(), under()), changes)

    /** Every profile's name, Default first. */
    fun profiles(): List<String> = profiles.names()

    /** Saves [changes], the keys among them to [shown]'s profile, or else to the one in force. */
    @Synchronized
    fun save(changes: Map<String, String>, shown: String? = null): ControlsSave {
        require(changes.isNotEmpty()) { "nothing to save" }
        val target = shown?.let { profiles.find(it) ?: return noProfile(it) } ?: gameProfile()
        val all = LinkedHashMap(changes)
        changes[ControlsConfig.PROFILE]?.let { name -> all[ControlsConfig.PROFILE] = profiles.find(name) ?: return noProfile(name) }
        val current = runCatching { ControlsConfig.load(dir, target) }.getOrElse { return refused(changes, it) }
        // A profile's file holds its keys; Default's are input.properties' own.
        val own = !InputProfiles.isDefault(current.profile)
        val general = runCatching { readPlain(path, ControlsConfig.REMEDY) }.getOrElse { return refused(changes, it) }
        val keys = if (!own) general
        else runCatching { readPlain(profiles.file(current.profile), ControlsConfig.REMEDY) }.getOrElse { return refused(changes, it) }
        for ((key, value) in changes) {
            val action = ControlAction.entries.firstOrNull { it.key == key } ?: continue
            val taken = names(value).mapNotNull(InputNames::parse).toSet()
            for (other in ControlAction.entries) {
                // An action the user never wrote stays unwritten: the written line already wins the key.
                if (other == action || other.drive != action.drive || other.key in changes || (other.key !in keys && other.key !in all)) continue
                val old = all[other.key]?.let(::names) ?: current.keys(other)
                val kept = old.filter { InputNames.parse(it) !in taken }
                if (kept.size != old.size) all[other.key] = kept.joinToString(", ")
            }
        }
        val isKey = { key: String -> own && key.startsWith(ControlsConfig.KEY_PREFIX) }
        val newGeneral = general + all.filterKeys { !isKey(it) }
        val newKeys = keys.filterKeys { it.startsWith(ControlsConfig.KEY_PREFIX) } + all.filterKeys(isKey)
        // The settings as the start would read them, checked before anything is written.
        val merged = if (own) newGeneral.filterKeys { !it.startsWith(ControlsConfig.KEY_PREFIX) } + newKeys else newGeneral
        runCatching { ControlsConfig.parse(CONTROLS_TEMPLATE.render(merged)) }.getOrElse { return refused(changes, it) }
        writeConfigText(path, CONTROLS_TEMPLATE.render(newGeneral))
        if (own) writeConfigText(profiles.file(current.profile), PROFILE_TEMPLATE.render(newKeys))
        return saved(all)
    }

    /** A new profile with [from]'s keys alone, named by [InputProfiles.copyName]; chosen unless another app holds one. */
    @Synchronized
    fun copy(from: String): ControlsSave {
        val source = profiles.find(from) ?: return noProfile(from)
        val name = profiles.copyName(source)
        val keys = readPlain(profiles.file(source), ControlsConfig.REMEDY).filterKeys { it.startsWith(ControlsConfig.KEY_PREFIX) }
        writeConfigText(profiles.file(name), PROFILE_TEMPLATE.render(keys))
        return if (gameProfile() != null) saved(emptyMap()) else save(mapOf(ControlsConfig.PROFILE to name))
    }

    /** [from] named [to], chosen still if it was; not Default, not one another app holds, not onto another's name. */
    @Synchronized
    fun rename(from: String, to: String): ControlsSave {
        val source = profiles.find(from) ?: return noProfile(from)
        locked(source)?.let { return it }
        profiles.problem(to, except = source)?.let { return ControlsSave.Refused(ControlsConfig.PROFILE, it) }
        val name = to.trim()
        // Through a temporary name, as Windows treats a change of case alone as the same file.
        val passing = dir.resolve("input.$name.renaming")
        Files.move(profiles.file(source), passing)
        Files.move(passing, profiles.file(name))
        return if (chosen().equals(source, ignoreCase = true)) save(mapOf(ControlsConfig.PROFILE to name)) else saved(emptyMap())
    }

    /** Deletes [name]'s file; not Default's, not one another app holds. The chosen one gives way to Default. */
    @Synchronized
    fun delete(name: String): ControlsSave {
        val source = profiles.find(name) ?: return noProfile(name)
        locked(source)?.let { return it }
        Files.delete(profiles.file(source))
        return if (chosen().equals(source, ignoreCase = true)) save(mapOf(ControlsConfig.PROFILE to InputProfiles.DEFAULT))
        else saved(emptyMap())
    }

    private fun chosen(): String? = readPlain(path, ControlsConfig.REMEDY)[ControlsConfig.PROFILE]?.trim()

    private fun locked(profile: String): ControlsSave.Refused? = when {
        InputProfiles.isDefault(profile) -> ControlsSave.Refused(ControlsConfig.PROFILE, "Default is the profile in input.properties")
        profile in held() ->
            ControlsSave.Refused(ControlsConfig.PROFILE, "Another app uses this profile")
        else -> null
    }

    private fun noProfile(name: String) = ControlsSave.Refused(ControlsConfig.PROFILE, "No input profile is named $name")

    private fun names(value: String) = value.split(',').map(String::trim).filter(String::isNotEmpty)

    /** The parser names the setting it refuses; the change it names, or else the first, carries the reason. */
    private fun refused(changes: Map<String, String>, error: Throwable): ControlsSave.Refused {
        val message = error.message ?: error.javaClass.simpleName
        val key = changes.keys.firstOrNull { Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(message) } ?: changes.keys.first()
        return ControlsSave.Refused(key, message)
    }
}
