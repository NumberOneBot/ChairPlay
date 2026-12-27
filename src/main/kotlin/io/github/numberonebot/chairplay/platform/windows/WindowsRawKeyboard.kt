package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.appLog
import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import io.github.numberonebot.chairplay.input.GlobalKeyboardSource
import io.github.numberonebot.chairplay.input.MouseButton
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.*
import com.sun.jna.platform.win32.WinUser.*
import com.sun.jna.ptr.IntByReference
import org.lwjgl.glfw.GLFW.*
import java.util.UUID

/**
 * Global shortcuts through raw input: keys, and the mouse's side buttons as their bindings' keys (MouseButton.key).
 *
 * RIDEV_INPUTSINK only observes input, so other apps still get every key.
 * No hooks, NOLEGACY, hotkey registrations, or synthetic key events.
 */
internal class WindowsRawKeyboard(private val callbacks: GlobalKeyboardCallbacks) : GlobalKeyboardSource {
    companion object {
        /** The side buttons in raw input's usButtonFlags [flags]: GLFW_MOUSE_BUTTON_4 or _5, and whether it went down. */
        fun sideButtons(flags: Int): List<Pair<Int, Boolean>> = buildList {
            if (flags and RI_MOUSE_BUTTON_4_DOWN != 0) add(GLFW_MOUSE_BUTTON_4 to true)
            if (flags and RI_MOUSE_BUTTON_4_UP != 0) add(GLFW_MOUSE_BUTTON_4 to false)
            if (flags and RI_MOUSE_BUTTON_5_DOWN != 0) add(GLFW_MOUSE_BUTTON_5 to true)
            if (flags and RI_MOUSE_BUTTON_5_UP != 0) add(GLFW_MOUSE_BUTTON_5 to false)
        }
    }

    @Volatile private var running = true
    @Volatile private var window: HWND? = null
    private var blocked = false
    private var ownFocus = false
    private var missingForeground = false
    private val pressed = HashMap<Pair<Long, Int>, Int>()
    private val startupHeld = WindowsHeldAtStart()
    private val user get() = User32.INSTANCE
    private val raw get() = WindowsRawApi.instance
    private val thread = Thread(::run, "global-keyboard").apply { isDaemon = true }
    // Read into once per message: the mouse sends one for each move.
    private val buffer = Memory(4096)

    override fun start() { thread.start() }

    override fun close() {
        running = false
        window?.let { user.PostMessage(it, WM_CLOSE, WPARAM(), LPARAM()) }
        if (Thread.currentThread() !== thread) thread.join(2000)
    }

