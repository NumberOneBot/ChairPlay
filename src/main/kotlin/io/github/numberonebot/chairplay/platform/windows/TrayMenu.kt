package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.platform.MenuItem

/**
 * The tray icon's menu laid out for Windows' popup menu: [groups] in order, separated where both have items.
 *
 * Item ids start at 1, as TrackPopupMenu returns 0 when nothing is chosen.
 */
internal class TrayMenu(groups: List<List<MenuItem>>) {
    /** Each line: an item with its id, or null for a separator. */
    val lines: List<Pair<Int, MenuItem>?> = buildList {
        var id = 0
        for (group in groups.filter { it.isNotEmpty() }) {
            if (isNotEmpty()) add(null)
            group.forEach { add(++id to it) }
        }
    }

    /** Picks the item TrackPopupMenu returned [id] for; false for 0 (nothing chosen) or an unknown id. */
    fun picked(id: Int): Boolean {
        val item = lines.firstOrNull { it?.first == id }?.second ?: return false
        item.picked()
        return true
    }
}

/** Counts the tray icon's left clicks, skipping a double click's second, so one double click toggles once. */
internal class TrayClicks {
    private var double = false

    /** The icon's mouse [event] (its callback message's low word): true for a click. */
    fun message(event: Int): Boolean = when (event) {
        WM_LBUTTONDBLCLK -> { double = true; false }
        WM_LBUTTONUP -> !double.also { double = false }
        else -> false
    }

    companion object {
        const val WM_LBUTTONUP = 0x0202
        const val WM_LBUTTONDBLCLK = 0x0203
    }
}
