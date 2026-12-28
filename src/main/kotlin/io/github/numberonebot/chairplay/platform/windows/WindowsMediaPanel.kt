package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import io.github.numberonebot.chairplay.PanelTrack
import io.github.numberonebot.chairplay.log
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors

/**
 * The CarPlay window in Windows' media panel (System Media Transport Controls), through the desktop UI DLL.
 *
 * The track shows over the volume flyout, in quick settings and on the lock screen (media_panel.cc).
 * Its previous, play/pause and next buttons press the controls window's. The cover goes through a file Windows reads.
 */
internal class WindowsMediaPanel private constructor(private val handle: Pointer, private val pressed: Pressed) {
    private interface Pressed : Callback {
        fun invoke(button: Int)
    }

    private interface Api : Library {
        fun cpw_media_open(hwnd: Pointer, pressed: Pressed, handle: PointerByReference): Int
        fun cpw_media_update(handle: Pointer, title: WString, artist: WString, album: WString, playing: Int, cover: WString?): Int
        fun cpw_media_clear(handle: Pointer): Int
    }

    private val cover: Path = Files.createTempDirectory("chairplay-cover").resolve("cover.jpg")
    private var coverOf: Any? = null

    /**
     * Shows [track], or with null takes the window out of the panel.
     *
     * Runs on a thread of its own, as Windows reads the cover file.
     */
    fun show(track: PanelTrack?) = worker.execute {
        val result = if (track == null) api.cpw_media_clear(handle) else {
            val image = track.cover?.let { art ->
                if (coverOf !== art) runCatching { Files.write(cover, art.bytes) }.onSuccess { coverOf = art }
                WString(cover.toString()).takeIf { coverOf === art }
            }
            api.cpw_media_update(handle, WString(track.title), WString(track.artist), WString(track.album), if (track.playing) 1 else 0, image)
        }
        if (result < 0) log("media panel: HRESULT 0x${result.toUInt().toString(16)}")
    }

    companion object {
        private val api: Api by lazy {
            val dll = WindowsWebView.library() ?: error("chairplay_webview.dll was not found")
            Native.load(dll.absolutePath, Api::class.java)
        }
        private val worker = Executors.newSingleThreadExecutor { Thread(it, "media-panel").apply { isDaemon = true } }

        // Windows' SystemMediaTransportControlsButton: Play 0, Pause 1, Next 6, Previous 7.
        private val ACTIONS = mapOf(0 to "media.playpause", 1 to "media.playpause", 6 to "media.next", 7 to "media.previous")

        /** The panel for the window [hwnd], or null when Windows gives none. */
        fun open(hwnd: Long, pressed: (String) -> Unit): WindowsMediaPanel? {
            val callback = object : Pressed {
                override fun invoke(button: Int) {
                    log("media panel: Windows pressed button $button")
                    ACTIONS[button]?.let { action -> runCatching { pressed(action) }.onFailure { log("media panel button: $it") } }
                }
            }
            val opened = PointerByReference()
            val result = runCatching { api.cpw_media_open(Pointer(hwnd), callback, opened) }
                .getOrElse { return null.also { _ -> log("media panel: $it") } }
            if (result < 0) return null.also { log("media panel not opened: HRESULT 0x${result.toUInt().toString(16)}") }
            log("media panel: the CarPlay window shows its track there")
            return WindowsMediaPanel(opened.value, callback)
        }
    }
}
