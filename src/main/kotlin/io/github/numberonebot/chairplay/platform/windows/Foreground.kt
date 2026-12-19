package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.platform.win32.User32
import com.sun.jna.ptr.IntByReference

/**
 * Whether the foreground window is this process's, by its root owner; true while no window is in front.
 *
 * The root owner covers WebView2's hosting window. The system's answer is used rather than focus events,
 * which can be wrong after a start behind a game.
 */
internal fun ownsForeground(): Boolean {
    val user = User32.INSTANCE
    val hwnd = user.GetForegroundWindow() ?: return true
    val root = user.GetAncestor(hwnd, 3) ?: hwnd // GA_ROOTOWNER
    val process = IntByReference()
    user.GetWindowThreadProcessId(root, process)
    return process.value.toLong() == ProcessHandle.current().pid()
}
