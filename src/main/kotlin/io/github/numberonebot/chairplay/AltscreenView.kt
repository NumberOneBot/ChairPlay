package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.carplay.AREA_MOVE_SETTLE_MILLIS
import io.github.numberonebot.chairplay.carplay.AltscreenAreaMove
import io.github.numberonebot.chairplay.carplay.altscreenCommand
import io.github.numberonebot.chairplay.carplay.altscreenUrl
import io.github.numberonebot.chairplay.config.ALTSCREEN_MIN_WIDTH
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.altscreenTitle
import io.github.numberonebot.chairplay.config.drawnView
import io.github.numberonebot.chairplay.config.fittedTo
import io.github.numberonebot.chairplay.config.hudShowsSession
import io.github.numberonebot.chairplay.data.PhoneDataBus
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.drive.GaugeDemo
import io.github.numberonebot.chairplay.drive.GaugeMotion
import io.github.numberonebot.chairplay.drive.GaugePainter
import io.github.numberonebot.chairplay.hud.HudDemo
import io.github.numberonebot.chairplay.hud.HudPainter
import io.github.numberonebot.chairplay.hud.HudState
import io.github.numberonebot.chairplay.hud.HudView
import io.github.numberonebot.chairplay.hud.hudState
import io.github.numberonebot.chairplay.hud.smallWellScale
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.saveScreenshot
import io.github.numberonebot.chairplay.phone.AltscreenCards
import io.github.numberonebot.chairplay.phone.AltscreenContent
import io.github.numberonebot.chairplay.phone.PhoneLink
import io.github.numberonebot.chairplay.session.AltscreenUi
import java.nio.file.Path
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Decides what the AltScreen [window] shows and tells the iPhone.
 *
 * It covers the HUD or one of the iPhone's views, the turn card's place, each view's area of the frame, and the HUD
 * demos. Every view change runs on [touchSender], like the session's own sends. [active] is the running session;
 * [changed] tells the controls window's page that the view changed.
 */