    private fun run() {
        if (!Platform.isWindows()) {
            callbacks.failed("Global shortcuts need Windows")
            return
        }
        val name = "ChairPlayRawKeys-${UUID.randomUUID()}"
        var registered = false
        var mouse = false
        var sessionEvents = false
        var instance: HMODULE? = null
        var clazz: WNDCLASSEX? = null
        try {
            instance = Kernel32.INSTANCE.GetModuleHandle(null)
            val procedure = WindowProc { hwnd, message, wp, lp ->
                try {
                    when (message) {
                        WM_INPUT -> read(lp, wp.toInt() == RIM_INPUTSINK)
                        WM_INPUT_DEVICE_CHANGE -> if (wp.toInt() == GIDC_REMOVAL) releaseAll()
                        WM_WTSSESSION_CHANGE -> {
                            when (wp.toInt()) {
                                WTS_CONSOLE_DISCONNECT, WTS_REMOTE_DISCONNECT, WTS_SESSION_LOCK -> blocked = true
                                WTS_CONSOLE_CONNECT, WTS_REMOTE_CONNECT, WTS_SESSION_UNLOCK -> blocked = false
                            }
                            releaseAll()
                        }
                        WM_POWERBROADCAST -> {
                            blocked = wp.toInt() == PBT_APMSUSPEND
                            releaseAll()
                        }
                        WM_TIMER -> reconcile()
                        WM_CLOSE -> {
                            appLog.info("raw keyboard: its window got a close, global input ends")
                            user.PostQuitMessage(0)
                        }
                    }
                } catch (failure: Throwable) {
                    running = false
                    callbacks.failed("Global shortcuts stopped: ${failure.message ?: "Windows input error"}")
                    user.PostQuitMessage(0)
                }
                // WM_INPUT foreground delivery requires DefWindowProc for system cleanup.
                user.DefWindowProc(hwnd, message, wp, lp)
            }
            clazz = WNDCLASSEX().apply { hInstance = instance; lpszClassName = name; lpfnWndProc = procedure }
            check(user.RegisterClassEx(clazz).toInt() != 0) { "Cannot register keyboard window (${Native.getLastError()})" }
            window = user.CreateWindowEx(0, name, "", 0, 0, 0, 0, 0, null, null, instance, null)
            val hwnd = checkNotNull(window) { "Cannot create keyboard window (${Native.getLastError()})" }
            check(WindowsRawApi.keyboardTarget() == null) { "Another component already receives raw keyboard input" }
            WindowsRawApi.device(RIDEV_INPUTSINK or RIDEV_DEVNOTIFY, hwnd).use {
                check(raw.RegisterRawInputDevices(it, 1, WindowsRawApi.deviceSize)) { "Cannot register keyboard input (${Native.getLastError()})" }
            }
            registered = true
            // The side buttons are optional: if another component owns the mouse, the keys still work.
            if (WindowsRawApi.mouseTarget() == null) {
                mouse = WindowsRawApi.device(RIDEV_INPUTSINK, hwnd, WindowsRawApi.MOUSE).use {
                    raw.RegisterRawInputDevices(it, 1, WindowsRawApi.deviceSize)
                }
            }
            if (!mouse) appLog.info("raw keyboard: the mouse's side buttons are not read in the background")
            sessionEvents = KeyboardSessionApi.instance.WTSRegisterSessionNotification(hwnd, 0)
            check(sessionEvents) { "Cannot monitor Windows session changes (${Native.getLastError()})" }
            check(raw.SetTimer(hwnd, Pointer.createConstant(1), 100, null) != null) { "Cannot monitor held keys" }
            seedHeld()
            callbacks.ready()
            val message = MSG()
            while (running) {
                val result = user.GetMessage(message, null, 0, 0)
                check(result != -1) { "Cannot read keyboard messages (${Native.getLastError()})" }
                if (result == 0) break
                user.TranslateMessage(message)
                user.DispatchMessage(message)
            }
        } catch (failure: Throwable) {
            callbacks.failed("Global shortcuts unavailable: ${failure.message ?: "Windows input error"}")
        } finally {
            callbacks.reset()
            val hwnd = window
            if (hwnd != null) {
                if (registered && runCatching { WindowsRawApi.keyboardTarget() == hwnd.pointer }.getOrDefault(false)) {
                    WindowsRawApi.device(RIDEV_REMOVE, null).use { raw.RegisterRawInputDevices(it, 1, WindowsRawApi.deviceSize) }
                }
                if (mouse && runCatching { WindowsRawApi.mouseTarget() == hwnd.pointer }.getOrDefault(false)) {
                    WindowsRawApi.device(RIDEV_REMOVE, null, WindowsRawApi.MOUSE).use {
                        raw.RegisterRawInputDevices(it, 1, WindowsRawApi.deviceSize)
                    }
                }
                if (sessionEvents) KeyboardSessionApi.instance.WTSUnRegisterSessionNotification(hwnd)
                raw.KillTimer(hwnd, Pointer.createConstant(1))
                user.DestroyWindow(hwnd)
            }
            window = null
            if (clazz != null) user.UnregisterClass(name, instance)
        }
    }

