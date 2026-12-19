package io.github.numberonebot.chairplay.platform

/**
 * An item of a window's or the tray icon's menu, greyed while not [available].
 *
 * [key] is the key currently bound to it, if any, shown after its label in brackets.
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
