package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import io.github.numberonebot.chairplay.log

/**
 * The iPhone's pairing over Bluetooth LE, through the desktop UI DLL (le_pairing.cc, ancs.cc). Windows Settings pairs it
 * over classic Bluetooth only, with no LE key, which its notifications need; ChairPlay pairs it as Just Works, which
 * makes the classic pairing too (found live, 2026-12-05).
 */
internal object WindowsIphonePairing {
    private interface Api : Library {
        fun cpw_le_pair(hint: WString, status: IntByReference): Int
        fun cpw_bt_unpair(hint: WString, count: IntByReference): Int
        fun cpw_ancs_unpair(count: IntByReference): Int
    }

    private val api: Api by lazy {
        val dll = WindowsWebView.library() ?: error("chairplay_webview.dll was not found")
        Native.load(dll.absolutePath, Api::class.java)
    }

    /**
     * Pairs the iPhone that shows Settings › Bluetooth; Windows' DevicePairingResultStatus, 0 paired, -1 none found, -2
     * several named so (none paired: any device may take the name).
     */
    fun pair(): Int {
        val status = IntByReference()
        val result = api.cpw_le_pair(WString("iPhone"), status)
        log("iPhone pairing over Bluetooth LE: ${if (result < 0) "failed (HRESULT 0x${result.toUInt().toString(16)})" else "status ${status.value}"}")
        return if (result < 0) result else status.value
    }

    /** Removes the iPhone's pairings on this PC: the classic one by its [name], and every LE one that has ANCS. */
    fun unpair(name: String?) {
        val classic = IntByReference()
        val low = IntByReference()
        if (name != null) api.cpw_bt_unpair(WString(name), classic)
        api.cpw_ancs_unpair(low)
        log("iPhone unpaired on this PC: ${classic.value} classic, ${low.value} LE")
    }
}
