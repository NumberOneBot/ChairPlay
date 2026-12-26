package io.github.numberonebot.chairplay.platform

import io.github.numberonebot.chairplay.config.ScreenArea

/** Tells a close by the close button (or Alt+F4) from one asked from outside the app. */
fun interface CloseWatch {
    /** Whether the close being handled followed the close button or Alt+F4; asked once per close. */
    fun userClosed(): Boolean
}

/**
 * A title bar's look: dark, or light on [ground] (0xRRGGBB) with dark text.
 *
 * With [followsSystem] it is light only while Windows' apps are.
 */
data class TitleBarLook(val ground: Int? = null, val followsSystem: Boolean = false) {
    companion object {
        val DARK = TitleBarLook()
    }
}

/**
 * What the system adds to the app's GLFW windows; each [window] is a GLFW handle.
 *
 * Every call runs on the GL thread, which pumps the window's messages.
 */
interface WindowHooks {
    /** The system's own handle of [window], for a native view to attach to. */
    fun nativeHandle(window: Long): Long

    /**
     * Paints the title bar in its [titleBarLook], dark until given one.
     *
     * A [dialog] window has a fixed size and keeps only its close button.
     */
    fun paintTitleBar(window: Long, dialog: Boolean)

    /** Gives the title bar [look], at once or as [paintTitleBar] first paints it. */
    fun titleBarLook(window: Long, look: TitleBarLook)

    /** The title bar's current light ground (0xRRGGBB), or null while it is dark. */
    fun titleBarGround(window: Long): Int?

    /** Watches the window's messages to tell its close button from a close asked from outside. */
    fun watchClose(window: Long): CloseWatch

    /** Lets a drag anywhere on the window move it, as on its title bar; its edges still resize it. */
    fun dragByPicture(window: Long)

    /**
     * Sends the keyboard's track keys to [key] while the window has the focus, and keeps them from the system.
     *
     * So no other player acts on them too. They come as GLFW keys do, under MediaKeys' codes, with no modifiers.
     */
    fun mediaKeys(window: Long, key: (key: Int, action: Int, mods: Int) -> Unit)

    /** Flashes the window's taskbar button until the window comes to the front ([on]), or stops it. */
    fun flash(window: Long, on: Boolean)

    /**
     * Adds [items] after a separator at the end of the window's system menu (its title bar icon's).
     *
     * They are picked on the GL thread.
     */
    fun menu(window: Long, items: List<MenuItem>)

    /**
     * Gives a full-screen window exactly [area], where GLFW only ever fits it to the monitor.
     *
     * It stays above other apps' windows while [topmost].
     */
    fun placeFullscreen(window: Long, area: ScreenArea, topmost: Boolean)

    /** Whether the system's foreground window is one of the app's; true where it cannot tell. Any thread. */
    fun appInFront(): Boolean = true
}
