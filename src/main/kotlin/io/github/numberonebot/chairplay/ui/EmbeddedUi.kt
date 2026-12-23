package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.media.WindowChild

/**
 * A system web view inside a window, as the UI needs it. Every call comes on the window's thread, whose message loop
 * also runs the view's. Windows has WebView2; a macOS WKWebView in an NSWindow fits behind the same calls.
 */
interface WebViewBackend {
    /** Creates the view, hidden, as a child of [parent]; throws with the reason when there is no web view to have. */
    fun create(parent: Long): Long
    fun navigate(view: Long, url: String)

    /** Covers the parent's client area from its top-left corner, in pixels. */
    fun setBounds(view: Long, width: Int, height: Int)
    fun setVisible(view: Long, visible: Boolean)

    /** Whether the page draws; a view that does not stops its work, and shows its last frame as it draws again. */
    fun setRendering(view: Long, on: Boolean) {}

    /** Gives the page the keyboard. */
    fun focus(view: Long)

    /** Gives the window itself, and so CarPlay, the keyboard. */
    fun focusParent(parent: Long)

    /** Whether the window itself has the keyboard rather than the page. */
    fun parentHasFocus(parent: Long): Boolean

    /** Whether the page, or any window inside [parent], has the keyboard. */
    fun pageHasFocus(parent: Long): Boolean

    /** Whether [parent] is the window in front, the one the system's keyboard goes to (the focus above is per thread). */
    fun parentInFront(parent: Long): Boolean

    /** Whether a mouse button is down. */
    fun mouseHeld(): Boolean
    fun destroy(view: Long)
}

class WebViewUnavailable(message: String) : Exception(message)

/**
 * The web UI as a window's [WindowChild]: it covers the window while [showsUi] says so, else CarPlay shows.
 *
 * While it covers the window ([covers]) it has the keyboard; hidden, CarPlay's picture takes the keys.
 * [backend] is made in [attach], or in the first layout once [ready], on the window's thread. Without one (no WebView2 runtime, no DLL), [url] opens
 * in the default browser and the log says why. [onEmbedded] hears which of the two it is.
 *
 * Without [takesKeyboard] (the controls window) the window keeps the keyboard, so its keys stay CarPlay's.
 * A click on the page takes the keyboard. The window takes it back at the first layout with the mouse button up,
 * so a button held on the page is not released. The page never keeps it: its keys would go nowhere or move its focus.
 */
class EmbeddedUi(
    private val url: String,
    private val showsUi: () -> Boolean,
    private val backend: () -> WebViewBackend,
    /** Opens [url] when there is no web view to have; null leaves the window empty. */
    private val openBrowser: ((String) -> Unit)?,
    private val log: (String) -> Unit,
    private val onEmbedded: (Boolean) -> Unit,
    private val takesKeyboard: Boolean = true,
    private val ready: () -> Boolean = { true },
    private val now: () -> Long = System::nanoTime,
) : WindowChild {
    private var web: WebViewBackend? = null
    private var parent = 0L
    private var view = 0L
    private var width = -1
    private var height = -1
    private var visible = false
    private var rendering = false
    private var hiddenAt = 0L
    private var opened = false

    override fun attach(nativeWindow: Long) {
        parent = nativeWindow
        open()
    }

    private fun open() {
        if (opened || !ready()) return
        opened = true
        try {
            val made = backend()
            view = made.create(parent)
            made.navigate(view, url)
            web = made
        } catch (error: Throwable) {
            // A missing DLL is an UnsatisfiedLinkError; nothing here may take the window down.
            if (error is VirtualMachineError) throw error
            val reason = error.message ?: error.javaClass.simpleName
            onEmbedded(false)
            val browser = openBrowser
            if (browser == null) {
                log("the page cannot show in the window ($reason)")
                return
            }
            log("the UI cannot show in the window ($reason); opening it in the default browser: $url")
            runCatching { browser(url) }.onFailure { log("could not open the browser: $it") }
            return
        }
        onEmbedded(true)
    }

    override val covers: Boolean get() = showsUi()

    override val hasKeyboard: Boolean get() = web?.let { it.pageHasFocus(parent) && it.parentInFront(parent) } == true

    override fun layout(width: Int, height: Int) {
        open()
        val made = web ?: return
        if (width != this.width || height != this.height) {
            this.width = width
            this.height = height
            made.setBounds(view, width, height)
        }
        val show = covers
        val changed = place(made, show)
        if (!takesKeyboard) {
            if (made.pageHasFocus(parent) && !made.mouseHeld()) made.focusParent(parent)
            return
        }
        if (changed) {
            if (show) made.focus(view) else made.focusParent(parent)
        } else if (show && made.parentHasFocus(parent)) {
            made.focus(view)
        }
    }

    /**
     * Shows or hides the view; true when that changed.
     *
     * A view shows its last frame again as it comes back, so it keeps drawing for [DRAWS_HIDDEN_NANOS] after hiding.
     * That frame is then what the page drew next, not an old screen that flashes as the settings open.
     */
    private fun place(made: WebViewBackend, show: Boolean): Boolean {
        if (show && !rendering) {
            rendering = true
            made.setRendering(view, true)
        }
        val changed = show != visible
        if (changed) {
            visible = show
            if (!show) hiddenAt = now()
            made.setVisible(view, show)
        }
        if (!show && rendering && now() - hiddenAt >= DRAWS_HIDDEN_NANOS) {
            rendering = false
            made.setRendering(view, false)
        }
        return changed
    }

    private companion object {
        const val DRAWS_HIDDEN_NANOS = 500_000_000L
    }

    override fun detach() {
        val made = web ?: return
        web = null
        made.destroy(view)
    }
}
