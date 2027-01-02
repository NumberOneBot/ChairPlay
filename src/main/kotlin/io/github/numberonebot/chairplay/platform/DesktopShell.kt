package io.github.numberonebot.chairplay.platform

import java.nio.file.Path

/** The system pages the app links to. */
internal enum class SystemPage { BLUETOOTH, WIFI, FIREWALL, FIREWALL_RULES, LOCATION, APPLE_DEVICES }

/** One of the system's fonts, as its regular and its bold file. */
internal class SystemFont(val regular: Path, val bold: Path)

/** Facts about the desktop, and what the app asks the desktop to show. */
internal interface DesktopShell {
    /** The system's name and version for the details of a report, such as "Windows 11 24H2 (build 26300)". */
    fun systemName(): String

    /** The installed WebView2 runtime's version, which shows the settings page, or null when none is found. */
    fun webViewVersion(): String? = null

    /** Whether the system's apps use the dark theme, or null if it cannot be read. */
    fun appsDark(): Boolean?

    /** The system's fonts with Chinese, Japanese and Korean letters, in the order to look a letter up. */
    fun eastAsianFonts(): List<SystemFont> = emptyList()

    /** The app folder, where the settings, keys and pairings live. */
    fun dataDirectory(): Path

    /** Shows [text] in the system's own message box, for when no app window can show it. */
    fun showError(text: String)

    /** Opens [url] in the default browser; throws when nothing opened. */
    fun openInBrowser(url: String)

    /** The command that has the system open [target]: a folder, a web address, or a system page. */
    fun openCommand(target: String): List<String>

    /** The command that opens [file] in a text editor. */
    fun textFileCommand(file: Path): List<String>

    /** What [openCommand] takes to open [page]; null where the system has no such page. */
    fun systemPage(page: SystemPage): String?

    /** The USB GPS helper program the app's image ships (helper/ beside the app), or null when it has none. */
    fun usbGpsHelper(): Path? = null
}
