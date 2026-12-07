package io.github.numberonebot.chairplay.platform

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** A device paired with the PC; [connected] while a Bluetooth link to it is up. */
data class PairedDevice(val name: String, val address: String, val classOfDevice: Int, val connected: Boolean = false)

/** An open RFCOMM channel: the bytes the device sends and the way to send it bytes; closing it ends the channel. */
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
     * Opens a service of the PC's own on an RFCOMM channel and shows devices the service [records] made for that
     * channel, each a whole record in SDP's bytes, for as long as the app runs. Only where the system has it.
     */
    fun listenRfcomm(records: (channel: Int) -> List<ByteArray>): RfcommServer =
        throw UnsupportedOperationException("No RFCOMM services on this system")
}
