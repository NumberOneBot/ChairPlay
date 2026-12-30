package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.WindowPlacement
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.withPixels
import io.github.numberonebot.chairplay.input.PointerEvent
import io.github.numberonebot.chairplay.input.Size
import io.github.numberonebot.chairplay.platform.Platforms
import io.github.numberonebot.chairplay.platform.WindowHooks
import org.lwjgl.glfw.GLFW.*
import java.awt.image.BufferedImage
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * The CarPlay screen in a GLFW window.
 *
 * GLFW wants its window and event loop on one thread (the main one), so [run] owns that thread until the window
 * closes. Other threads only call [show] and [close]. [show] leaves the newest frame in an [AtomicReference] and
 * wakes the loop. A frame that arrives while the previous one is still being drawn replaces it: nothing queues,
 * latency stays one frame. Each frame is released exactly once, by whichever side takes it out of [latest].
 * That is [show] for a frame replaced unseen, or the GL thread once the upload has copied the planes into textures.
 *
 * The window opens [width] x [height] where Windows puts it, or at [placement] when that is still on a monitor,
 * and hands where it was to [onPlacement] when it closes. Several windows share one loop through [runWindows].
 * This class is what any thread may call; the GL thread's side, which applies it all, is [WindowLoop].
 */
class VideoWindow(
    internal val width: Int,
    internal val height: Int,
    internal val placement: WindowPlacement? = null,
    internal val title: String = "ChairPlay",
    /** The picture's shape: the window keeps it while resized and opens with it; null resizes freely. */
    internal var aspect: WindowSize? = null,
    /** False keeps the window at its size: no resizing by its edges, no maximize button. */
    internal val resizable: Boolean = true,
    /** The smallest size its edges can be dragged to, before Windows' display scale; null leaves it to Windows. */
    internal var minSize: WindowSize? = null,
    /** False when [minSize] is in screen pixels already, for a window with no page to scale with the display. */
    internal val minScales: Boolean = true,
    /** True makes the close button hide the window, which [setShown] brings back, instead of closing it. */
    internal val hideOnClose: Boolean = false,
    /** Whether the window shows as it opens; one that does not waits for [setShown]. */
    shown: Boolean = true,
    /**
     * True when [width] and [height] are a page's, in the web view's pixels. The window opens at them times the
     * monitor's display scale, follows it to a monitor of another scale, and takes back only its place.
     */
    internal val pageSized: Boolean = false,
    /** The picture it shows, in its pixels: [minSize] never keeps the window above it, so it can always show it 1:1. */
    stream: WindowSize? = null,
    /** True moves the window by a press anywhere on it, as by its title bar; it then gets no left-button clicks. */
    internal val dragAnywhere: Boolean = false,
    internal val hooks: WindowHooks = Platforms.current.windowHooks,
) : Closeable {
    /** The picture it shows, as it opened with it or took the shape and size of since ([setStream]), on the GL thread. */
    @Volatile
    var stream: WindowSize? = stream
        internal set

    /** The height over the width of [stream]'s pixels, as the iPhone draws it for a game's screen; 1 for square ones. */
    @Volatile
    internal var pixelAspect = 1.0

    /** [stream] in the shape it shows with: the window's own shape and Actual size. */
    val shownStream: WindowSize? get() = stream?.withPixels(pixelAspect)

    internal class StreamRequest(val size: WindowSize, val pixelAspect: Double)
    internal val streamRequest = AtomicReference<StreamRequest?>()
    internal val minRequest = AtomicReference<WindowSize?>()
    internal val latest = AtomicReference<DecodedFrame?>()
    internal val closing = AtomicBoolean()
    val commands = WindowCommands(::wake, hooks)
    fun toggleFullscreen() = commands.toggleFullscreen()
    internal val screenshotRequest = AtomicReference<((BufferedImage) -> Unit)?>()
    internal val titles = WindowTitle()
    internal val shownRequest = AtomicReference<Boolean?>()
    internal val resizeRequest = AtomicReference<WindowSize?>()
    internal val keepsShapeRequest = AtomicReference<Boolean?>()
    internal val clearRequest = AtomicBoolean()

    /** Safe from any thread: drops the picture shown, the window black until the next one, as a session ends. */
    fun clearPicture() {
        clearRequest.set(true)
        wake()
    }

    /** Runs on the GL thread when the client area takes another size, minimized aside. */
    @Volatile
    var onResize: (Size) -> Unit = {}

    /** A safe area to frame (insets in the picture's pixels) until [until] on System.nanoTime's clock. */
    internal class FrameRequest(val top: Int, val bottom: Int, val left: Int, val right: Int, val until: Long, val of: Size?)

    @Volatile
    internal var frame: FrameRequest? = null

    /**
     * Safe from any thread: frames the picture's safe area in green dots for [millis], over the picture or the HUD.
     * The insets are in the pixels of a frame [of] that size, the picture's own when null.
     */
    fun showFrame(top: Int, bottom: Int, left: Int, right: Int, millis: Long = 1_000, of: Size? = null) {
        frame = FrameRequest(top, bottom, left, right, System.nanoTime() + millis * 1_000_000, of)
        wake()
        // One more pass when it is due to go.
        Thread({ Thread.sleep(millis + 20); wake() }, "frame-end").apply { isDaemon = true }.start()
    }

    /**
     * Safe from any thread: the picture is [size] from now on, as a connection with another display size brings,
     * its pixels [pixelAspect] times as high as wide.
     *
     * The window takes its shape, if it keeps one, and its smallest size. A window showing the old picture 1:1 goes
     * to the new one's size; another keeps its width. [min] replaces the smallest size, for a minimum that follows
     * the picture's shape.
     */
    fun setStream(size: WindowSize, min: WindowSize? = null, pixelAspect: Double = 1.0) {
        minRequest.set(min)
        streamRequest.set(StreamRequest(size, pixelAspect))
        wake()
    }

    /** Safe from any thread: gives the client area [width] x [height] screen pixels, a maximized window restored first. */
    fun resizeTo(width: Int, height: Int) {
        resizeRequest.set(WindowSize(width, height))
        wake()
    }

    /** Whether the window is on screen rather than hidden by its close button or by [setShown]. */
    @Volatile
    var visible = shown
        internal set

    /** Runs on the GL thread when the window shows or hides. */
    @Volatile
    var onVisibility: (Boolean) -> Unit = {}

    /** Safe from any thread: shows or hides the window on the next loop pass; a shown one comes to the front. */
    fun setShown(shown: Boolean) {
        shownRequest.set(shown)
        wake()
    }

    /** What the window shows: [overlay] on black (the AltScreen's HUD), or the picture of the iPhone's view [key]. */
    internal data class View(val hud: Boolean, val key: Any?)

    @Volatile
    internal var view = View(false, null)
    // What to do once the window is black on the view wanted: ask the iPhone for it; true if it drew it already.
    internal val onBlack = AtomicReference<(() -> Boolean)?>()

    /** Whether the window shows (or is going over to) [overlay] on black instead of the picture: the AltScreen's HUD. */
    val hud: Boolean get() = view.hud

    /**
     * Safe from any thread: shows the HUD ([hud]) or the iPhone's view [key], through black when that changes.
     *
     * [onBlack] runs once the window is black, on a thread of its own, to ask the iPhone for the view. The iPhone
     * starts drawing it only then, so nothing of the change shows. The window stays black until the view's pictures
     * are in, unless [hud] needs none or [onBlack] says the iPhone drew the view already. Unchanged, [onBlack] runs
     * at once. [log] tells the waits.
     */
    fun showView(hud: Boolean, key: Any? = null, onBlack: () -> Boolean = { false }) {
        // Under the HUD the iPhone's view is not seen: changing it is no change of what shows.
        this.onBlack.set(onBlack)
        view = View(hud, if (hud) null else key)
        wake()
    }

    /** The window's own lines in the app's log. */
    @Volatile
    var log: (String) -> Unit = {}
    internal val reveal = RevealGate(log = { log(it) })

    /** What [hud] shows; set before [runWindows]. */
    var overlay: WindowOverlay? = null

    /** Drawn over whatever the window shows, the picture or [overlay]: the GPS car's gauges; set before [runWindows]. */
    var topLayer: WindowOverlay? = null

    /** A native view over the picture (the web UI), laid out with the window; set before [runWindows]. */
    var child: WindowChild? = null

    /** Safe from any thread: draws the window again, as the HUD does when its data changes. */
    fun repaint() = wake()
    // GLFW rejects glfwPostEmptyEvent outside init..terminate, which frames and close() can fall outside of.
    internal val running = AtomicBoolean()

    /**
     * Runs on the GL thread when a window that hides on its close button is asked to close from outside the app
     * (taskkill without /F). That asks the app to end; the close button and Alt+F4 only hide it.
     */
    @Volatile
    var onOutsideClose: () -> Unit = {}

    /** Asked on the GL thread when the user closes a window without [hideOnClose]: true keeps it open. */
    @Volatile
    var staysOnClose: () -> Boolean = { false }

    /** Runs on the GL thread as the window closes, with its last place and restored size. */
    @Volatile
    var onPlacement: (WindowPlacement) -> Unit = {}

    /** Runs on the GL thread after a frame has been swapped to the screen. */
    @Volatile
    var onFrameShown: () -> Unit = {}

    /**
     * Receives left-button mouse samples on the GL thread, in framebuffer pixels (the space the picture is
     * letterboxed in). With [framebufferSize] and [pictureSize] that is all the mapping to the screen needs.
     */
    @Volatile
    internal var inputHandler: (PointerEvent) -> Unit = {}

    @Volatile
    var framebufferSize = Size(0, 0)
        internal set

    /** Size of the newest frame on screen, its pixels in their shape; zero until the first one. */
    @Volatile
    var pictureSize = Size(0, 0)
        internal set

    fun setInputHandler(handler: (PointerEvent) -> Unit) { inputHandler = handler }

    /** Receives GLFW key codes, actions (press, repeat, release) and modifier bits on the GL thread. */
    @Volatile var keyHandler: (key: Int, action: Int, mods: Int) -> Unit = { _, _, _ -> }
    @Volatile var characterHandler: (Int) -> Unit = {}
    @Volatile var focusChanged: (Boolean) -> Unit = {}

    /** Safe from any thread: the window resizes only with its picture's shape, taking it at once, or freely. */
    fun setKeepsShape(keeps: Boolean) {
        keepsShapeRequest.set(keeps)
        wake()
    }

    /** Receives the vertical scroll offset GLFW reports, on the GL thread. */
    @Volatile
    var scrollHandler: (dy: Double) -> Unit = {}

    fun show(frame: DecodedFrame) {
        latest.getAndSet(frame)?.release()
        wake()
    }

    /**
     * Safe from any thread: hands the picture on screen, at the size the iPhone sent it, to [onImage] on a thread of
     * its own. Nothing happens before the first picture.
     */
    fun screenshot(onImage: (BufferedImage) -> Unit) {
        screenshotRequest.set(onImage)
        wake()
    }

    /** Safe from any thread: GLFW sets a title on the main thread only, so the next loop pass applies it. */
    fun setTitle(title: String) {
        titles.base(title)
        wake()
    }

    /** Safe from any thread; [run] then returns and releases the window. */
    override fun close() {
        closing.set(true)
        wake()
    }

    private fun wake() {
        if (running.get()) glfwPostEmptyEvent()
    }

    /** Creates the window and draws until it is closed by the user or by [close]. Call on the main thread. */
    fun run() = runWindows(this)

    /** The smallest client area the window takes, in screen pixels, with the monitor's scale; zero without a limit. */
    @Volatile
    var minimumSize = Size(0, 0)
        internal set

    // Last, so every field it reads is set.
    private val loop = WindowLoop(this)

    internal fun open() = loop.open()
    internal fun step() = loop.step()
    internal fun dispose() = loop.dispose()
    internal val animating: Boolean get() = loop.animating
}
