package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.phone.Dock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteOrder

class TelemetryCarTest : TelemetryRecordFixture() {
    // The controls (bit 9): the buttons held at 112, the knob's, the zoom's and the volume's steps at 116, 120 and 124.
    @Test
    fun `telemetry gives the controls with flag bit 9`() {
        fun controls(flags: Int) = telemetry(flags, position = false).also {
            it.putInt(112, 0x2010); it.putInt(116, 3); it.putInt(120, -1); it.putInt(124, 2)
        }
        assertEquals(GameControls(0x2010, 3, -1, 2), TelemetryRecord.parse(controls(CONTROLS))!!.controls)
        assertNull(TelemetryRecord.parse(controls(0))!!.controls)
    }

    // The car's display (bit 10): its picture's size at 128 and 132, its width in millimetres at 136; a size no setting
    // could hold (odd, or not above 0) gives none.
    @Test
    fun `telemetry gives the car's display with flag bit 10`() {
        fun display(flags: Int, width: Int = 800, height: Int = 480, mm: Int = 180) = telemetry(flags).also {
            it.putInt(128, width); it.putInt(132, height); it.putInt(136, mm)
        }
        assertEquals(CarDisplay(800, 480, 180), TelemetryRecord.parse(display(DISPLAY))!!.display)
        assertNull(TelemetryRecord.parse(display(0))!!.display)
        for (bad in listOf(display(DISPLAY, width = 801), display(DISPLAY, height = 0), display(DISPLAY, mm = -5))) {
            assertNull(TelemetryRecord.parse(bad)!!.display)
        }
    }

    // Its options at 140, read only in a record of 144 bytes or more: bit 0 right-hand drive, bits 1-2 the dock (0 auto,
    // 1 driver, 2 bottom); dock 3 gives no display. A record of 140 bytes leaves both to ChairPlay's settings.
    @Test
    fun `telemetry gives the car's driving side and dock in a record of 144 bytes`() {
        fun display(size: Int, options: Int) = telemetry(DISPLAY).also {
            it.putShort(6, size.toShort()); it.putInt(128, 800); it.putInt(132, 480); it.putInt(136, 180); it.putInt(140, options)
        }
        fun parsed(size: Int, options: Int) = TelemetryRecord.parse(display(size, options))!!.display
        assertEquals(CarDisplay(800, 480, 180, rightHandDrive = true, dock = Dock.BOTTOM), parsed(144, 0b101))
        assertEquals(CarDisplay(800, 480, 180, rightHandDrive = false, dock = Dock.DRIVER), parsed(144, 0b010))
        assertEquals(CarDisplay(800, 480, 180, rightHandDrive = false, dock = Dock.AUTO), parsed(144, 0))
        assertEquals(CarDisplay(800, 480, 180), parsed(140, 0b101))
        assertNull(parsed(144, 0b110))
    }

    // Bit 3 of the options asks for CarPlay's rounded corners; without it the record says nothing of the corners.
    @Test
    fun `telemetry gives the car's rounded corners with option bit 3, and no word on them without it`() {
        fun parsed(options: Int) = TelemetryRecord.parse(telemetry(DISPLAY).also {
            it.putShort(6, 144); it.putInt(128, 800); it.putInt(132, 480); it.putInt(136, 180); it.putInt(140, options)
        })!!.display!!
        assertEquals(true, parsed(0b1010).roundedCorners)
        assertEquals(Dock.DRIVER, parsed(0b1010).dock)
        assertNull(parsed(0b0010).roundedCorners)
    }

    // The car's look (bit 11): dark with bit 12, light without; bit 12 alone gives none.
    @Test
    fun `telemetry gives the car's theme with flag bit 11`() {
        fun dark(flags: Int) = TelemetryRecord.parse(telemetry(flags))!!.dark
        assertEquals(true, dark(THEME or DARK))
        assertEquals(false, dark(THEME))
        assertNull(dark(DARK))
        assertNull(dark(0))
    }

    // A touch (bit 13): x and y at 144 and 148 in fractions of the picture, the finger down at 152; read only in a record
    // of 156 bytes or more. A place off the picture or not a number gives no touch, the rest of the record standing.
    @Test
    fun `telemetry gives a touch with flag bit 13 in a record of 156 bytes`() {
        fun touch(size: Int = 156, x: Float = 0.25f, y: Float = 0.75f, down: Int = 1, flags: Int = TOUCH) =
            TelemetryRecord.parse(telemetry(flags or CONTROLS).also {
                it.putShort(6, size.toShort()); it.putInt(112, 16)
                it.putFloat(144, x); it.putFloat(148, y); it.putInt(152, down)
            })!!
        assertEquals(GameTouch(0.25, 0.75, true), touch().touch)
        assertEquals(GameTouch(0.25, 0.75, false), touch(down = 0).touch)
        assertNull(touch(size = 144).touch)
        assertNull(touch(flags = 0).touch)
        for (bad in listOf(touch(x = 1.5f), touch(y = -0.1f), touch(x = Float.NaN), touch(y = Float.POSITIVE_INFINITY))) {
            assertNull(bad.touch)
            assertEquals(16, bad.controls!!.buttons)
        }
    }

