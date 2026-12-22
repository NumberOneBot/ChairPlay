package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.Insets
import io.github.numberonebot.chairplay.phone.SafeArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The display's safe areas in the telemetry record: the shown one, its layouts', and what is drawn outside. */
class TelemetryDisplaySafeTest : TelemetryRecordFixture() {
    private val left = SafeArea(Insets(left = 40, top = 1, right = 240, bottom = 2), Dock.BOTTOM)
    private val right = SafeArea(Insets(left = 136, right = 40), Dock.DRIVER)
    private val display = CarDisplay(1064, 752, 113, rightHandDrive = false, dock = Dock.DRIVER, safe = right.insets,
        drawOutsideSafe = false, safes = listOf(left, right))

    private fun written(display: CarDisplay) = buffer().also {
        TelemetryRecord.write(TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Test", position = false, display = display), it)
    }

    @Test
    fun `the safe areas lie at the documented offsets, and are read back`() {
        val b = written(display)

        fun u16s(at: Int) = List(4) { b.getShort(at + it * 2).toInt() }
        assertEquals(listOf(136, 0, 40, 0), u16s(256))
        assertEquals(2, b.getShort(288).toInt())
        assertEquals(listOf(40, 1, 240, 2), u16s(290))
        assertEquals(listOf(136, 0, 40, 0), u16s(298))
        assertEquals(listOf(4, 2), listOf(b.get(356).toInt(), b.get(357).toInt()))
        assertEquals(2 or 16, b.getInt(140))
        assertEquals(display, TelemetryRecord.parse(b)!!.display)
    }

    @Test
    fun `a safe area that leaves nothing of the picture, the shown one's or a layout's, drops the display`() {
        val wide = Insets(left = 1000, right = 64)
        val high = Insets(top = 752)

        for (bad in listOf(wide, high)) {
            assertNull(TelemetryRecord.parse(written(display.copy(safe = bad)))!!.display)
            assertNull(TelemetryRecord.parse(written(display.copy(safes = listOf(right, SafeArea(bad, Dock.BOTTOM)))))!!.display)
        }
    }

    @Test
    fun `a record shorter than the safe areas gives none, whatever lies there`() {
        val b = written(display).also { it.putShort(6, 256) }

        assertEquals(Insets() to emptyList<SafeArea>(), TelemetryRecord.parse(b)!!.display!!.let { it.safe to it.safes })
    }

    @Test
    fun `a count past the record's four areas reads four`() {
        val b = written(display).also { it.putShort(288, 9) }

        assertEquals(4, TelemetryRecord.parse(b)!!.display!!.safes.size)
    }
}
