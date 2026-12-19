package io.github.numberonebot.chairplay.bluetooth

import io.github.numberonebot.chairplay.platform.PairedDevice

/** Bluetooth major device class "Phone"; AirPods and iPads report other classes. */
private const val MAJOR_CLASS_PHONE = 0x02

/**
 * The name of the phone [selectIphone] would choose, for the screens.
 *
 * Null when none is paired, or the configured one is not. With several phones and no address it names the first:
 * one is paired, though the bring-up would ask which.
 */
fun pairedIphoneName(paired: List<PairedDevice>, configuredAddress: String?): String? = pairedIphone(paired, configuredAddress)?.name

/** That phone's address while Bluetooth has a link to it; null otherwise. */
fun connectedIphoneAddress(paired: List<PairedDevice>, configuredAddress: String?): String? =
    pairedIphone(paired, configuredAddress)?.takeIf { it.connected }?.address

private fun pairedIphone(paired: List<PairedDevice>, configuredAddress: String?): PairedDevice? {
    if (configuredAddress != null) return paired.firstOrNull { it.address.equals(configuredAddress, ignoreCase = true) }
    return paired.firstOrNull { (it.classOfDevice shr 8) and 0x1F == MAJOR_CLASS_PHONE }
}

fun selectIphone(paired: List<PairedDevice>, configuredAddress: String?): PairedDevice {
    if (configuredAddress != null) {
        return paired.firstOrNull { it.address.equals(configuredAddress, ignoreCase = true) }
            ?: error("Bluetooth device $configuredAddress is not paired with this PC")
    }
    val phones = paired.filter { (it.classOfDevice shr 8) and 0x1F == MAJOR_CLASS_PHONE }
    return phones.singleOrNull() ?: error(
        if (phones.isEmpty()) "No paired phone; pair the iPhone in Windows Bluetooth settings"
        else "Several paired phones, pass one address: " + phones.joinToString { "${it.name} ${it.address}" },
    )
}
