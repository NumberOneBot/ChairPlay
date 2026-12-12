package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.appLog
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HICON
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinUser.MSG
import com.sun.jna.platform.win32.WinUser.WNDCLASSEX
import com.sun.jna.platform.win32.WinUser.WindowProc
import com.sun.jna.win32.StdCallLibrary
import io.github.numberonebot.chairplay.platform.MenuItem
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * ChairPlay's icon in the system tray, as Windows draws it (Shell_NotifyIcon), and its menu, Windows' own popup menu
 * (TrackPopupMenu), which Windows 11 draws in its style; AWT drew its items itself (owner, 2026-11-29). A window of its
 * own, never shown, takes the icon's messages on a thread of its own. Made once the icon is there; throws if it is not.
 */
internal class WindowsTray(
    private val tooltip: String,
    private val clicked: () -> Unit,
    private val menu: () -> List<List<MenuItem>>,
) : AutoCloseable {
    @Volatile private var window: HWND? = null
    private val user get() = User32.INSTANCE
    private val raw get() = WindowsRawApi.instance
    private val clicks = TrayClicks()
    private val started = CountDownLatch(1)
    @Volatile private var failure: String? = null
    private var icon: HICON? = null
    // Explorer starting again (after a crash) asks every icon back with this message.
    private val taskbarCreated = user.RegisterWindowMessage("TaskbarCreated")
    // Removes the icon as the app ends, which otherwise stays in the tray until the mouse passes over it.
    private val atExit = Thread({ notify(NIM_DELETE) }, "tray-icon-exit")
    private val thread = Thread(::run, "tray-icon").apply { isDaemon = true; start() }

    init {
        if (!started.await(5, TimeUnit.SECONDS)) failure = "the tray icon did not start"
        failure?.let { close(); error(it) }
        Runtime.getRuntime().addShutdownHook(atExit)
    }

    override fun close() {
        runCatching { Runtime.getRuntime().removeShutdownHook(atExit) }
        window?.let { user.PostMessage(it, WM_CLOSE, WPARAM(), LPARAM()) }
        if (Thread.currentThread() !== thread) thread.join(2000)
    }

    private fun run() {
        val name = "ChairPlayTray-${UUID.randomUUID()}"
        val instance = Kernel32.INSTANCE.GetModuleHandle(null)
        var clazz: WNDCLASSEX? = null
        try {
            val procedure = WindowProc { hwnd, message, wp, lp ->
                when (message) {
                    CALLBACK -> event(hwnd, lp.toInt() and 0xFFFF, wp.toLong())
                    taskbarCreated -> add()
                    WM_CLOSE -> { appLog.info("tray: its window got a close, the tray icon ends"); notify(NIM_DELETE); user.PostQuitMessage(0) }
                }
                user.DefWindowProc(hwnd, message, wp, lp)
            }
            clazz = WNDCLASSEX().apply { hInstance = instance; lpszClassName = name; lpfnWndProc = procedure }
            check(user.RegisterClassEx(clazz).toInt() != 0) { "cannot register the tray window (${Native.getLastError()})" }
            // A top-level window, never shown: a message-only one would not hear TaskbarCreated.
            window = checkNotNull(user.CreateWindowEx(0, name, "", 0, 0, 0, 0, 0, null, null, instance, null)) {
                "cannot create the tray window (${Native.getLastError()})"
            }
            icon = appIcon()
            check(add()) { "Windows refused the tray icon" }
            started.countDown()
            val message = MSG()
            while (user.GetMessage(message, null, 0, 0) > 0) {
                user.TranslateMessage(message)
                user.DispatchMessage(message)
            }
        } catch (problem: Throwable) {
            failure = problem.message ?: "the tray icon failed"
        } finally {
            started.countDown()
            window?.let(user::DestroyWindow)
            window = null
            icon?.let(user::DestroyIcon)
            if (clazz != null) user.UnregisterClass(name, instance)
        }
    }

    /** The icon's callback: [event] in its low word, with version 4 the menu's anchor in [anchor]. */
    private fun event(hwnd: HWND, event: Int, anchor: Long) {
        if (clicks.message(event)) clicked()
        if (event == WM_CONTEXTMENU) showMenu(hwnd, (anchor and 0xFFFF).toShort().toInt(), ((anchor shr 16) and 0xFFFF).toShort().toInt())
    }

    private fun showMenu(hwnd: HWND, x: Int, y: Int) {
        val lines = TrayMenu(menu())
        val popup = raw.CreatePopupMenu() ?: return
        try {
            for (line in lines.lines) {
                if (line == null) raw.AppendMenu(popup, MF_SEPARATOR, null, null)
                else raw.AppendMenu(popup, if (line.second.available()) MF_STRING else MF_GRAYED, Pointer.createConstant(line.first.toLong()), line.second.text())
            }
            // Without the foreground the menu would not close on a click elsewhere (TrackPopupMenu's remarks).
            user.SetForegroundWindow(hwnd)
            val chosen = raw.TrackPopupMenu(popup, TPM_RETURNCMD or TPM_RIGHTBUTTON or TPM_BOTTOMALIGN, x, y, 0, hwnd, null)
            user.PostMessage(hwnd, WM_NULL, WPARAM(), LPARAM())
            lines.picked(chosen)
        } finally {
            raw.DestroyMenu(popup)
        }
    }

    private fun add(): Boolean = notify(NIM_ADD) && notify(NIM_SETVERSION)

    private fun notify(message: Int): Boolean {
        val hwnd = window ?: return false
        val data = NotifyIconData().apply {
            hWnd = hwnd
            uID = 1
            uFlags = NIF_MESSAGE or NIF_ICON or NIF_TIP or NIF_SHOWTIP
            uCallbackMessage = CALLBACK
            hIcon = icon
            tooltip.toCharArray().copyInto(szTip, endIndex = minOf(tooltip.length, szTip.size - 1))
            uVersion = NOTIFYICON_VERSION_4
        }
        return ShellTray.instance.Shell_NotifyIconW(message, data)
    }

    // The exe's own icon at the size the tray draws at the display scale, which its file holds (16 to 256 pixels): a
    // smaller one is blurred up. shortcut: the size is the one at start; a scale changed later takes a restart.
    private fun appIcon(): HICON? {
        val exe = ProcessHandle.current().info().command().orElse(null) ?: return null
        val size = trayIconSize()
        val icon = PointerByReference()
        return if (ShellTray.instance.SHDefExtractIconW(WString(exe), 0, 0, icon, null, size) == 0) HICON(icon.value) else null
    }

    private interface ShellTray : StdCallLibrary {
        fun Shell_NotifyIconW(message: Int, data: NotifyIconData): Boolean
        fun SHDefExtractIconW(file: WString, index: Int, flags: Int, large: PointerByReference?, small: PointerByReference?, size: Int): Int

        companion object {
            val instance: ShellTray by lazy { Native.load("shell32", ShellTray::class.java) }
        }
    }

    /** NOTIFYICONDATAW, as Windows Vista and later take it. */
    @Structure.FieldOrder("cbSize", "hWnd", "uID", "uFlags", "uCallbackMessage", "hIcon", "szTip", "dwState", "dwStateMask",
        "szInfo", "uVersion", "szInfoTitle", "dwInfoFlags", "guidItem", "hBalloonIcon")
    class NotifyIconData : Structure() {
        @JvmField var cbSize = 0
        @JvmField var hWnd: HWND? = null
        @JvmField var uID = 0
        @JvmField var uFlags = 0
        @JvmField var uCallbackMessage = 0
        @JvmField var hIcon: HICON? = null
        @JvmField var szTip = CharArray(128)
        @JvmField var dwState = 0
        @JvmField var dwStateMask = 0
        @JvmField var szInfo = CharArray(256)
        @JvmField var uVersion = 0
        @JvmField var szInfoTitle = CharArray(64)
        @JvmField var dwInfoFlags = 0
        @JvmField var guidItem = Guid.GUID()
        @JvmField var hBalloonIcon: HICON? = null

        init { cbSize = size() }
    }

    private companion object {
        const val SM_CXSMICON = 49
        const val WM_NULL = 0x0000
        const val WM_CLOSE = 0x0010
        const val WM_CONTEXTMENU = 0x007B
        const val CALLBACK = 0x8001 // WM_APP + 1
        const val NIM_ADD = 0
        const val NIM_DELETE = 2
        const val NIM_SETVERSION = 4
        const val NIF_MESSAGE = 0x1
        const val NIF_ICON = 0x2
        const val NIF_TIP = 0x4
        const val NIF_SHOWTIP = 0x80
        const val NOTIFYICON_VERSION_4 = 4
        const val MF_STRING = 0x0
        const val MF_GRAYED = 0x1
        const val MF_SEPARATOR = 0x800
        const val TPM_RIGHTBUTTON = 0x2
        const val TPM_BOTTOMALIGN = 0x20
        const val TPM_RETURNCMD = 0x100
    }
}

/**
 * The size the tray draws its icon at the display scale. The tray starts before glfwInit makes the process aware of the
 * scale, and a thread that is not is told 96 dpi (the 16-pixel icon, blurred up at 200 %): the calling thread, the
 * tray's own, is made per-monitor aware first, as GLFW makes the process (its menu then draws at the scale too).
 */
internal fun trayIconSize(): Int {
    val raw = WindowsRawApi.instance
    raw.SetThreadDpiAwarenessContext(Pointer(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2))
    return raw.GetSystemMetricsForDpi(49, raw.GetDpiForSystem()) // SM_CXSMICON
}

private const val DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2 = -4L