    // An input profile (bit 15): its name at 156, up to 16 bytes, read only in a record of 172 bytes or more; the
    // app holds it while it sends it (owner, 2026-12-11).
    @Test
    fun `telemetry names an input profile with flag bit 15 in a record of 172 bytes`() {
        fun profile(size: Int = 172, flags: Int = PROFILE) = TelemetryRecord.parse(telemetry(flags).also {
            it.putShort(6, size.toShort())
            BridgeLayout.writeText(it, 156, 16, "ETS2")
        })!!.profile
        assertEquals("ETS2", profile())
        assertNull(profile(size = 156))
        assertNull(profile(flags = 0))
        val named = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, profile = "My wheel")
        assertEquals(named, TelemetryRecord.parse(buffer().also { TelemetryRecord.write(named, it) }))
    }

    // The game screens' brightness to take (owner, 2026-12-12): its percent at 192 and its sequence at 196, in a record of
    // 200 bytes or more; 0 or one past 50..100 is none.
    @Test
    fun `telemetry gives the brightness to take with its sequence in a record of 200 bytes`() {
        fun brightness(size: Int = 200, percent: Int = 80) = TelemetryRecord.parse(telemetry(0).also {
            it.putShort(6, size.toShort())
            it.putInt(192, percent)
            it.putInt(196, 7)
        })!!.brightness
        assertEquals(GameBrightnessSet(80, 7), brightness())
        assertNull(brightness(size = 192))
        assertNull(brightness(percent = 0))
        assertEquals(GameBrightnessSet(20, 7), brightness(percent = 20))  // ChairPlay raises it to its minimum
        assertNull(brightness(percent = 120))
        val set = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, brightness = GameBrightnessSet(65, 3))
        assertEquals(set, TelemetryRecord.parse(buffer().also { TelemetryRecord.write(set, it) }))
    }

    // A profile held over the first (a cockpit cursor's over a game's, owner 2026-12-12): its name at 176, read with bit
    // 15 in a record of 192 bytes or more.
    @Test
    fun `telemetry names a profile held over the first in a record of 192 bytes`() {
        fun over(size: Int = 192) = TelemetryRecord.parse(telemetry(PROFILE).also {
            it.putShort(6, size.toShort())
            BridgeLayout.writeText(it, 156, 16, "ETS2")
            BridgeLayout.writeText(it, 176, 16, "ETS2 Cursor")
        })!!.profileOver
        assertEquals("ETS2 Cursor", over())
        assertNull(over(size = 176))
        val both = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, profile = "ETS2", profileOver = "ETS2 Cursor")
        assertEquals(both, TelemetryRecord.parse(buffer().also { TelemetryRecord.write(both, it) }))
    }

    // A mouse wheel over CarPlay (Bridge's preview, the cockpit cursor): its notches at 172, read in a record of 176 bytes
    // or more, so ChairPlay turns them by its own wheel settings (owner, 2026-12-12).
    @Test
    fun `telemetry gives a mouse wheel's notches with the controls in a record of 176 bytes`() {
        fun notches(size: Int) = TelemetryRecord.parse(telemetry(CONTROLS).also {
            it.putShort(6, size.toShort())
            it.putInt(172, -4)
        })!!.controls!!.wheelNotches
        assertEquals(-4, notches(176))
        assertEquals(0, notches(172))
    }

    @Test
    fun `write then parse gives a record of controls alone back`() {
        val r = TelemetryRecord(
            4, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, controls = GameControls(1, -7, 2, 0, wheelNotches = 3),
            display = CarDisplay(1280, 720, 300, rightHandDrive = true, dock = Dock.DRIVER), dark = true,
            touch = GameTouch(0.5, 0.25, true),
        )
        val b = buffer()
        TelemetryRecord.write(r, b)
        assertEquals(r, TelemetryRecord.parse(b))
        assertEquals(CONTROLS or DISPLAY or THEME or DARK or TOUCH, b.order(ByteOrder.LITTLE_ENDIAN).getInt(16))
        TelemetryRecord.write(r.copy(dark = false), b)
        assertEquals(false, TelemetryRecord.parse(b)!!.dark)
    }
}
