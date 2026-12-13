package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.platform.win32.User32
import com.sun.jna.ptr.IntByReference

/**
 * Whether the window in front is this process's, by its root owner (WebView2's hosting window among them); true while
 * no window is in front. The system's own answer, not a window's focus events, which a start behind a game can leave
 * wrong (owner 2026-12-09: the wheel drove CarPlay over ETS2 started from Bridge).
 */
internal fun ownsForeground(): Boolean {
    val user = User32.INSTANCE
    val hwnd = user.GetForegroundWindow() ?: return true
    val root = user.GetAncestor(hwnd, 3) ?: hwnd // GA_ROOTOWNER
    val process = IntByReference()
    user.GetWindowThreadProcessId(root, process)
    return process.value.toLong() == ProcessHandle.current().pid()
}