internal class AltscreenView(
    private val dir: Path,
    config: DesktopConfig,
    private val window: VideoWindow,
    private val touchSender: ExecutorService,
    private val active: () -> PhoneLink?,
    private val changed: () -> Unit,
) {
    /**
     * The AltScreen settings as the last connection read them; null while altscreen.enabled is off.
     * Each connection reads them again on the touch thread, like every view change.
     */
    val settings = AtomicReference(config.altscreen)

    /** Whether the AltScreen is on, as the last connection had it. */
    val on: Boolean get() = settings.get() != null

    /** What the AltScreen is set to show; null while it is off. */
    @Volatile
    var content: AltscreenContent? = config.altscreen?.content
        private set

    @Volatile private var cards = config.altscreen?.cards ?: AltscreenCards.TOP

    // The view the iPhone has settled on drawing, also under a kept HUD; null for none, a new stream, or a move.
    @Volatile private var drawing: String? = null
    // The iPhone view picked last: F11 switches between it and the HUD.
    @Volatile private var mapView = config.altscreen?.content?.takeIf { it != AltscreenContent.HUD } ?: AltscreenContent.MAP_CARD

    /**
     * The HUD demo playing (HudDemo) and its kind ("maneuvers" or "lanes").
     *
     * CHAIRPLAY_HUD_DEMO starts one; the Experiments page plays and stops them. While one plays, the HUD shows its route.
     */
    val hudDemo = AtomicReference<Pair<String, HudDemo.Running>?>(null)

    /** Set once the UI exists, so the settings screen hears when a connection turns the AltScreen on or off. */
    var onWindowsChanged: () -> Unit = {}

    // Tells the iPhone what the AltScreen shows: its view while the window is seen, else nothing (stopUI).
    private val ui = AltscreenUi()

    // The view areas (altscreen.<view>.area and .safe.*): the count declared, the settings they came from, each view's
    // area, and CarPlay's current one. Each connection and new stream starts in the first area (initialViewArea).
    // Every part is declared, so a part saved while CarPlay runs is one the iPhone already knows.
    private val areaCount = AtomicInteger(config.altscreenAreaCount)
    private val declared = AtomicReference(config)
    private val areaFor = AtomicReference<(AltscreenContent) -> Int>(config::altscreenAreaFor)
    private val currentArea = AtomicInteger(0)
    private val areaTimer = Executors.newSingleThreadScheduledExecutor { Thread(it, "view-area").apply { isDaemon = true } }

    init {
        settings.get()?.let { log("altscreen ${it.size.width}x${it.size.height} px, starting with ${it.content.key}") }
        window.log = { log("altscreen $it") }
        // No session yet: show the HUD's waiting line, whatever view is set for later.
        window.showView(true)
    }

    /**
     * Brings everything in line with the current view, on the touch thread.
     *
     * That is the HUD or the iPhone's picture, the cluster URL asked of [session], the title, the view saved for the
     * next start, and the controls window's page. A view in another area than CarPlay's moves there first. We ask for
     * it only after the move, because asked mid-move it stays blurred.
     */
    fun show(session: PhoneLink?) {
        val alt = settings.get() ?: return
        val content = content ?: return
        val cards = cards
        // Without a session there is no picture to show: the HUD says where the connection stands instead.
        val hud = content == AltscreenContent.HUD || hudDemo.get() != null || session == null
        // The iPhone draws a view only while it is seen, not with the window closed, and under the HUD only if kept.
        val drawn = drawnView(content, mapView, hud, alt.streamUnderHud).takeIf { session != null }
        val seen = drawn != null && window.visible
        val url = altscreenUrl(drawn ?: content, cards)
        val area = areaFor.get()(drawn ?: content)
        if (session != null && seen && area != currentArea.get()) {
            val move = AltscreenAreaMove(
                count = areaCount::get,
                send = { command ->
                    altscreenCommand(session, command).also { log("altscreen view area $area of ${areaCount.get()} for ${content.key} sent=$it") }
                },
                showView = { showAfterMove(session) },
            )
            if (move(area)) {
                currentArea.set(area)
                drawing = null
                // From the HUD, go black at once and wait for the view the move asks for later.
                if (window.hud && !hud) window.showView(false, seen)
                return
            }
        }
        // To or from the HUD, or while unseen, the window goes black before we ask for the view, until it arrives.
        // Between its own views the iPhone blurs from one to the next itself. Then the key leaves the URL out,
        // so the window asks at once and keeps showing the stream.
        window.showView(hud, seen) {
            val sent = session?.cluster?.let { ui.tell(it, url, seen, key = session) }
            // A view stopped leaves no picture to come back to: the next one waits on black for the iPhone's.
            if (!seen) window.clearPicture()
            if (session != null) log("altscreen ${content.key}, cards ${cards.key}: $url ${if (seen) "showUI" else "stopUI"} sent=$sent")
            window.setTitle(altscreenTitle(alt.size, content, cards) + if (sent == false) " · Not sent" else "")
            val alreadyDrawn = seen && drawing == url
            drawing = if (seen) url else null
            alreadyDrawn
        }
        changed()
    }

    /** Shows the view again on the touch thread once the area move has settled ([AREA_MOVE_SETTLE_MILLIS]). */
    private fun showAfterMove(session: PhoneLink) {
        val showAgain = Runnable {
            // The touch thread refuses work once it has shut down.
            runCatching { touchSender.execute { show(session) } }
        }
        areaTimer.schedule(showAgain, AREA_MOVE_SETTLE_MILLIS, TimeUnit.MILLISECONDS)
    }

    /**
     * Brings the AltScreen to the front with the focus, unhiding it, when a page or the controls window picks a view.
     * Does nothing while it is off.
     */
    fun bring() {
        if (on) window.setShown(true)
    }

    /** F11 switches between the HUD and the last view, a view key shows that view, Shift+F11 moves the turn card. */
    fun step(control: Control, session: PhoneLink) {
        val content = content ?: return
        // Shift+F11 has a turn card to move on Map + card alone.
        if (control == Control.NextAltscreenCards && !content.placesCards) return
        when (control) {
            Control.NextAltscreenContent -> this.content = content.toggled(mapView)
            is Control.ShowAltscreenContent -> this.content = control.content
            else -> cards = cards.next()
        }
        this.content?.takeIf { it != AltscreenContent.HUD }?.let { mapView = it }
        show(session)
    }

    /** A view's saved area ([now]) takes effect at once, among the areas declared. */
    fun areasSaved(now: DesktopConfig) {
        val connection = declared.get()
        areaFor.set { content -> connection.altscreenAreaIndex(content, now.altscreenChoice(content)) }
        touchSender.execute { show(active()) }
        bring()
    }

    /** A saved turn card place ([value], altscreen.cards) takes effect at once, as Shift+F11 does. */
    fun cardsSaved(value: String) {
        touchSender.execute {
            cards = AltscreenCards.entries.firstOrNull { it.key == value.trim().lowercase() } ?: AltscreenCards.TOP
            show(active())
        }
        bring()
    }

    /** Each new AltScreen stream starts on the iPhone's initial view, so we tell it what the window shows now. */
    fun newStream() {
        ui.newStream()
        runCatching {
            touchSender.execute {
                // The stream starts in the first area, like the initial view; then the view moves back to its own.
                currentArea.set(0)
                drawing = null
                show(active())
            }
        }
    }

    /** Stops the iPhone drawing for a closed AltScreen and asks again as it opens; nothing once the app closes. */
    fun visibilityChanged() {
        runCatching { touchSender.execute { show(active()) } }
    }

    /**
     * Shows the HUD's waiting line when the session ends; the next session's stream brings the view back ([newStream]).
     * Does nothing once the app closes.
     */
    fun sessionGone() {
        runCatching { touchSender.execute { show(null) } }
    }

    /** Applies a connection's settings ([now]): its areas, the AltScreen on or off, its size, and its first view. */
    fun connected(now: DesktopConfig) {
        areaCount.set(now.altscreenAreaCount)
        declared.set(now)
        areaFor.set(now::altscreenAreaFor)
        currentArea.set(0)
        touchSender.execute {
            val alt = now.altscreen
            val was = settings.getAndSet(alt)
            if (alt == null) {
                if (was != null) {
                    log("altscreen off from this connection on")
                    content = null
                    hudDemo.getAndSet(null)?.second?.stop()
                    window.setShown(false)
                    changed()
                    onWindowsChanged()
                }
            } else {
                if (alt.size != window.stream) window.setStream(alt.size, WindowSize(ALTSCREEN_MIN_WIDTH, 1).fittedTo(alt.size))
                if (alt.size != was?.size) log("altscreen ${alt.size.width}x${alt.size.height} px from this connection on")
                content = alt.content
                cards = alt.cards
                show(null)
                if (was == null) {
                    window.setShown(true)
                    onWindowsChanged()
                }
            }
        }
    }

    /**
     * Draws the HUD from [bus]'s route, song and call, again on every change.
     *
     * While [driving] drives the GPS car, its speedometer and tachometer go over whatever the AltScreen shows.
     * CHAIRPLAY_HUD_DEMO replaces the iPhone's guidance with a made-up route (HudDemo).
     */
    fun paint(bus: PhoneDataBus, driving: Driving) {
        HudDemo.fromEnvironment()?.let { demo ->
            hudDemo.set((if (demo.lanes) "lanes" else "maneuvers") to demo.start(window::repaint) { name ->
                window.screenshot { image -> saveScreenshot(image, dir, ::log, "altscreen-demo-$name") }
            })
        }
        // The gauge wells' motion, which the HUD follows to make room in step with them.
        val gaugeMotion = GaugeMotion()
        window.overlay = HudPainter({
            val demo = hudDemo.get()?.second
            val snapshot = bus.snapshot().let { live -> demo?.over(live) ?: live }
            val state = if (hudShowsSession(content, active() != null, demo != null)) hudState(snapshot) else HudState()
            HudView(demo != null || active() != null, state, snapshot.artwork, gaugeMotion.there, gaugeMotion.smallness)
        }, ::log, window::repaint)
        bus.addListener { if (window.hud) window.repaint() }
        // The gauges' demo in place of drive mode's gauges while it plays.
        val gaugeDemo = GaugeDemo(driving).also { demos.gauges = it }
        window.topLayer = GaugePainter({ gaugeDemo.view() ?: driving.gauges() }, ::log, motion = gaugeMotion, smallScale = ::smallWellScale)
    }

    /** The Experiments page's demos: the HUD's and the gauges'. */
    val demos = AltscreenDemos(this, window, active)
}
