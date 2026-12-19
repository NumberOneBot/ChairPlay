package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.junit.Assert.*
import org.junit.Test

class KnobOwnersTest {
    @Test fun `global release preserves a local hold and wheel steps restore it`() {
        val knobs = KnobOwners()
        val local = Control.Knob(KnobInput(select = true), false)
        knobs.route("local", local)
        knobs.route("global", Control.Knob(KnobInput(back = true), false))
        val released = knobs.route("global", Control.Knob(KnobInput(), false)).single()
        assertTrue(released.input.select)
        assertFalse(released.input.back)
        val wheel = knobs.route("global", Control.Knob(KnobInput(wheel = 1), true))
        assertEquals(1, wheel.first().input.wheel)
        assertTrue(wheel.last().input.select)
        assertEquals(0, wheel.last().input.wheel)
    }
}
