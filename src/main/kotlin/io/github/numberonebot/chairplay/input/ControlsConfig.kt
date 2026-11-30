package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*
import java.io.StringReader
import java.nio.file.Path
import java.util.Properties
import io.github.numberonebot.chairplay.config.renderConfig

/** A GLFW key code with the Shift, Ctrl and Alt bits that must be held. */
data class KeyBinding(val key: Int, val mods: Int) : InputBinding

enum class WheelAction { KNOB, NONE }

/**
 * Key bindings and mouse-wheel flags from `input.properties` in the app folder, written with the defaults
 * and their documentation on the first start. A setting left out keeps its default; an empty one turns the
 * action off. Mistakes stop the start with the setting named, so a typo never silently loses a control.
 */
class ControlsConfig(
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
    /** A held gamepad or wheel input repeats after this many ms, this many times a second; the keyboard repeats as Windows says. */
    val joystickRepeatDelay: Int = 500,
    val joystickRepeatRate: Int = 30,
) {
    /**
     * The first key bound to [action], as the file names it ("Escape", "Ctrl+Up"), for a button's label; null for none.
     * The keyboard's track keys name no button: F9 does, after Next track.
     */
    fun firstKey(action: ControlAction): String? = keyNames[action]?.firstOrNull { it.lowercase() !in UNLABELLED }

    /** Every key bound to [action], as the file names them, in its order; the fixed one first when the file lacks it. */
    fun keys(action: ControlAction): List<String> = keyNames[action].orEmpty()

    /** The keys [action] has whatever the file says: Escape for Back, Enter for Select. */
    fun fixedKeys(action: ControlAction): List<String> = FIXED.filter { it.action == action }.map { it.name }

    /** Whether [key] with [mods] may act while another app has the focus: not a pinned key, nor one bound to an action that is not global. */
    fun globalKey(key: Int, mods: Int): Boolean =
        key !in PINNED_KEYS && bindings[KeyBinding(key, mods and MOD_MASK)]?.global != false

    fun summary(): String =
        "controls: ${bindings.values.toSet().size} actions, wheel=${if (wheel == WheelAction.NONE) "none" else "knob"}"

    companion object {
        /** The bindings' file; an older controls.properties is not read (owner, 2026-11-30). */
        const val FILE = "input.properties"
        internal const val REMEDY = "delete it to get the default keys back"

        internal const val REPEAT = "key.repeat.every"
        internal const val ZOOM_REPEAT = "key.zoom.repeat.every"
        internal const val WHEEL = "wheel.action"
        internal const val INVERT = "wheel.invert"
        internal const val NOTCHES = "wheel.notches.per.step"
        internal const val GLOBAL = "global.enabled"
        const val GLOBAL_JOYSTICKS = "global.joysticks"
        internal const val JOY_DELAY = "joystick.repeat.delay"
        internal const val JOY_RATE = "joystick.repeat.rate"
        private val MODIFIERS = mapOf("shift" to GLFW_MOD_SHIFT, "ctrl" to GLFW_MOD_CONTROL, "alt" to GLFW_MOD_ALT)
        internal const val MOD_MASK = GLFW_MOD_SHIFT or GLFW_MOD_CONTROL or GLFW_MOD_ALT

        /**
         * A key an action always has, so the app never loses its way back or its select, and the keyboard's track keys
         * always do what they say. One the file leaves out comes first. A [label] one names its button in the controls
         * window; a track key does not, as its button says what it does already: the next key does (owner, 2026-11-13).
         */
        private class Fixed(
            val binding: KeyBinding, val action: ControlAction, val name: String, val reason: String, val label: Boolean = true,
        )

        private val FIXED = listOf(
            Fixed(KeyBinding(GLFW_KEY_ESCAPE, 0), ControlAction.BACK, "Escape", "Escape always goes back"),
            Fixed(KeyBinding(GLFW_KEY_ENTER, 0), ControlAction.SELECT, "Enter", "Enter always selects"),
            Fixed(KeyBinding(MediaKeys.PREVIOUS, 0), ControlAction.MEDIA_PREVIOUS, "MediaPrevious", "the Previous track key always goes back a track", label = false),
            Fixed(KeyBinding(MediaKeys.PLAY_PAUSE, 0), ControlAction.MEDIA_PLAY_PAUSE, "MediaPlayPause", "the Play/Pause key always plays or pauses", label = false),
            Fixed(KeyBinding(MediaKeys.NEXT, 0), ControlAction.MEDIA_NEXT, "MediaNext", "the Next track key always skips a track", label = false),
        )

        /** The fixed keys that name no button. */
        private val UNLABELLED = FIXED.filterNot { it.label }.map { it.name.lowercase() }.toSet()

        /** The pinned keys, with any modifiers: they act only in ChairPlay's windows, never as global shortcuts. */
        val PINNED_KEYS: Set<Int> = FIXED.map { it.binding.key }.toSet()

        /** Where keys come in: Num Enter is Enter, as Windows has it, pinned and never global (owner, 2026-11-29). */
        fun bindingKey(key: Int): Int = if (key == GLFW_KEY_KP_ENTER) GLFW_KEY_ENTER else key

        /** A key's name as the bindings keep it: KP_Enter, with or without modifiers, is Enter. */
        private fun bindingName(name: String) = name.replace(KP_ENTER_NAME, "Enter")
        private val KP_ENTER_NAME = Regex("(?i)kp_enter$")

        // Lazy: parse needs KEY_NAMES, which is initialised below.
        val DEFAULT: ControlsConfig by lazy { parse(Properties()) }

        /** Reads [FILE] in [dir], writing it first when it is missing or stale (a default written plainly, an old description). */
        fun load(dir: Path): ControlsConfig = parse(renderConfig(dir.resolve(FILE), CONTROLS_TEMPLATE, REMEDY))

        /** [FILE]'s [text] as the start reads it; a mistake throws with the setting named. */
        internal fun parse(text: String): ControlsConfig = parse(Properties().apply { load(StringReader(text)) })

        private fun parse(settings: Properties): ControlsConfig {
            val known = ControlAction.entries.map { it.key }.toSet() + setOf(REPEAT, ZOOM_REPEAT, WHEEL, INVERT, NOTCHES, GLOBAL, GLOBAL_JOYSTICKS, JOY_DELAY, JOY_RATE)
            settings.stringPropertyNames().firstOrNull { it !in known }?.let {
                throw IllegalArgumentException("$FILE: unknown setting $it")
            }
            val bindings = LinkedHashMap<InputBinding, ControlAction>()
            val driveBindings = LinkedHashMap<InputBinding, ControlAction>()
            val names = HashMap<Pair<Boolean, InputBinding>, String>()
            val boundNames = HashMap<ControlAction, MutableList<String>>()
            // The file's own keys first: a default of an action newer than the file, given to another there, stays there.
            for (action in ControlAction.entries.sortedBy { settings.getProperty(it.key) == null }) {
                val written = settings.getProperty(action.key)
                val value = written ?: action.defaults
                val keys = value.split(',').map(String::trim).filter(String::isNotEmpty)
                val bound = boundNames.getOrPut(action) { mutableListOf() }
                val into = if (action.drive) driveBindings else bindings
                for (text in keys) {
                    val name = bindingName(text)
                    val binding = InputNames.parse(name) ?: throw IllegalArgumentException(
                        "$FILE: ${action.key} = $value: \"$text\" is not an input; use a name such as F5, Ctrl+S, #290 or Pad A",
                    )
                    val axis = binding is PadAxis || binding is JoyAxis
                    val whole = (binding as? PadAxis)?.sign == 0 || (binding as? JoyAxis)?.sign == 0
                    if (action.analog && !axis || whole && !action.analog) throw IllegalArgumentException(
                        "$FILE: ${action.key} = $value: $text " +
                            if (action.analog) "is not an axis; ${action.key} takes only an axis" else "is a whole axis; only an analog action takes one",
                    )
                    FIXED.firstOrNull { it.binding == binding && it.action != action }?.let { fixed ->
                        throw IllegalArgumentException("$FILE: ${action.key} = $value: ${fixed.reason}; take $text out of ${action.key}")
                    }
                    // The file's own lines came first: a default key one of them took stays theirs.
                    if (written == null && binding in into) continue
                    // The same key twice in one action, as an older file's "Enter, KP_Enter": once is enough.
                    if (into[binding] == action) continue
                    into[binding]?.let { other ->
                        throw IllegalArgumentException("$FILE: $name is bound to both ${other.key} (as ${names[action.drive to binding]}) and ${action.key}")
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
                wheelInvert = when (val invert = settings.getProperty(INVERT)?.trim()?.lowercase() ?: "false") {
                    "true" -> true
                    "false" -> false
                    else -> throw IllegalArgumentException("$FILE: $INVERT must be true or false, not $invert")
                },
                notchesPerStep = positive(settings, NOTCHES, 1),
                keyNames = keyNames,
                globalEnabled = flag(settings, GLOBAL),
                globalJoysticks = flag(settings, GLOBAL_JOYSTICKS),
                joystickRepeatDelay = positive(settings, JOY_DELAY, 500),
                joystickRepeatRate = positive(settings, JOY_RATE, 30),
            )
        }

        private fun flag(settings: Properties, key: String): Boolean = when (val raw = settings.getProperty(key)?.trim()?.lowercase() ?: "false") {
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

        /** "Ctrl+Shift+F5", "kp_enter" or "#290" (a raw GLFW key code); null when it names no key. */
        internal fun parseBinding(text: String): KeyBinding? {
            val parts = text.split('+').map(String::trim)
            if (parts.any(String::isEmpty)) return null
            var mods = 0
            for (modifier in parts.dropLast(1)) mods = mods or (MODIFIERS[modifier.lowercase()] ?: return null)
            val keyName = parts.last()
            val key = if (keyName.startsWith("#")) {
                keyName.drop(1).toIntOrNull()?.takeIf { it in 32..GLFW_KEY_LAST }
            } else {
                KEY_NAMES[keyName.lowercase()]
            } ?: return null
            return KeyBinding(key, mods)
        }

        /** Key names as GLFW calls the keys, after their place on a US keyboard, whatever the layout. */
        private val KEY_NAMES: Map<String, Int> = buildMap {
            for (c in 'A'..'Z') put(c.lowercaseChar().toString(), GLFW_KEY_A + (c - 'A'))
            for (d in 0..9) {
                put(d.toString(), GLFW_KEY_0 + d)
                put("kp_$d", GLFW_KEY_KP_0 + d)
            }
            for (n in 1..25) put("f$n", GLFW_KEY_F1 + n - 1)
            putAll(mapOf(
                "space" to GLFW_KEY_SPACE, "apostrophe" to GLFW_KEY_APOSTROPHE, "comma" to GLFW_KEY_COMMA,
                "minus" to GLFW_KEY_MINUS, "period" to GLFW_KEY_PERIOD, "slash" to GLFW_KEY_SLASH,
                "semicolon" to GLFW_KEY_SEMICOLON, "equal" to GLFW_KEY_EQUAL, "leftbracket" to GLFW_KEY_LEFT_BRACKET,
                "backslash" to GLFW_KEY_BACKSLASH, "rightbracket" to GLFW_KEY_RIGHT_BRACKET, "graveaccent" to GLFW_KEY_GRAVE_ACCENT,
                "escape" to GLFW_KEY_ESCAPE, "enter" to GLFW_KEY_ENTER, "tab" to GLFW_KEY_TAB, "backspace" to GLFW_KEY_BACKSPACE,
                "insert" to GLFW_KEY_INSERT, "delete" to GLFW_KEY_DELETE, "right" to GLFW_KEY_RIGHT, "left" to GLFW_KEY_LEFT,
                "down" to GLFW_KEY_DOWN, "up" to GLFW_KEY_UP, "pageup" to GLFW_KEY_PAGE_UP, "pagedown" to GLFW_KEY_PAGE_DOWN,
                "home" to GLFW_KEY_HOME, "end" to GLFW_KEY_END, "capslock" to GLFW_KEY_CAPS_LOCK,
                "scrolllock" to GLFW_KEY_SCROLL_LOCK, "numlock" to GLFW_KEY_NUM_LOCK, "printscreen" to GLFW_KEY_PRINT_SCREEN,
                "pause" to GLFW_KEY_PAUSE, "menu" to GLFW_KEY_MENU,
                "kp_decimal" to GLFW_KEY_KP_DECIMAL, "kp_divide" to GLFW_KEY_KP_DIVIDE, "kp_multiply" to GLFW_KEY_KP_MULTIPLY,
                "kp_subtract" to GLFW_KEY_KP_SUBTRACT, "kp_add" to GLFW_KEY_KP_ADD, "kp_enter" to GLFW_KEY_ENTER,
                "kp_equal" to GLFW_KEY_KP_EQUAL,
                "mediaprevious" to MediaKeys.PREVIOUS, "mediaplaypause" to MediaKeys.PLAY_PAUSE, "medianext" to MediaKeys.NEXT,
            ))
        }
    }
}
