package io.github.numberonebot.chairplay.gps.usb

import io.github.numberonebot.chairplay.gps.DeveloperToolsStore
import io.github.numberonebot.chairplay.gps.UsbHelper
import java.nio.file.Path

/**
 * Picks the app's USB helper: the frozen one in the image, or a development one.
 *
 * A development run uses the Python in CHAIRPLAY_USB_GPS_PYTHON and the folder in CHAIRPLAY_USB_GPS_TOOLS (tools/usb-gps).
 * With neither the result is null, which leaves USB unavailable.
 */
fun appUsbHelper(
    dataDirectory: Path,
    packaged: Path?,
    log: (String) -> Unit,
    environment: (String) -> String? = System::getenv,
): UsbHelper? {
    val store = DeveloperToolsStore.root(dataDirectory)
    val launcher = packaged?.let { ProcessHelperLauncher.packaged(it, store) } ?: run {
        val python = environment("CHAIRPLAY_USB_GPS_PYTHON")?.takeIf { it.isNotBlank() } ?: return null
        val tools = environment("CHAIRPLAY_USB_GPS_TOOLS")?.takeIf { it.isNotBlank() } ?: return null
        log("USB GPS: development helper from $tools")
        ProcessHelperLauncher.module(Path.of(python), Path.of(tools), store)
    }
    return ProcessUsbHelper(launcher, log)
}
