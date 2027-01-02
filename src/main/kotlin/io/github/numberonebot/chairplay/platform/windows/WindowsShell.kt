package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Shell32
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinUser
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.platform.DesktopShell
import io.github.numberonebot.chairplay.platform.SystemFont
import io.github.numberonebot.chairplay.platform.SystemPage
import java.nio.file.Files
import java.nio.file.Path

/** The Windows desktop's facts, from the registry, and the app folder beside the exe. */
internal class WindowsShell : DesktopShell {
    /**
     * "Windows 11 24H2 (build 26300)", from the registry.
     *
     * ProductName says Windows 10 on Windows 11 too, so the name comes from the build: 22000 and later are Windows 11.
     */
    override fun systemName(): String {
        val key = "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion"
        fun value(name: String) = runCatching { Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, key, name) }.getOrNull()
        val build = value("CurrentBuildNumber") ?: return System.getProperty("os.name")
        val name = if ((build.toIntOrNull() ?: 0) >= 22000) "Windows 11" else "Windows 10"
        return listOfNotNull(name, value("DisplayVersion")).joinToString(" ") + " (build $build)"
    }

    /**
     * The WebView2 runtime's version from EdgeUpdate's key, installed for the PC or for this user.
     *
     * A key without a runtime holds no version or "0.0.0.0".
     */
    override fun webViewVersion(): String? {
        val client = "Microsoft\\EdgeUpdate\\Clients\\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}"
        return listOf(
            WinReg.HKEY_LOCAL_MACHINE to "SOFTWARE\\WOW6432Node\\$client",
            WinReg.HKEY_LOCAL_MACHINE to "SOFTWARE\\$client",
            WinReg.HKEY_CURRENT_USER to "Software\\$client",
        ).firstNotNullOfOrNull { (root, key) ->
            runCatching { Advapi32Util.registryGetStringValue(root, key, "pv") }.getOrNull()?.takeIf { it.isNotBlank() && it != "0.0.0.0" }
        }
    }

    /** Whether Windows apps use the dark theme (Settings > Personalization > Colors), or null if it cannot be read. */
    override fun appsDark(): Boolean? = runCatching {
        Advapi32Util.registryGetIntValue(
            WinReg.HKEY_CURRENT_USER,
            "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
            "AppsUseLightTheme",
        ) == 0
    }.getOrNull()

    /**
     * Fonts that come with Windows 10 and 11.
     *
     * Microsoft YaHei has the Chinese and Japanese letters, Malgun Gothic the Korean ones, Segoe UI the Hebrew and Arabic ones.
     */
    override fun fallbackFonts(): List<SystemFont> {
        val folder = Path.of(System.getenv("SystemRoot") ?: "C:/Windows", "Fonts")
        return listOf("msyh.ttc" to "msyhbd.ttc", "malgun.ttf" to "malgunbd.ttf", "segoeui.ttf" to "segoeuib.ttf")
            .map { (regular, bold) -> SystemFont(folder.resolve(regular), folder.resolve(bold)) }
            .filter { Files.exists(it.regular) && Files.exists(it.bold) }
    }

    override fun dataDirectory(): Path = DesktopConfig.appDirectory()

    // The frozen helper (PyInstaller --onedir) the image ships in helper\ beside ChairPlay.exe.
    override fun usbGpsHelper(): Path? =
        DesktopConfig.appDirectory().resolve("helper").resolve("usbgps.exe").takeIf { Files.isRegularFile(it) }

    /** Windows' own message box, for when no app window can show the failure. */
    override fun showError(text: String) {
        Native.load("user32", MessageBoxes::class.java).MessageBoxW(null, WString(text), WString("ChairPlay"), MB_ICONERROR or MB_SETFOREGROUND)
    }

    /** The default browser's own start, through the shell. */
    override fun openInBrowser(url: String) {
        val result = Shell32.INSTANCE.ShellExecute(null, "open", url, null, null, WinUser.SW_SHOWNORMAL)
        // ShellExecute answers a number above 32 when it started something, an error code otherwise.
        val code = result?.toLong() ?: 0
        check(code > 32) { "ShellExecute failed ($code)" }
    }

    /**
     * A web address goes through url.dll, which hands it to the browser whole; anything else goes to explorer.exe.
     *
     * explorer.exe opens Documents for a web address with a query. It opens a Settings address on its page.
     */
    override fun openCommand(target: String): List<String> =
        if (target.startsWith("https://") || target.startsWith("http://")) listOf("rundll32.exe", "url.dll,FileProtocolHandler", target)
        else listOf("explorer.exe", target)

    override fun textFileCommand(file: Path): List<String> = listOf("notepad.exe", file.toString())

    override fun systemPage(page: SystemPage): String = when (page) {
        SystemPage.BLUETOOTH -> "ms-settings:bluetooth"
        SystemPage.WIFI -> "ms-settings:network-wifi"
        SystemPage.FIREWALL -> "windowsdefender://network/"
        SystemPage.FIREWALL_RULES -> Path.of(System.getenv("SystemRoot") ?: "C:/Windows", "System32", "wf.msc").toString()
        SystemPage.LOCATION -> "ms-settings:privacy-location"
        // Apple Devices from Microsoft Store, by its app ID: its usbmux runs while the app does.
        SystemPage.APPLE_DEVICES -> "shell:AppsFolder\\AppleInc.AppleDevices_nzyj5cx40ttqa!App"
    }

    private interface MessageBoxes : Library {
        fun MessageBoxW(window: Pointer?, text: WString, caption: WString, type: Int): Int
    }

    private companion object {
        const val MB_ICONERROR = 0x10
        const val MB_SETFOREGROUND = 0x10000
    }
}
