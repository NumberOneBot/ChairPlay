package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.CallbackReference
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HDC
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference

/**
 * Paints a window's title bar black through the Desktop Window Manager (dwmapi.h). Windows 11 takes
 * the caption and text colours; Windows 10 from 20H1 knows only dark mode, which is near black.
 * An attribute the system does not know fails on its own and leaves the default bar. A [dialog] window, one of a
 * fixed size, keeps only its close button, as a dialog's title bar does.
 *
 * The frame's ground is black too: the part of the window's own surface under its borders and title bar, which DWM
 * covers with the frame it draws. It stayed white where the window was first shown (black where it grew since), and
 * for a frame or two as an edge drag reached or left the smallest size, DWM showed it: white strips along the right
 * and bottom edges, as wide as the border, in front of the frame drawn for the size before.
 */
internal object TitleBar {
    private interface Dwm : Library {
        fun DwmSetWindowAttribute(hwnd: Pointer, attribute: Int, value: IntByReference, size: Int): Int
    }

    @Suppress("FunctionName")
    private interface Paint : Library {
        fun GetWindowDC(hwnd: HWND): HDC?
        fun FillRect(dc: HDC, rect: RECT, brush: Pointer): Int
        fun ClientToScreen(hwnd: HWND, point: POINT): Boolean
    }

    @Suppress("FunctionName")
    private interface Gdi : Library {
        fun GetStockObject(kind: Int): Pointer?
        fun ExcludeClipRect(dc: HDC, left: Int, top: Int, right: Int, bottom: Int): Int
    }

    private val dwm: Dwm? by lazy { runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() }
    private val paint: Paint by lazy { Native.load("user32", Paint::class.java) }
    private val gdi: Gdi by lazy { Native.load("gdi32", Gdi::class.java) }

    // The frame grounds' window procedures, kept from the garbage collector.
    private val grounds = mutableListOf<WinUser.WindowProc>()

    fun paint(hwnd: Long, dialog: Boolean = false) {
        if (hwnd == 0L) return
        runCatching { groundFrame(HWND(Pointer(hwnd))) }
        if (dialog) runCatching { dropSizeButtons(HWND(Pointer(hwnd))) }
        val api = dwm ?: return
        val window = Pointer(hwnd)
        api.DwmSetWindowAttribute(window, DWMWA_USE_IMMERSIVE_DARK_MODE, IntByReference(1), Int.SIZE_BYTES)
        api.DwmSetWindowAttribute(window, DWMWA_CAPTION_COLOR, IntByReference(BLACK), Int.SIZE_BYTES)
        api.DwmSetWindowAttribute(window, DWMWA_TEXT_COLOR, IntByReference(WHITE), Int.SIZE_BYTES)
    }

    // Black over the frame's part of the window's surface after each WM_NCPAINT, from the first, as the window shows.
    private fun groundFrame(window: HWND) {
        var next: Pointer? = null
        val proc = WinUser.WindowProc { handle, message, wParam, lParam ->
            val result = User32.INSTANCE.CallWindowProc(next, handle, message, wParam, lParam) ?: LRESULT(0)
            if (message == WM_NCPAINT) runCatching { blackenFrame(handle) }
            result
        }
        next = User32.INSTANCE.SetWindowLongPtr(window, WinUser.GWL_WNDPROC, CallbackReference.getFunctionPointer(proc))
        grounds += proc
    }

    // The client area keeps what GL and the web view draw there: only the frame around it is filled.
    private fun blackenFrame(window: HWND) {
        val frame = RECT().also { User32.INSTANCE.GetWindowRect(window, it) }
        val client = RECT().also { User32.INSTANCE.GetClientRect(window, it) }
        val origin = POINT(0, 0).also { paint.ClientToScreen(window, it) }
        val brush = gdi.GetStockObject(BLACK_BRUSH) ?: return
        val dc = paint.GetWindowDC(window) ?: return
        try {
            val x = origin.x - frame.left
            val y = origin.y - frame.top
            gdi.ExcludeClipRect(dc, x, y, x + client.right, y + client.bottom)
            val all = RECT().apply {
                right = frame.right - frame.left
                bottom = frame.bottom - frame.top
            }
            paint.FillRect(dc, all, brush)
        } finally {
            User32.INSTANCE.ReleaseDC(window, dc)
        }
    }

    // Without the minimize and maximize boxes in its style, and the frame drawn again to show it.
    private fun dropSizeButtons(window: HWND) {
        val user32 = User32.INSTANCE
        val style = user32.GetWindowLong(window, WinUser.GWL_STYLE)
        user32.SetWindowLong(window, WinUser.GWL_STYLE, style and (WS_MINIMIZEBOX or WS_MAXIMIZEBOX).inv())
        user32.SetWindowPos(window, null, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED)
    }

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_TEXT_COLOR = 36

    // winuser.h
    private const val WM_NCPAINT = 0x0085
    private const val WS_MINIMIZEBOX = 0x00020000
    private const val WS_MAXIMIZEBOX = 0x00010000
    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020

    // wingdi.h
    private const val BLACK_BRUSH = 4

    // COLORREF is 0x00BBGGRR.
    private const val BLACK = 0x000000
    private const val WHITE = 0xFFFFFF
}
