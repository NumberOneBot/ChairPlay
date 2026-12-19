package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.platform.Platforms
import java.net.Inet4Address
import java.net.InetAddress

/**
 * This PC's addresses another device opens the settings at, with ui.network on.
 *
 * Only physical adapters' IPv4 addresses, in any range. A virtual switch (Hyper-V's or WSL's vEthernet) is skipped:
 * no other device reaches it. A browser takes an IPv6 link-local address only with a zone id, so IPv4 only.
 * UiServer reads them once at start, so a network joined later counts after a restart, as the switch does.
 */
internal fun lanAddresses(read: () -> List<InetAddress> = Platforms.current.network::physicalAddresses): List<InetAddress> =
    read().filter { it is Inet4Address && !it.isLoopbackAddress }