    private fun read(handle: LPARAM, backgroundDelivery: Boolean) {
        val size = IntByReference()
        val pointer = Pointer(handle.toLong())
        check(raw.GetRawInputData(pointer, RID_INPUT, null, size, WindowsRawApi.headerSize) != -1)
        require(size.value in (WindowsRawApi.headerSize + 16)..4096)
        buffer.let { data ->
            val read = raw.GetRawInputData(pointer, RID_INPUT, data, size, WindowsRawApi.headerSize)
            check(read == size.value && read >= WindowsRawApi.headerSize + 16)
            if (data.getInt(0) == RIM_TYPEMOUSE) return mouse(data, backgroundDelivery)
            if (data.getInt(0) != RIM_TYPEKEYBOARD) return
            val offset = WindowsRawApi.headerSize.toLong()
            var scan = data.getShort(offset).toInt() and 0xffff
            var flags = data.getShort(offset + 2).toInt() and 0xffff
            val virtual = data.getShort(offset + 6).toInt() and 0xffff
            if (scan == 0) {
                val mapped = user.MapVirtualKeyEx(virtual, MAPVK_VK_TO_VSC_EX, user.GetKeyboardLayout(0))
                scan = mapped and 0xff
                flags = flags or if (mapped and 0xff00 == 0xe000) RI_KEY_E0 else 0
            }
            val key = WindowsScanCodes.key(scan, flags, virtual) ?: return
            val device = Pointer.nativeValue(data.getPointer(8))
            val identity = device to key
            val down = flags and RI_KEY_BREAK == 0
            val was = pressed.keys.any { it.second == key } || startupHeld.contains(key, virtual)
            if (down) {
                pressed[identity] = virtual
            } else {
                pressed.remove(identity)
                startupHeld.release(key, virtual)
            }
            if (!down && pressed.keys.any { it.second == key }) return
            val phase = if (!down) GLFW_RELEASE else if (was) GLFW_REPEAT else GLFW_PRESS
            val foreground = ownsForeground()
            // Right Alt with Control is AltGr text entry, never Ctrl+Alt shortcuts.
            val altGr = held(GLFW_KEY_RIGHT_ALT) && (held(GLFW_KEY_LEFT_CONTROL) || held(GLFW_KEY_RIGHT_CONTROL))
            // With Num Lock off, the number pad belongs to the app in front, as a game's camera keys do.
            val navigates = WindowsScanCodes.navigates(key, numLock = raw.GetKeyState(VK_NUMLOCK).toInt() and 1 != 0)
            callbacks.key(key, phase, modifiers(), backgroundDelivery && !blocked && !foreground && !altGr && !navigates)
            if (key == GLFW_KEY_PAUSE && down) {
                pressed.remove(identity)
                callbacks.key(key, GLFW_RELEASE, 0, false)
            }
        }
    }

    // RAWMOUSE: usFlags, then usButtonFlags 4 bytes in. Held buttons are tracked by VK_XBUTTON1 and 2, as keys are.
    private fun mouse(data: Pointer, backgroundDelivery: Boolean) {
        val buttons = sideButtons(data.getShort(WindowsRawApi.headerSize + 4L).toInt() and 0xffff)
        if (buttons.isEmpty()) return
        val device = Pointer.nativeValue(data.getPointer(8))
        val foreground = ownsForeground()
        for ((button, down) in buttons) {
            val key = MouseButton.key(button)
            val identity = device to key
            val virtual = if (button == GLFW_MOUSE_BUTTON_4) VK_XBUTTON1 else VK_XBUTTON2
            if (down) pressed[identity] = virtual else pressed.remove(identity)
            if (!down && pressed.keys.any { it.second == key }) continue
            callbacks.key(key, if (down) GLFW_PRESS else GLFW_RELEASE, modifiers(), backgroundDelivery && !blocked && !foreground)
        }
    }

