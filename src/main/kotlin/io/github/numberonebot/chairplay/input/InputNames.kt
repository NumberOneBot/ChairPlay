package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*

/** What a control can be bound to: a key, a gamepad button or axis, or a button, hat or axis of any other joystick (a wheel). */
sealed interface InputBinding

/** A GLFW key code with the Shift, Ctrl and Alt bits that must be held. */
data class KeyBinding(val key: Int, val mods: Int) : InputBinding

/** A [GLFW_GAMEPAD_BUTTON_A]-style button of a device GLFW maps as a gamepad. */
data class PadButton(val button: Int) : InputBinding

/** A gamepad axis; [sign] 1 or -1 is one direction, 0 the whole axis (analog both ways). */
data class PadAxis(val axis: Int, val sign: Int) : InputBinding

/** A gamepad stick whole, both its axes as one input, for a game's cockpit cursor (owner, 2026-12-12): [side] LEFT or RIGHT. */
data class PadStick(val side: Int) : InputBinding {
    companion object {
        const val LEFT = 0
        const val RIGHT = 1
    }
}

data class JoyButton(val guid: String, val button: Int) : InputBinding

/** [direction] is a GLFW_HAT_UP, RIGHT, DOWN or LEFT. */
data class JoyHat(val guid: String, val hat: Int, val direction: Int) : InputBinding

/** An axis of an unmapped joystick; [rest] (-1, 0 or 1) is where it sits untouched, as a pedal rests at -1. */
data class JoyAxis(val guid: String, val axis: Int, val sign: Int, val rest: Float) : InputBinding

/**
 * A mouse button but the left one, which touches (owner, 2026-12-12): [button] a GLFW_MOUSE_BUTTON_. In a ChairPlay
 * window it comes in as a key whose code is [key], past every keyboard key's, so it is held and repeated as keys are.
 */
data class MouseButton(val button: Int) : InputBinding {
    companion object {
        private const val BASE = 0x10000
        /** Windows reports these and no more; buttons past them come through a mouse's own software, as keys. */
        val BUTTONS = listOf(GLFW_MOUSE_BUTTON_RIGHT, GLFW_MOUSE_BUTTON_MIDDLE, GLFW_MOUSE_BUTTON_4, GLFW_MOUSE_BUTTON_5)
        fun key(button: Int) = BASE + button
        /** The button a window's key code [key] stands for; null for a keyboard key. */
        fun of(key: Int): MouseButton? = (key - BASE).takeIf { key >= BASE && it in BUTTONS }?.let(::MouseButton)
    }
}

/** Parses and writes the names the settings file uses for [InputBinding]s. */
object InputNames {
    /** Windows' names for XBUTTON1 and XBUTTON2 (owner, 2026-12-12). */
    private val MOUSE_BUTTONS = listOf(
        "Right" to GLFW_MOUSE_BUTTON_RIGHT, "Middle" to GLFW_MOUSE_BUTTON_MIDDLE,
        "Back" to GLFW_MOUSE_BUTTON_4, "Forward" to GLFW_MOUSE_BUTTON_5,
    )
    private val PAD_BUTTONS = listOf(
        "A" to GLFW_GAMEPAD_BUTTON_A, "B" to GLFW_GAMEPAD_BUTTON_B, "X" to GLFW_GAMEPAD_BUTTON_X, "Y" to GLFW_GAMEPAD_BUTTON_Y,
        "LB" to GLFW_GAMEPAD_BUTTON_LEFT_BUMPER, "RB" to GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER,
        "Back" to GLFW_GAMEPAD_BUTTON_BACK, "Start" to GLFW_GAMEPAD_BUTTON_START,
        "LS" to GLFW_GAMEPAD_BUTTON_LEFT_THUMB, "RS" to GLFW_GAMEPAD_BUTTON_RIGHT_THUMB,
        "Up" to GLFW_GAMEPAD_BUTTON_DPAD_UP, "Right" to GLFW_GAMEPAD_BUTTON_DPAD_RIGHT,
        "Down" to GLFW_GAMEPAD_BUTTON_DPAD_DOWN, "Left" to GLFW_GAMEPAD_BUTTON_DPAD_LEFT,
    )
    private val PAD_AXES = listOf(
        "LeftX" to GLFW_GAMEPAD_AXIS_LEFT_X, "LeftY" to GLFW_GAMEPAD_AXIS_LEFT_Y,
        "RightX" to GLFW_GAMEPAD_AXIS_RIGHT_X, "RightY" to GLFW_GAMEPAD_AXIS_RIGHT_Y,
    )
    private val TRIGGERS = listOf("LT" to GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, "RT" to GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER)
    private val HATS = listOf("Up" to GLFW_HAT_UP, "Right" to GLFW_HAT_RIGHT, "Down" to GLFW_HAT_DOWN, "Left" to GLFW_HAT_LEFT)

    private fun <T> List<Pair<String, T>>.find(word: String) = firstOrNull { it.first.equals(word, ignoreCase = true) }?.second
    private fun <T> List<Pair<String, T>>.word(value: T) = first { it.second == value }.first

