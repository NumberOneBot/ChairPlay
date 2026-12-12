package io.github.numberonebot.chairplay.platform

/**
 * An item of a window's or the tray icon's menu: greyed while [available] says no, [picked] when chosen; [key], the
 * key bound to it now, if any, shown after its label in brackets (owner, 2026-12-12).
 */
data class MenuItem(
    val label: String,
    val available: () -> Boolean = { true },
    val key: () -> String? = { null },
    val picked: () -> Unit,
) {
    /** The item's text as the menu shows it when it opens. */
    fun text(): String = key()?.let { "$label ($it)" } ?: label
}
