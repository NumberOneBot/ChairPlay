package io.github.numberonebot.chairplay.platform.windows

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class WindowsBluetoothTest {
    @Test
    fun `address survives a format and parse round trip`() {
        val address = "AA:BB:CC:00:0E:F1"
        assertEquals(0xAABBCC000EF1L, WindowsBluetooth.parseAddress(address))
        assertEquals(address, WindowsBluetooth.formatAddress(WindowsBluetooth.parseAddress(address)))
    }

    @Test
    fun `guid stores the first three fields little-endian`() {
        val bytes = WindowsBluetooth.guidBytes(UUID.fromString("00000000-deca-fade-deca-deafdecacafe"))
        val expected = intArrayOf(
            0x00, 0x00, 0x00, 0x00, 0xca, 0xde, 0xde, 0xfa, 0xde, 0xca, 0xde, 0xaf, 0xde, 0xca, 0xca, 0xfe,
        ).map { it.toByte() }.toByteArray()
        assertArrayEquals(expected, bytes)
    }

    // WSAQUERYSETW at 32 names Bluetooth and its BLOB; the BLOB, BTH_SET_SERVICE; that, the record's length and bytes.
    @Test
    fun `a service record goes to Windows whole, inside the request's three structures`() {
        val record = byteArrayOf(0x35, 0x03, 0x19, 0x11, 0x33)
        val block = WindowsBluetooth.serviceRequest(record)
        val query = block.share(32)
        val blob = query.getPointer(112)
        val service = blob.getPointer(8)

        assertEquals(120, query.getInt(0))
        assertEquals(16, query.getInt(40))
        assertEquals(56, blob.getInt(0)) // 44 before the record and its 5 bytes, rounded up to 8
        assertEquals(1, service.getPointer(0).getInt(0))
        assertEquals(0L, service.getPointer(8).getLong(0))
        assertEquals(record.size, service.getInt(40))
        assertArrayEquals(record, service.getByteArray(44, record.size))
    }
}