    fun parse(name: String): InputBinding? {
        val words = name.trim().split(Regex("\\s+"))
        return when (words[0].lowercase()) {
            "pad" -> if (words.size == 2) parsePad(words[1]) else null
            "mouse" -> if (words.size == 2) MOUSE_BUTTONS.find(words[1])?.let(::MouseButton) else null
            "joy" -> parseJoy(words)
            else -> parseBinding(name)
        }
    }

    private val MODIFIERS = mapOf("shift" to GLFW_MOD_SHIFT, "ctrl" to GLFW_MOD_CONTROL, "alt" to GLFW_MOD_ALT)
    internal const val MOD_MASK = GLFW_MOD_SHIFT or GLFW_MOD_CONTROL or GLFW_MOD_ALT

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
            "kp_subtract" to GLFW_KEY_KP_SUBTRACT, "kp_add" to GLFW_KEY_KP_ADD, "kp_enter" to GLFW_KEY_KP_ENTER,
            "kp_equal" to GLFW_KEY_KP_EQUAL,
            "mediaprevious" to MediaKeys.PREVIOUS, "mediaplaypause" to MediaKeys.PLAY_PAUSE, "medianext" to MediaKeys.NEXT,
        ))
    }

    private val STICKS = listOf("LeftStick" to PadStick.LEFT, "RightStick" to PadStick.RIGHT)

    private fun parsePad(word: String): InputBinding? {
        PAD_BUTTONS.find(word)?.let { return PadButton(it) }
        STICKS.find(word)?.let { return PadStick(it) }
        TRIGGERS.find(word)?.let { return PadAxis(it, 1) }
        val sign = when (word.last()) { '+' -> 1; '-' -> -1; else -> 0 }
        return PAD_AXES.find(if (sign == 0) word else word.dropLast(1))?.let { PadAxis(it, sign) }
    }

    private fun parseJoy(words: List<String>): InputBinding? {
        if (words.size < 4) return null
        val guid = words[1]
        val kind = words[2].lowercase()
        val axisText = words[3]
        val sign = when (axisText.last()) { '+' -> 1; '-' -> -1; else -> 0 }
        val index = (if (kind == "axis" && sign != 0) axisText.dropLast(1) else axisText).toIntOrNull()?.takeIf { it >= 0 } ?: return null
        return when {
            kind == "button" && words.size == 4 -> JoyButton(guid, index)
            kind == "hat" && words.size == 5 -> HATS.find(words[4])?.let { JoyHat(guid, index, it) }
            kind == "axis" && words.size == 6 && words[4].equals("rest", true) -> {
                val rest = words[5].toIntOrNull()?.takeIf { it in -1..1 } ?: return null
                JoyAxis(guid, index, sign, rest.toFloat())
            }
            else -> null
        }
    }

    /** A key is written as its code ("Ctrl+#294"), which [parse] reads back; the file's own key names are not kept. */
    fun name(binding: InputBinding): String = when (binding) {
        is KeyBinding -> listOf(GLFW_MOD_CONTROL to "Ctrl", GLFW_MOD_ALT to "Alt", GLFW_MOD_SHIFT to "Shift")
            .filter { binding.mods and it.first != 0 }.joinToString("") { it.second + "+" } + "#" + binding.key
        is MouseButton -> "Mouse " + MOUSE_BUTTONS.word(binding.button)
        is PadButton -> "Pad " + PAD_BUTTONS.word(binding.button)
        is PadStick -> "Pad " + STICKS.word(binding.side)
        is PadAxis -> "Pad " + when {
            binding.axis == GLFW_GAMEPAD_AXIS_LEFT_TRIGGER || binding.axis == GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER -> TRIGGERS.word(binding.axis)
            else -> PAD_AXES.word(binding.axis) + signText(binding.sign)
        }
        is JoyButton -> "Joy ${binding.guid} Button ${binding.button}"
        is JoyHat -> "Joy ${binding.guid} Hat ${binding.hat} ${HATS.word(binding.direction)}"
        is JoyAxis -> "Joy ${binding.guid} Axis ${binding.axis}${signText(binding.sign)} rest ${binding.rest.toInt()}"
    }

    private fun signText(sign: Int) = when (sign) { 1 -> "+"; -1 -> "-"; else -> "" }
}

/** How far an axis has moved from [rest] toward the end in [sign]'s direction, 0..1; for sign 0 the value itself (-1..1). */
fun axisProgress(value: Float, rest: Float, sign: Int): Float = when (sign) {
    0 -> value
    else -> {
        val toEnd = if (sign > 0) 1f - rest else -1f - rest
        if (toEnd == 0f) 0f else ((value - rest) / toEnd).coerceIn(0f, 1f)
    }
}

/** Turns an axis's progress into presses: down past 0.5, up below 0.4, so a hovering value does not flicker. */
class AxisButton {
    private var down = false

    /** `true` when the press starts, `false` when it ends, `null` when nothing changes. */
    fun update(progress: Float): Boolean? = when {
        !down && progress > 0.5f -> true.also { down = true }
        down && progress < 0.4f -> false.also { down = false }
        else -> null
    }
}
