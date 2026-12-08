package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.CallbackReference
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinDef.HDC
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import io.github.numberonebot.chairplay.platform.TitleBarLook

/**
 * Paints a window's title bar through the Desktop Window Manager (dwmapi.h): black, or in a light [TitleBarLook] on its
 * ground with black text, one that follows Windows' apps taking their mode again as Windows announces a change
 * (WM_SETTINGCHANGE). Windows 11 takes the caption and text colours; Windows 10 from 20H1 knows only dark mode, near
 * black, and the default light bar. An attribute the system does not know fails on its own and leaves the default bar.
 * A [dialog] window, one of a fixed size, keeps only its close button, as a dialog's title bar does.
 *
 * The frame's ground takes the bar's colour too: the part of the window's own surface under its borders and title bar,
 * which DWM covers with the frame it draws. It stayed white where the window was first shown (black where it grew
 * since), and for a frame or two as an edge drag reached or left the smallest size, DWM showed it: white strips along
 * the right and bottom edges, as wide as the border, in front of the frame drawn for the size before.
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
        fun CreateSolidBrush(color: Int): Pointer?
        fun DeleteObject(handle: Pointer): Boolean
        fun ExcludeClipRect(dc: HDC, left: Int, top: Int, right: Int, bottom: Int): Int
    }

    private val dwm: Dwm? by lazy { runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() }
    private val paint: Paint by lazy { Native.load("user32", Paint::class.java) }
    private val gdi: Gdi by lazy { Native.load("gdi32", Gdi::class.java) }

    // The frame grounds' window procedures, kept from the garbage collector.
    private val grounds = mutableListOf<WinUser.WindowProc>()

    // Each window's look, and the light ground its bar shows now (none: black); used on the GL thread alone, which
    // runs the hooks and pumps the windows' messages.
    private val looks = mutableMapOf<Long, TitleBarLook>()
    private val lightGrounds = mutableMapOf<Long, Int>()

    fun paint(hwnd: Long, dialog: Boolean = false) {
        if (hwnd == 0L) return
        runCatching { groundFrame(HWND(Pointer(hwnd))) }
        if (dialog) runCatching { dropSizeButtons(HWND(Pointer(hwnd))) }
        colour(hwnd)
    }

    fun ground(hwnd: Long): Int? = lightGrounds[hwnd]

    fun look(hwnd: Long, look: TitleBarLook) {
        if (hwnd == 0L) return
        looks[hwnd] = look
        colour(hwnd)
    }

    // The bar light on its look's ground while the look is light (one that follows Windows' apps, while they are), and
    // drawn again: Windows 10 shows a change of dark mode only as the frame is.
    private fun colour(hwnd: Long) {
        val look = looks[hwnd] ?: TitleBarLook.DARK
        val light = look.ground?.takeIf { !look.followsSystem || WindowsShell().appsDark() == false }
        if (light == null) lightGrounds -= hwnd else lightGrounds[hwnd] = light
        val api = dwm ?: return
        val window = Pointer(hwnd)
        api.DwmSetWindowAttribute(window, DWMWA_USE_IMMERSIVE_DARK_MODE, IntByReference(if (light == null) 1 else 0), Int.SIZE_BYTES)
        api.DwmSetWindowAttribute(window, DWMWA_CAPTION_COLOR, IntByReference(light?.let(::colorRef) ?: BLACK), Int.SIZE_BYTES)
        api.DwmSetWindowAttribute(window, DWMWA_TEXT_COLOR, IntByReference(if (light == null) WHITE else BLACK), Int.SIZE_BYTES)
        // Windows animates a minimize with the painted bar apart from the web view under it (owner, 2026-12-08): every
        // ChairPlay window minimizes and comes back without the animation.
        api.DwmSetWindowAttribute(window, DWMWA_TRANSITIONS_FORCEDISABLED, IntByReference(1), Int.SIZE_BYTES)
        User32.INSTANCE.RedrawWindow(HWND(window), null, null, WinDef.DWORD((RDW_INVALIDATE or RDW_FRAME).toLong()))
    }

    // The bar's colour over the frame's part of the window's surface after each WM_NCPAINT, from the first, as the
    // window shows; a look that follows Windows' apps takes their mode again as Windows announces a change.
    private fun groundFrame(window: HWND) {
        var next: Pointer? = null
        val proc = WinUser.WindowProc { handle, message, wParam, lParam ->
            val result = User32.INSTANCE.CallWindowProc(next, handle, message, wParam, lParam) ?: LRESULT(0)
            if (message == WM_NCPAINT) runCatching { fillFrame(handle) }
            val hwnd = Pointer.nativeValue(handle.pointer)
            if (message == WM_SETTINGCHANGE && looks[hwnd]?.followsSystem == true) runCatching { colour(hwnd) }
            result
        }
        next = User32.INSTANCE.SetWindowLongPtr(window, WinUser.GWL_WNDPROC, CallbackReference.getFunctionPointer(proc))
        grounds += proc
    }

    // The client area keeps what GL and the web view draw there: only the frame around it is filled.
    private fun fillFrame(window: HWND) {
        val frame = RECT().also { User32.INSTANCE.GetWindowRect(window, it) }
        val client = RECT().also { User32.INSTANCE.GetClientRect(window, it) }
        val origin = POINT(0, 0).also { paint.ClientToScreen(window, it) }
        val light = lightGrounds[Pointer.nativeValue(window.pointer)]
        val brush = (if (light == null) gdi.GetStockObject(BLACK_BRUSH) else gdi.CreateSolidBrush(colorRef(light))) ?: return
        val dc = paint.GetWindowDC(window)
        try {
            if (dc == null) return
            val x = origin.x - frame.left
            val y = origin.y - frame.top
            gdi.ExcludeClipRect(dc, x, y, x + client.right, y + client.bottom)
            val all = RECT().apply {
                right = frame.right - frame.left
                bottom = frame.bottom - frame.top
            }
            paint.FillRect(dc, all, brush)
        } finally {
            if (dc != null) User32.INSTANCE.ReleaseDC(window, dc)
            if (light != null) gdi.DeleteObject(brush)
        }
    }

    // COLORREF is 0x00BBGGRR; a look's ground is 0xRRGGBB.
    private fun colorRef(rgb: Int) = (rgb and 0xFF shl 16) or (rgb and 0xFF00) or (rgb shr 16 and 0xFF)

    // Without the minimize and maximize boxes in its style, and the frame drawn again to show it.
    private fun dropSizeButtons(window: HWND) {
        val user32 = User32.INSTANCE
        val style = user32.GetWindowLong(window, WinUser.GWL_STYLE)
        user32.SetWindowLong(window, WinUser.GWL_STYLE, style and (WS_MINIMIZEBOX or WS_MAXIMIZEBOX).inv())
        user32.SetWindowPos(window, null, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED)
    }

    private const val DWMWA_TRANSITIONS_FORCEDISABLED = 3
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_TEXT_COLOR = 36

    // winuser.h
    private const val WM_NCPAINT = 0x0085
    private const val WM_SETTINGCHANGE = 0x001A
    private const val RDW_INVALIDATE = 0x0001
    private const val RDW_FRAME = 0x0400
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
