package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput

/** A global key's release must not release a button held by another input source. Used on the HID sender. */
class KnobOwners {
    private val pressed = LinkedHashMap<String, KnobInput>()
    fun clear() = pressed.clear()
    fun apply(owner: String, control: Control.Knob): List<Control.Knob> {
        if (control.again) {
            // The owner's hold let go and taken again; anyone else's stays held throughout.
            val others = merge(pressed.filterKeys { it != owner }.values)
            pressed[owner] = control.input
            return listOf(Control.Knob(others, false), Control.Knob(merge(pressed.values), false))
        }
        if (!control.momentary) {
            if (control.input == KnobInput()) pressed.remove(owner) else pressed[owner] = control.input
            return listOf(Control.Knob(merge(pressed.values), false))
        }
        val rest = merge(pressed.values)
        return listOf(Control.Knob(merge(pressed.values + control.input), false), Control.Knob(rest, false))
    }
    private fun merge(states: Collection<KnobInput>) = KnobInput(
        select = states.any { it.select }, home = states.any { it.home }, back = states.any { it.back },
        x = states.sumOf { it.x }.coerceIn(-127, 127), y = states.sumOf { it.y }.coerceIn(-127, 127),
        wheel = states.sumOf { it.wheel },
    )
}
