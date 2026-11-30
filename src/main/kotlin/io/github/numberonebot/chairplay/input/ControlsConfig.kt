package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*
import java.io.StringReader
import java.nio.file.Path
import java.util.Properties
import io.github.numberonebot.chairplay.config.renderConfig

/**
 * Everything a key can be bound to, with the setting that names its keys and the keys it has by default. An action the
 * file leaves out gives up a default key the file binds to another action: the user's line always wins (owner,
 * 2026-11-29). One that is not [global] acts only in ChairPlay's windows, never as a global shortcut.
 */
enum class ControlAction(val key: String, val defaults: String, val description: String, val global: Boolean = true) {
    KNOB_LEFT("key.knob.left", "Left", "tilt the knob left: focus moves left"),
    KNOB_RIGHT("key.knob.right", "Right", "tilt the knob right"),
    KNOB_UP("key.knob.up", "Up", "tilt the knob up"),
    KNOB_DOWN("key.knob.down", "Down", "tilt the knob down"),
    KNOB_NEXT("key.knob.next", "Tab", "turn the knob one step forward"),
    KNOB_PREVIOUS("key.knob.previous", "Shift+Tab", "turn the knob one step back"),
    SELECT("key.select", "Enter, Space", "knob select"),
    BACK("key.back", "Escape, Backspace", "back"),
    HOME("key.home", "Home", "CarPlay home screen"),
    MEDIA_PREVIOUS("key.media.previous", "MediaPrevious, F7", "previous track"),
    MEDIA_PLAY_PAUSE("key.media.playpause", "MediaPlayPause, F8", "play or pause"),
    MEDIA_NEXT("key.media.next", "MediaNext, F9", "next track"),
    CALL_ANSWER("key.call.answer", "F3", "answer a call"),
    CALL_END("key.call.end", "F4", "end a call"),
    SIRI("key.siri", "S", "Siri"),
    // Not global: F1 in a game is the game's own help (owner, 2026-11-29).
    SETTINGS("key.settings", "F1", "open the settings", global = false),
    RECONNECT("key.reconnect", "Ctrl+R", "end the CarPlay session gracefully and connect again"),
    SCREENSHOT("key.screenshot", "F12", "save the CarPlay screen as a PNG in the screenshots folder"),
    FULLSCREEN("key.fullscreen", "F", "toggle the focused CarPlay or AltScreen window's full screen mode"),
    ALTSCREEN_CONTENT("key.altscreen.content", "F11", "switch the AltScreen between the HUD and the map view picked last"),
    ALTSCREEN_ZOOM_IN("key.altscreen.zoom.in", "Equal, Shift+Equal, KP_Add", "zoom the AltScreen map in"),
    ALTSCREEN_ZOOM_OUT("key.altscreen.zoom.out", "Minus, KP_Subtract", "zoom the AltScreen map out"),
    ALTSCREEN_CARDS("key.altscreen.cards", "Shift+F11", "move the AltScreen's ETA and turn card: auto, left, right, top"),
    VOLUME_UP("key.volume.up", "Ctrl+Up", "turn ChairPlay's own volume up (Windows' volume stays)"),
    VOLUME_DOWN("key.volume.down", "Ctrl+Down", "turn ChairPlay's own volume down"),
    VOLUME_MUTE("key.volume.mute", "Ctrl+M", "mute or unmute ChairPlay"),
    DRIVE(
        "key.drive", "F10", "drive the GPS car: the arrow keys then work the pedals and steer instead of moving through CarPlay, until pressed again",
    ),
    GAUGES("key.gauges", "Shift+F10", "switch the GPS car's gauges between large and small, and save it"),
}

/** A GLFW key code with the Shift, Ctrl and Alt bits that must be held. */
data class KeyBinding(val key: Int, val mods: Int) : InputBinding

enum class WheelAction { KNOB, NONE }

/**
 * Key bindings and mouse-wheel flags from `input.properties` in the app folder, written with the defaults
 * and their documentation on the first start. A setting left out keeps its default; an empty one turns the
 * action off. Mistakes stop the start with the setting named, so a typo never silently loses a control.
 */
class ControlsConfig(
    val bindings: Map<KeyBinding, ControlAction>,
    val repeatEvery: Int = 3,
    /** A held AltScreen zoom key steps on every N-th repeat; 0 steps once a press. */
    val zoomRepeatEvery: Int = 10,
    val wheel: WheelAction = WheelAction.KNOB,
    val wheelInvert: Boolean = false,
    val notchesPerStep: Int = 1,
    /** Each action's keys as the file names them, in its order. */
    private val keyNames: Map<ControlAction, List<String>> = emptyMap(),
    val globalEnabled: Boolean = false,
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
            val known = ControlAction.entries.map { it.key }.toSet() + setOf(REPEAT, ZOOM_REPEAT, WHEEL, INVERT, NOTCHES, GLOBAL)
            settings.stringPropertyNames().firstOrNull { it !in known }?.let {
                throw IllegalArgumentException("$FILE: unknown setting $it")
            }
            val bindings = LinkedHashMap<KeyBinding, ControlAction>()
            val names = HashMap<KeyBinding, String>()
            val boundNames = HashMap<ControlAction, MutableList<String>>()
            // The file's own keys first: a default of an action newer than the file, given to another there, stays there.
            for (action in ControlAction.entries.sortedBy { settings.getProperty(it.key) == null }) {
                val written = settings.getProperty(action.key)
                val value = written ?: action.defaults
                val keys = value.split(',').map(String::trim).filter(String::isNotEmpty)
                val bound = boundNames.getOrPut(action) { mutableListOf() }
                for (text in keys) {
                    val name = bindingName(text)
                    val binding = parseBinding(name) ?: throw IllegalArgumentException(
                        "$FILE: ${action.key} = $value: \"$text\" is not a key; use a name such as F5, Ctrl+S or #290",
                    )
                    FIXED.firstOrNull { it.binding == binding && it.action != action }?.let { fixed ->
                        throw IllegalArgumentException("$FILE: ${action.key} = $value: ${fixed.reason}; take $text out of ${action.key}")
                    }
                    // The file's own lines came first: a default key one of them took stays theirs.
                    if (written == null && binding in bindings) continue
                    // The same key twice in one action, as an older file's "Enter, KP_Enter": once is enough.
                    if (bindings[binding] == action) continue
                    bindings[binding]?.let { other ->
                        throw IllegalArgumentException("$FILE: $name is bound to both ${other.key} (as ${names[binding]}) and ${action.key}")
                    }
                    bindings[binding] = action
                    names[binding] = name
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
                globalEnabled = when (val raw = settings.getProperty(GLOBAL)?.trim()?.lowercase() ?: "false") {
                    "true" -> true
                    "false" -> false
                    else -> throw IllegalArgumentException("$FILE: $GLOBAL must be true or false, not $raw")
                },
            )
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
