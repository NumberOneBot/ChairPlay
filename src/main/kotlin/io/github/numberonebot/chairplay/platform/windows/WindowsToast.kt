package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.WString
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Shell32
import com.sun.jna.platform.win32.WinReg
import io.github.numberonebot.chairplay.CallNotice
import io.github.numberonebot.chairplay.notifications.IphoneNotice
import io.github.numberonebot.chairplay.update.UpdateToast
import java.nio.file.Files
import java.nio.file.Path

/**
 * A Windows toast from the desktop UI DLL: bottom right, takes no focus, goes by itself.
 *
 * Do not disturb and game mode hold it like any other.
 * The app's ID is registered under HKCU, which an unpackaged app needs for a toast,
 * so a deploy without the installer's shortcut shows it too.
 * Its buttons and body open web pages by protocol activation, which works whether ChairPlay runs or not.
 * The app is not told about those clicks.
 */
internal object WindowsToast {
    private const val APP_ID = "NumberOneBot.ChairPlay"

    private interface Api : Library {
        fun cpw_toast(appId: WString, name: WString, icon: WString?, xml: WString): Int
        fun cpw_toast_tagged(appId: WString, name: WString, icon: WString?, xml: WString, tag: WString, group: WString, popup: Int): Int
        fun cpw_toast_remove(appId: WString, tag: WString, group: WString): Int
    }

    // Call notices share a group, tagged by call; iPhone notifications have another, tagged by ANCS UID.
    private const val CALLS = "calls"
    private const val IPHONE = "iphone"

    private val api: Api by lazy {
        val dll = WindowsWebView.library() ?: error("chairplay_webview.dll was not found")
        Native.load(dll.absolutePath, Api::class.java)
    }

    // The icon beside ChairPlay.exe; a run through java.exe has none, and Windows draws its own.
    private fun icon(): WString? = ProcessHandle.current().info().command().map { Path.of(it).resolveSibling("ChairPlay.ico") }
        .filter(Files::isRegularFile).map { WString(it.toString()) }.orElse(null)

    /**
     * Gives the process the toasts' app ID; call it before any window opens.
     *
     * Then Windows' media panel names it ChairPlay with its icon, not "Unknown app".
     * The taskbar also groups its windows under the installer's shortcuts, which carry the same ID.
     */
    fun claimAppId() {
        val key = "Software\\Classes\\AppUserModelId\\$APP_ID"
        Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, key)
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, "DisplayName", "ChairPlay")
        icon()?.let { Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, "IconUri", it.toString()) }
        Shell32.INSTANCE.SetCurrentProcessExplicitAppUserModelID(WString(APP_ID))
    }

    fun show(toast: UpdateToast) =
        checked(api.cpw_toast(WString(APP_ID), WString("ChairPlay"), icon(), WString(toastXml(toast))))

    /**
     * Registers chairplay: links, used by the call buttons, under HKCU once per run; the uninstaller removes them.
     *
     * A link opens ChairPlay.exe, which hands it to the running copy.
     * A development run through java.exe has no exe to name.
     */
    private val links: Unit by lazy {
        val exe = ProcessHandle.current().info().command().orElse("")
        if (!exe.endsWith("ChairPlay.exe", ignoreCase = true)) return@lazy
        val key = "Software\\Classes\\chairplay"
        Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, "$key\\shell\\open\\command")
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, "", "URL:ChairPlay")
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, "URL Protocol", "")
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, "$key\\shell\\open\\command", "", "\"$exe\" \"%1\"")
    }

    /** [notice] by its call's tag, replacing the one before for that call; shown on screen only with its popup. */
    fun show(notice: CallNotice) {
        // A registry refusal leaves the buttons dead, not the notice.
        runCatching { links }
        checked(api.cpw_toast_tagged(
            WString(APP_ID), WString("ChairPlay"), icon(), WString(callXml(notice)), WString(notice.tag.take(64)), WString(CALLS),
            if (notice.popup) 1 else 0,
        ))
    }

    /** An iPhone notification by its UID, replacing the one before with it; shown on screen only with its popup. */
    fun show(notice: IphoneNotice) = checked(api.cpw_toast_tagged(
        WString(APP_ID), WString("ChairPlay"), icon(), WString(iphoneXml(notice)), WString(notice.uid.toString()), WString(IPHONE),
        if (notice.popup) 1 else 0,
    ))

    /** Takes the iPhone's notification [uid] out of the notification center. */
    fun removeIphoneNotice(uid: Long) = checked(api.cpw_toast_remove(WString(APP_ID), WString(uid.toString()), WString(IPHONE)))

    private fun checked(result: Int) = check(result >= 0) { "Windows toast failed (HRESULT 0x${result.toUInt().toString(16)})" }
}

/** An iPhone notification in Windows' toast schema: its title (its app's name when it has none), message, and app. */
internal fun iphoneXml(notice: IphoneNotice): String {
    fun esc(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    val texts = listOf(notice.title.ifBlank { notice.app }, notice.message).filter(String::isNotBlank)
        .joinToString("") { "<text>${esc(it)}</text>" }
    return """<toast><visual><binding template="ToastGeneric">$texts""" +
        """<text placement="attribution">${esc(notice.app)}</text></binding></visual></toast>"""
}

/**
 * A call's notice in Windows' toast schema: its title and lines.
 *
 * A ringing call's pop-up has Answer and Decline buttons that open chairplay: links.
 * It uses the call scenario, so it stays on screen until a button is chosen or the call moves on.
 * It is silent, as the iPhone already rings.
 */
internal fun callXml(notice: CallNotice): String {
    fun esc(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    val texts = notice.texts().joinToString("") { "<text>${esc(it)}</text>" }
    if (!notice.buttons) return """<toast><visual><binding template="ToastGeneric">$texts</binding></visual></toast>"""
    // Coloured as a phone's: Answer green, Decline red (Windows 11; an older Windows draws them plain).
    val actions = listOf(Triple("Answer", "call/answer", "Success"), Triple("Decline", "call/decline", "Critical"))
        .joinToString("") { (label, path, style) ->
            """<action content="$label" activationType="protocol" arguments="chairplay:$path" hint-buttonStyle="$style"/>"""
        }
    return """<toast scenario="incomingCall" useButtonStyle="true"><visual><binding template="ToastGeneric">$texts</binding></visual>""" +
        """<actions>$actions</actions><audio silent="true"/></toast>"""
}

/** [toast] in Windows' toast schema (ToastGeneric), its buttons and body opening their pages by protocol. */
internal fun toastXml(toast: UpdateToast): String {
    fun esc(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    val texts = listOfNotNull(toast.title, toast.body).joinToString("") { "<text>${esc(it)}</text>" }
    val actions = toast.buttons.joinToString("") { (label, url) ->
        """<action content="${esc(label)}" activationType="protocol" arguments="${esc(url)}"/>"""
    }
    return """<toast activationType="protocol" launch="${esc(toast.open)}"><visual><binding template="ToastGeneric">""" +
        """$texts<text placement="attribution">${esc(toast.attribution)}</text></binding></visual>""" +
        "<actions>$actions</actions></toast>"
}
