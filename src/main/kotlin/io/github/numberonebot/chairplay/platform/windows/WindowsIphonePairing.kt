package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import io.github.numberonebot.chairplay.log

/**
 * The iPhone's pairing over Bluetooth LE, through the desktop UI DLL (le_pairing.cc, ancs.cc).
 *
 * Windows Settings pairs it over classic Bluetooth only, without the LE key its notifications need.
 * ChairPlay pairs it as Just Works, which makes the classic pairing too.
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
     * Pairs the iPhone that shows Settings › Bluetooth; returns Windows' DevicePairingResultStatus, 0 when paired.
     *
     * -1 means none was found. -2 means several devices have that name; none is paired, as any device may take it.
     */
    fun pair(): Int {
        val status = IntByReference()
        val result = api.cpw_le_pair(WString("iPhone"), status)
        log("iPhone pairing over Bluetooth LE: ${if (result < 0) "failed (HRESULT 0x${result.toUInt().toString(16)})" else "status ${status.value}"}")
        return if (result < 0) result else status.value
    }

    /** Removes the iPhone's pairings: the classic one by its [name], and every LE one with ANCS. */
    fun unpair(name: String?) {
        val classic = IntByReference()
        val low = IntByReference()
        if (name != null) api.cpw_bt_unpair(WString(name), classic)
        api.cpw_ancs_unpair(low)
        log("iPhone unpaired on this PC: ${classic.value} classic, ${low.value} LE")
    }
}
