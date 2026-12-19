package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*
import java.io.StringReader
import java.nio.file.Path
import java.util.Properties
import io.github.numberonebot.chairplay.config.renderConfig

enum class WheelAction { KNOB, NONE }

/**
 * Key bindings and wheel settings from `input.properties` in the app folder.
 *
 * The app writes the file with defaults and their documentation on the first start.
 * A setting left out keeps its default; an empty one turns the action off.
 * A mistake stops the start with the setting named, so a typo never silently loses a control.
 */
data class ControlsConfig(
    val bindings: Map<InputBinding, ControlAction>,
    /** The drive actions' inputs, kept apart: the arrows tilt the knob in [bindings] and work the pedals here. */
    val driveBindings: Map<InputBinding, ControlAction> = emptyMap(),
    val repeatEvery: Int = 3,
    /** A held AltScreen zoom key steps on every N-th repeat; 0 steps once a press. */
    val zoomRepeatEvery: Int = 10,
    val wheel: WheelAction = WheelAction.KNOB,
    val wheelInvert: Boolean = false,
    val notchesPerStep: Int = 1,
    /** Each action's keys as the file names them, in its order. */
    private val keyNames: Map<ControlAction, List<String>> = emptyMap(),
    val globalEnabled: Boolean = false,
    /** global.joysticks: whether gamepad and wheel inputs act while another app has the focus. */
    val globalJoysticks: Boolean = false,
    /**
     * A held gamepad or wheel input repeats after [joystickRepeatDelay] ms, [joystickRepeatRate] times a second.
     * The keyboard repeats as Windows says.
     */
    val joystickRepeatDelay: Int = 500,
    val joystickRepeatRate: Int = 30,
    /** The file's settings the app doesn't know, ignored and named in a warning ([report]). */
    val ignored: List<String> = emptyList(),
    /** The input profile whose bindings these are; [fromGame] when another app holds it ([load]). */
    val profile: String = InputProfiles.DEFAULT,
    val fromGame: Boolean = false,
    /** held.screen.lock: a game's profile keeps only the keys that bring CarPlay back while it is not shown ([ScreenGate]). */
    val screenLock: Boolean = true,
) {
    /**
     * The first key bound to [action] as the file names it ("Escape", "Ctrl+Up"), for a button's label; null for none.
     *
     * The fixed track keys are skipped: the button already says what they do, so a key such as F9 labels it.
     * The windows' own Enter and Escape never label a button, as they are not bindings.
     */
    fun firstKey(action: ControlAction): String? = keyNames[action]?.firstOrNull { it.lowercase() !in UNLABELLED }

    /** Every key bound to [action], as the file names them, in its order; the fixed one first when the file lacks it. */
    fun keys(action: ControlAction): List<String> = keyNames[action].orEmpty()

    /**
     * These bindings laid over [base]'s, as a cockpit cursor's profile over a game's.
     *
     * An input bound in both keeps this one's action. The keys shown and every other setting stay these ones'.
     */
    fun over(base: ControlsConfig) = copy(bindings = base.bindings + bindings, driveBindings = base.driveBindings + driveBindings)

    /** These bindings with only [actions]' inputs; the keys shown and every setting stay ([ScreenGate]). */
    fun only(actions: Set<ControlAction>) =
        copy(bindings = bindings.filterValues { it in actions }, driveBindings = driveBindings.filterValues { it in actions })

    /** The keys [action] has whatever the file says: the keyboard's track keys for theirs. */
    fun fixedKeys(action: ControlAction): List<String> = FIXED.filter { it.action == action }.map { it.name }

    /** Why [action]'s [fixedKeys] stay its own; null for an action without any. */
    fun fixedReason(action: ControlAction): String? = FIXED.firstOrNull { it.action == action }?.reason

    fun summary(): String =
        "controls: ${bindings.values.toSet().size} actions, wheel=${if (wheel == WheelAction.NONE) "none" else "knob"}"

    /** Its log lines: [summary] as information, the settings it ignored as a warning. */
    fun report(info: (String) -> Unit, warn: (String) -> Unit) {
        info(summary())
        if (ignored.isNotEmpty()) warn("$FILE: ignored unknown settings: ${ignored.joinToString()}")
    }

    companion object {
        /** The bindings' file. */
        const val FILE = "input.properties"
        internal const val REMEDY = "delete it to get the default keys back"

        internal const val REPEAT = "key.repeat.every"
        internal const val ZOOM_REPEAT = "key.zoom.repeat.every"
        internal const val WHEEL = "wheel.action"
        internal const val INVERT = "wheel.invert"
        internal const val NOTCHES = "wheel.notches.per.step"
        internal const val GLOBAL = "global.enabled"
        const val GLOBAL_JOYSTICKS = "global.joysticks"
        const val SCREEN_LOCK = "held.screen.lock"
        internal const val JOY_DELAY = "joystick.repeat.delay"
        internal const val JOY_RATE = "joystick.repeat.rate"
        const val PROFILE = "input.profile"
        /** What every action's setting starts with: a profile's file holds only these. */
        internal const val KEY_PREFIX = "key."

        /**
         * A key an action always has, so the keyboard's track keys always do what they say.
         *
         * One the file leaves out comes first. It never labels a button, which already says what it does.
         * Enter and Escape are not fixed: ChairPlay's windows handle them ([WINDOW_KEYS]); elsewhere they are ordinary keys.
         */
        private class Fixed(val binding: KeyBinding, val action: ControlAction, val name: String, val reason: String)

        private val FIXED = listOf(
            Fixed(
                KeyBinding(MediaKeys.PREVIOUS, 0), ControlAction.MEDIA_PREVIOUS, "MediaPrevious",
                "the keyboard's Previous track key always goes back a track",
            ),
            Fixed(
                KeyBinding(MediaKeys.PLAY_PAUSE, 0), ControlAction.MEDIA_PLAY_PAUSE, "MediaPlayPause",
                "the keyboard's Play/Pause key always plays or pauses",
            ),
            Fixed(
                KeyBinding(MediaKeys.NEXT, 0), ControlAction.MEDIA_NEXT, "MediaNext",
                "the keyboard's Next track key always skips a track",
            ),
        )

        /** The fixed keys, which name no button. */
        private val UNLABELLED = FIXED.map { it.name.lowercase() }.toSet()

        /** In ChairPlay's windows Enter selects and Esc goes back whatever the bindings say, so the way back is never lost. */
        internal val WINDOW_KEYS = mapOf(
            KeyBinding(GLFW_KEY_ENTER, 0) to ControlAction.SELECT,
            KeyBinding(GLFW_KEY_ESCAPE, 0) to ControlAction.BACK,
        )

        /** The fixed keys, with any modifiers: they act only in ChairPlay's windows, never as global shortcuts. */
        val PINNED_KEYS: Set<Int> = FIXED.map { it.binding.key }.toSet()

        // Lazy, so parse() never runs while the companion is still being initialised.
        val DEFAULT: ControlsConfig by lazy { parse(Properties()) }

        /**
         * Reads [FILE] in [dir], first rewriting it when missing or stale (a default written plainly, an old description).
         *
         * The keys come from the first profile that applies:
         *  - [gameProfile], the one another app holds, when it has a file;
         *  - the one chosen in [PROFILE];
         *  - Default, whose keys are [FILE]'s own.
         * A game's profile turns both global switches on.
         */
        fun load(dir: Path, gameProfile: String? = GameProfile.name): ControlsConfig {
            val settings = properties(renderConfig(dir.resolve(FILE), CONTROLS_TEMPLATE, REMEDY))
            val profiles = InputProfiles(dir)
            val fromGame = gameProfile?.let(profiles::find)
            val profile = fromGame ?: settings.getProperty(PROFILE)?.let(profiles::find) ?: InputProfiles.DEFAULT
            val elsewhere = mutableListOf<String>()
            if (!InputProfiles.isDefault(profile)) {
                val keys = properties(renderConfig(profiles.file(profile), PROFILE_TEMPLATE, REMEDY))
                settings.stringPropertyNames().filter { it.startsWith(KEY_PREFIX) }.forEach(settings::remove)
                for (key in keys.stringPropertyNames()) if (key.startsWith(KEY_PREFIX)) settings[key] = keys[key] else elsewhere += key
            }
            if (fromGame != null) settings.putAll(mapOf(GLOBAL to "true", GLOBAL_JOYSTICKS to "true"))
            return parse(settings, profile, fromGame != null, elsewhere)
        }

        /** [FILE]'s [text] as the start reads it; a mistake throws with the setting named. */
        internal fun parse(text: String): ControlsConfig = parse(properties(text))

        private fun properties(text: String) = Properties().apply { load(StringReader(text)) }

        /** [elsewhere]: the settings a profile's file has that only [FILE] can hold, ignored as unknown ones are. */
        private fun parse(
            settings: Properties, profile: String = InputProfiles.DEFAULT, fromGame: Boolean = false, elsewhere: List<String> = emptyList(),
        ): ControlsConfig {
            val known = ControlAction.entries.map { it.key }.toSet() +
                setOf(REPEAT, ZOOM_REPEAT, WHEEL, INVERT, NOTCHES, GLOBAL, GLOBAL_JOYSTICKS, SCREEN_LOCK, JOY_DELAY, JOY_RATE, PROFILE)
            // A setting the app doesn't know, such as a removed action's, is ignored rather than refused.
            val ignored = (settings.stringPropertyNames().filter { it !in known } + elsewhere).sorted()
            val bindings = LinkedHashMap<InputBinding, ControlAction>()
            val driveBindings = LinkedHashMap<InputBinding, ControlAction>()
            val names = HashMap<Pair<Boolean, InputBinding>, String>()
            val boundNames = HashMap<ControlAction, MutableList<String>>()
            // Written actions go first, so a key the file gives one action beats a newer action's default.
            for (action in ControlAction.entries.sortedBy { settings.getProperty(it.key) == null }) {
                val written = settings.getProperty(action.key)
                val value = written ?: action.defaults
                val keys = value.split(',').map(String::trim).filter(String::isNotEmpty)
                val bound = boundNames.getOrPut(action) { mutableListOf() }
                val into = if (action.drive) driveBindings else bindings
                for (name in keys) {
                    val binding = InputNames.parse(name) ?: throw IllegalArgumentException(
                        "$FILE: ${action.key} = $value: \"$name\" is not an input; use a name such as F5, Ctrl+S, #290 or Pad A",
                    )
                    val axis = binding is PadAxis || binding is JoyAxis || binding is PadStick
                    val whole = (binding as? PadAxis)?.sign == 0 || (binding as? JoyAxis)?.sign == 0 || binding is PadStick
                    if (action.analog && !axis || whole && !action.analog) throw IllegalArgumentException(
                        "$FILE: ${action.key} = $value: $name " +
                            if (action.analog) "is not an axis; ${action.key} takes only an axis"
                            else "is a whole axis; only an analog action takes one",
                    )
                    FIXED.firstOrNull { it.binding == binding && it.action != action }?.let { fixed ->
                        throw IllegalArgumentException("$FILE: ${action.key} = $value: ${fixed.reason}; take $name out of ${action.key}")
                    }
                    // A default key a written action already took stays with it.
                    if (written == null && binding in into) continue
                    // The same key twice in one action: once is enough.
                    if (into[binding] == action) continue
                    into[binding]?.let { other ->
                        throw IllegalArgumentException(
                            "$FILE: $name is bound to both ${other.key} (as ${names[action.drive to binding]}) and ${action.key}",
                        )
                    }
                    into[binding] = action
                    names[action.drive to binding] = name
                    bound += name
                }
            }
            val keyNames = LinkedHashMap<ControlAction, List<String>>()
            for (action in ControlAction.entries) keyNames[action] = boundNames[action].orEmpty()
            // A fixed key the file leaves out comes first.
            for (fixed in FIXED) {
                if (bindings.putIfAbsent(fixed.binding, fixed.action) == null) {
                    keyNames[fixed.action] = listOf(fixed.name) + keyNames[fixed.action].orEmpty()
                }
            }
            return ControlsConfig(
                bindings,
                driveBindings,
                repeatEvery = positive(settings, REPEAT, 3),
                zoomRepeatEvery = settings.getProperty(ZOOM_REPEAT)?.trim()?.ifEmpty { null }?.let { raw ->
                    raw.toIntOrNull()?.takeIf { it >= 0 }
                        ?: throw IllegalArgumentException("$FILE: $ZOOM_REPEAT must be a whole number of zero or more, not $raw")
                } ?: 10,
                wheel = when (val wheel = settings.getProperty(WHEEL)?.trim()?.lowercase() ?: "knob") {
                    "knob" -> WheelAction.KNOB
                    "none" -> WheelAction.NONE
                    else -> throw IllegalArgumentException("$FILE: $WHEEL must be knob or none, not $wheel")
                },
                wheelInvert = flag(settings, INVERT),
                notchesPerStep = positive(settings, NOTCHES, 1),
                keyNames = keyNames,
                globalEnabled = flag(settings, GLOBAL),
                globalJoysticks = flag(settings, GLOBAL_JOYSTICKS),
                joystickRepeatDelay = positive(settings, JOY_DELAY, 500),
                joystickRepeatRate = positive(settings, JOY_RATE, 30),
                ignored = ignored,
                profile = profile,
                fromGame = fromGame,
                screenLock = flag(settings, SCREEN_LOCK, default = true),
            )
        }

        private fun flag(settings: Properties, key: String, default: Boolean = false): Boolean =
            when (val raw = settings.getProperty(key)?.trim()?.lowercase() ?: "$default") {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("$FILE: $key must be true or false, not $raw")
            }

        private fun positive(settings: Properties, key: String, default: Int): Int {
            val raw = settings.getProperty(key)?.trim()?.ifEmpty { null } ?: return default
            val value = raw.toIntOrNull()
            require(value != null && value > 0) { "$FILE: $key must be a positive whole number, not $raw" }
            return value
        }
    }
}
