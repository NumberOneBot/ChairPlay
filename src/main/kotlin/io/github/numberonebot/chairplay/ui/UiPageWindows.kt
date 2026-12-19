package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.WindowSize

/**
 * The app's windows as the settings screen sees them, for [UiController]: the [windows] its triggers show and hide, by
 * name (one left out is not there), and the main and AltScreen windows its pages' Actual size resizes ([mainWindow],
 * [altscreenWindow]; null without one).
 */
internal class UiPageWindows(
    setup: SetupInfo,
    private val windows: Map<String, UiWindow>,
    private val mainWindow: UiMainWindow?,
    private val altscreenWindow: UiMainWindow?,
) {
    /** The picture is the one the window shows now: a changed display.width comes with the next connection. */
    fun actualSize(window: String): Boolean {
        val target = when (window) {
            "main" -> mainWindow
            "altscreen" -> altscreenWindow
            else -> null
        }?.takeIf { it.available } ?: return false
        val picture = target.pictureOr(display)
        target.resizeTo(picture.width, picture.height)
        return true
    }

    // The picture a window shows before its stream says otherwise: the display the app started with.
    private val display = WindowSize(setup.displayWidth, setup.displayHeight)

    fun window(name: String, visible: Boolean): Boolean {
        val window = windows[name]?.takeIf { it.available } ?: return false
        window.setShown(visible)
        return true
    }

    /** The windows' part of [UiController.state]: each trigger's window, and the main and AltScreen windows' sizes. */
    fun state(): Array<Pair<String, Any?>> = arrayOf(
        "windows" to WINDOWS.associateWith { name ->
            val window = windows[name]?.takeIf { it.available }
            mapOf("available" to (window != null), "visible" to (window?.visible ?: false))
        },
        "mainWindow" to mainWindow?.sizes(display),
        "altscreenWindow" to altscreenWindow?.takeIf { it.available }?.sizes(display),
    )

    private companion object {
        /** The windows the page has triggers for, each in the state whether it is there or not. */
        val WINDOWS = listOf("altscreen", "controls")
    }
}
