package io.github.numberonebot.chairplay.platform

/** An item of a window's or the tray icon's menu: greyed while [available] says no, [picked] when chosen. */
data class MenuItem(val label: String, val available: () -> Boolean = { true }, val picked: () -> Unit)
