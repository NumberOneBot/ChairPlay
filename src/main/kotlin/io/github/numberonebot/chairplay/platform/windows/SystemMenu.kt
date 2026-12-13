package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.CallbackReference
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinUser
import io.github.numberonebot.chairplay.platform.MenuItem

/**
 * [items] at the end of a window's system menu (its title bar icon's, Alt+Space): Windows sends a chosen one as
 * WM_SYSCOMMAND with its id ([systemCommand]), and each is greyed or not as the menu opens ([enabled]). [install]
 * follows the window's messages ahead of its own procedure (GLFW's), which still gets every other one.
 */
internal class SystemMenu(private val items: List<MenuItem>) {
    // The window procedure the hook hands messages on to, and the hook ([installed] keeps this menu).
    private var next: Pointer? = null
    private var hook: WinUser.WindowProc? = null

    /** A WM_SYSCOMMAND came with [command]: true when it was one of [items], which it picked. */
    fun systemCommand(command: Int): Boolean {
        val index = (0 until items.size).firstOrNull { id(it) == command and 0xFFF0 } ?: return false
        items[index].picked()
        return true
    }

    /** Each item's id, and whether it can be chosen now. */
    fun enabled(): List<Pair<Int, Boolean>> = items.indices.map { id(it) to items[it].available() }

    fun install(hwnd: Long) {
        if (hwnd == 0L || hook != null) return
        val window = HWND(Pointer(hwnd))
        val api = WindowsRawApi.instance
        val menu = api.GetSystemMenu(window, false) ?: return
        api.AppendMenu(menu, MF_SEPARATOR, null, null)
        items.forEachIndexed { index, item -> api.AppendMenu(menu, MF_STRING, Pointer.createConstant(id(index).toLong()), item.text()) }
        val proc = WinUser.WindowProc { handle, message, wParam, lParam ->
            if (message == WM_SYSCOMMAND && systemCommand(wParam.toLong().toInt())) return@WindowProc LRESULT(0)
            if (message == WM_INITMENUPOPUP) {
                // Each opening shows the keys bound now: the Input page may have changed them.
                items.forEachIndexed { i, item -> api.ModifyMenu(menu, id(i), MF_BYCOMMAND or MF_STRING, Pointer.createConstant(id(i).toLong()), item.text()) }
                for ((id, on) in enabled()) api.EnableMenuItem(menu, id, MF_BYCOMMAND or if (on) MF_ENABLED else MF_GRAYED)
            }
            User32.INSTANCE.CallWindowProc(next, handle, message, wParam, lParam) ?: LRESULT(0)
        }
        hook = proc
        installed += this
        next = User32.INSTANCE.SetWindowLongPtr(window, WinUser.GWL_WNDPROC, CallbackReference.getFunctionPointer(proc))
    }

    companion object {
        // The installed menus, and with them their hooks, kept from the garbage collector: JNA frees a collected
        // callback's code, and the window's next message would then crash the app (as ClientDrag keeps its own).
        private val installed = mutableListOf<SystemMenu>()

        /** The [index]th item's id: a multiple of 16, as the low four bits are Windows' own, far below SC_SIZE (0xF000). */
        fun id(index: Int) = 0x0010 * (index + 1)

        private const val WM_SYSCOMMAND = 0x0112
        private const val WM_INITMENUPOPUP = 0x0117
        private const val MF_STRING = 0x0
        private const val MF_BYCOMMAND = 0x0
        private const val MF_ENABLED = 0x0
        private const val MF_GRAYED = 0x1
        private const val MF_SEPARATOR = 0x800
    }
}
