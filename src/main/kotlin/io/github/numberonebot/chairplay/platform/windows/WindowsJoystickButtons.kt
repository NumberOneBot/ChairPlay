package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Guid.GUID
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.SetupApi
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.ptr.ShortByReference
import com.sun.jna.win32.StdCallLibrary
import io.github.numberonebot.chairplay.input.HidButtons
import io.github.numberonebot.chairplay.input.realButtons
import io.github.numberonebot.chairplay.input.usbIds

/** hid.dll's calls for reading a device's descriptor; JNA has none of them. */
private interface HidApi : StdCallLibrary {
    fun HidD_GetHidGuid(guid: GUID)
    fun HidD_GetPreparsedData(device: WinNT.HANDLE, data: PointerByReference): Boolean
    fun HidD_FreePreparsedData(data: Pointer): Boolean
    fun HidP_GetCaps(data: Pointer, caps: Pointer): Int
    fun HidP_GetButtonCaps(type: Int, caps: Pointer, count: ShortByReference, data: Pointer): Int

    companion object {
        val instance: HidApi by lazy { Native.load("hid", HidApi::class.java) }
    }
}

private const val HIDP_STATUS_SUCCESS = 0x00110000
private const val CAPS_SIZE = 64L
private const val BUTTON_CAPS_SIZE = 72
// HIDP_CAPS: Usage, UsagePage, then NumberInputButtonCaps after the lengths and 17 reserved words.
private const val CAPS_USAGE = 0L
private const val CAPS_PAGE = 2L
private const val CAPS_INPUT_BUTTONS = 46L
// Joystick, gamepad and multi-axis controller, on the Generic Desktop page: the collection GLFW reads buttons from.
private val JOYSTICK_USAGES = setOf(0x04, 0x05, 0x08)

/**
 * How many of a joystick's buttons are real ([realButtons]), by the descriptor of the HID device its GLFW GUID names;
 * null, every button counting, when it can't be read. Only reads the descriptor, never the device's input.
 */
internal fun windowsJoystickButtons(guid: String): Int? = runCatching {
    val (vendor, product) = usbIds(guid) ?: return null
    val ids = "vid_%04x&pid_%04x".format(vendor, product)
    hidPaths().filter { ids in it.lowercase() }.firstNotNullOfOrNull(::joystickBlocks)?.let(::realButtons)
}.getOrNull()

/** Every HID device's path. */
private fun hidPaths(): List<String> {
    val hidGuid = GUID().also { HidApi.instance.HidD_GetHidGuid(it); it.read() }
    val set = SetupApi.INSTANCE.SetupDiGetClassDevs(hidGuid, null, null, SetupApi.DIGCF_PRESENT or SetupApi.DIGCF_DEVICEINTERFACE)
    if (set == WinNT.INVALID_HANDLE_VALUE) return emptyList()
    try {
        return generateSequence(0) { it + 1 }.map { index ->
            val iface = SetupApi.SP_DEVICE_INTERFACE_DATA()
            if (!SetupApi.INSTANCE.SetupDiEnumDeviceInterfaces(set, null, hidGuid, index, iface)) return@map null
            val need = IntByReference()
            SetupApi.INSTANCE.SetupDiGetDeviceInterfaceDetail(set, iface, null, 0, need, null)
            if (need.value <= 4) return@map ""
            val detail = Memory(need.value.toLong()).apply { setInt(0, if (Native.POINTER_SIZE == 8) 8 else 6) }
            if (SetupApi.INSTANCE.SetupDiGetDeviceInterfaceDetail(set, iface, detail, need.value, need, null)) detail.getWideString(4) else ""
        }.takeWhile { it != null }.filterNotNull().filter(String::isNotEmpty).toList()
    } finally {
        SetupApi.INSTANCE.SetupDiDestroyDeviceInfoList(set)
    }
}

/** The input button blocks of the joystick collection at [path]; null when it is another collection or can't be read. */
private fun joystickBlocks(path: String): List<HidButtons>? {
    val handle = Kernel32.INSTANCE.CreateFile(path, 0, WinNT.FILE_SHARE_READ or WinNT.FILE_SHARE_WRITE, null, WinNT.OPEN_EXISTING, 0, null)
    if (handle == WinNT.INVALID_HANDLE_VALUE) return null
    try {
        val preparsed = PointerByReference()
        if (!HidApi.instance.HidD_GetPreparsedData(handle, preparsed)) return null
        try {
            val data = preparsed.value
            val caps = Memory(CAPS_SIZE).apply { clear() }
            if (HidApi.instance.HidP_GetCaps(data, caps) != HIDP_STATUS_SUCCESS) return null
            if (caps.getShort(CAPS_PAGE).toInt() and 0xFFFF != 0x01 || caps.getShort(CAPS_USAGE).toInt() and 0xFFFF !in JOYSTICK_USAGES) return null
            val count = caps.getShort(CAPS_INPUT_BUTTONS).toInt() and 0xFFFF
            if (count == 0) return emptyList()
            val blocks = Memory(count.toLong() * BUTTON_CAPS_SIZE).apply { clear() }
            val got = ShortByReference(count.toShort())
            if (HidApi.instance.HidP_GetButtonCaps(0, blocks, got, data) != HIDP_STATUS_SUCCESS) return null
            // HIDP_BUTTON_CAPS: UsagePage at 0, IsRange at 12, then Range.UsageMin and UsageMax (or NotRange.Usage) at 56.
            return (0 until got.value.toInt()).map { i ->
                val at = i.toLong() * BUTTON_CAPS_SIZE
                val first = blocks.getShort(at + 56).toInt() and 0xFFFF
                val last = if (blocks.getByte(at + 12).toInt() != 0) blocks.getShort(at + 58).toInt() and 0xFFFF else first
                HidButtons(blocks.getShort(at).toInt() and 0xFFFF, first, last)
            }
        } finally {
            HidApi.instance.HidD_FreePreparsedData(preparsed.value)
        }
    } finally {
        Kernel32.INSTANCE.CloseHandle(handle)
    }
}