    private fun isDown(virtual: Int) = user.GetAsyncKeyState(virtual).toInt() and 0x8000 != 0
    private fun held(key: Int) = key in startupHeld || pressed.keys.any { it.second == key }
    private fun modifiers(): Int =
        (if (held(GLFW_KEY_LEFT_SHIFT) || held(GLFW_KEY_RIGHT_SHIFT)) GLFW_MOD_SHIFT else 0) or
            (if (held(GLFW_KEY_LEFT_CONTROL) || held(GLFW_KEY_RIGHT_CONTROL)) GLFW_MOD_CONTROL else 0) or
            (if (held(GLFW_KEY_LEFT_ALT) || held(GLFW_KEY_RIGHT_ALT)) GLFW_MOD_ALT else 0) or
            (if (held(GLFW_KEY_LEFT_SUPER) || held(GLFW_KEY_RIGHT_SUPER)) GLFW_MOD_SUPER else 0)

    private fun seedHeld() {
        for (virtual in 8..254) if (virtual !in 0x10..0x12 && isDown(virtual)) {
            val scan = user.MapVirtualKeyEx(virtual, MAPVK_VK_TO_VSC_EX, user.GetKeyboardLayout(0))
            WindowsScanCodes.key(scan and 0xff, if (scan and 0xff00 == 0xe000) RI_KEY_E0 else 0, virtual)?.let {
                startupHeld.remember(it, virtual)
            }
        }
    }

    private fun releaseAll() {
        callbacks.reset()
        val before = pressed.keys.map { it.second }.toSet() + startupHeld.keys
        pressed.clear()
        startupHeld.clear()
        seedHeld()
        (before - startupHeld.keys).forEach { callbacks.key(it, GLFW_RELEASE, 0, false) }
    }

    private fun reconcile() {
        val missing = user.GetForegroundWindow() == null
        if (missing != missingForeground) {
            missingForeground = missing
            releaseAll()
        }
        val foreground = ownsForeground()
        if (foreground && !ownFocus) callbacks.reset()
        ownFocus = foreground
        startupHeld.released(::isDown).forEach { callbacks.key(it, GLFW_RELEASE, 0, false) }
        // Recover missing key-up (secure desktop, unplug, or focus transition); never synthesize key-down.
        val lost = pressed.filterValues { !isDown(it) }.keys.toList()
        for (identity in lost) {
            pressed.remove(identity)
            if (pressed.keys.none { it.second == identity.second }) callbacks.key(identity.second, GLFW_RELEASE, 0, false)
        }
        if (WindowsRawApi.keyboardTarget() != window?.pointer) error("Windows keyboard registration was replaced")
    }
}

// winuser.h messages and their wParam codes.
private const val WM_TIMER = 0x0113
private const val WM_INPUT_DEVICE_CHANGE = 0x00FE
private const val WM_INPUT = 0x00FF
private const val WM_POWERBROADCAST = 0x0218
private const val WM_WTSSESSION_CHANGE = 0x02B1
private const val RIM_INPUTSINK = 1
private const val GIDC_REMOVAL = 2
private const val PBT_APMSUSPEND = 4
private const val WTS_CONSOLE_CONNECT = 1
private const val WTS_CONSOLE_DISCONNECT = 2
private const val WTS_REMOTE_CONNECT = 3
private const val WTS_REMOTE_DISCONNECT = 4
private const val WTS_SESSION_LOCK = 7
private const val WTS_SESSION_UNLOCK = 8

// Raw input: registration flags, GetRawInputData's command, the RAWINPUT types and their flags.
private const val RIDEV_REMOVE = 0x0001
private const val RIDEV_INPUTSINK = 0x0100
private const val RIDEV_DEVNOTIFY = 0x2000
private const val RID_INPUT = 0x10000003
private const val RIM_TYPEMOUSE = 0
private const val RIM_TYPEKEYBOARD = 1
private const val RI_KEY_BREAK = 1
private const val RI_KEY_E0 = 2
private const val RI_MOUSE_BUTTON_4_DOWN = 0x0040
private const val RI_MOUSE_BUTTON_4_UP = 0x0080
private const val RI_MOUSE_BUTTON_5_DOWN = 0x0100
private const val RI_MOUSE_BUTTON_5_UP = 0x0200

private const val MAPVK_VK_TO_VSC_EX = 4
private const val VK_NUMLOCK = 0x90
private const val VK_XBUTTON1 = 0x05
private const val VK_XBUTTON2 = 0x06
