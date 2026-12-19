package io.github.numberonebot.chairplay.platform

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** A device paired with the PC; [connected] while a Bluetooth link to it is up. */
data class PairedDevice(val name: String, val address: String, val classOfDevice: Int, val connected: Boolean = false)

/** An open RFCOMM channel to a device; closing it ends the channel. */
internal interface RfcommLink : Closeable {
    val input: InputStream
    val output: OutputStream
}

/** A service of the PC's own that devices connect to. */
internal interface RfcommServer {
    /** The next device's connection, waited for. */
    fun accept(): RfcommLink
}

/** The PC's Bluetooth: its radio, the devices paired with it, and RFCOMM to a service on one of them. */
internal interface Bluetooth {
    /** The radio's address, written AA:BB:CC:DD:EE:FF. */
    fun radioAddress(): String

    fun pairedDevices(): List<PairedDevice>

    /** Connects to [service] on the device at [address]; the system finds the service's channel. */
    fun connectRfcomm(address: String, service: UUID): RfcommLink

    /**
     * Offers a service of this PC on an RFCOMM channel, for as long as the app runs.
     *
     * Devices see the SDP [records] made for the channel it gets. Only where the system supports it.
     */
    fun listenRfcomm(records: (channel: Int) -> List<ByteArray>): RfcommServer =
        throw UnsupportedOperationException("No RFCOMM services on this system")
}
