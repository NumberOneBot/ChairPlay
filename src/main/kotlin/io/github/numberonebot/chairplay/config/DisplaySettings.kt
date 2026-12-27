package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.bridge.PillPainter
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.Insets
import io.github.numberonebot.chairplay.phone.SafeArea
import io.github.numberonebot.chairplay.phone.ScreenSpec
import io.github.numberonebot.chairplay.phone.TouchMode
import java.util.Properties

internal const val MM_PER_INCH = 25.4

/** The frame rates CarPlay can be asked for, in the settings and by a game. */
internal val DISPLAY_FPS = 30..60

/**
 * A game's car display (telemetry flag bit 10), which overrides display.* until the app restarts.
 *
 *  - size and width in millimetres: over display.width, display.height and the physical size;
 *  - driving side and dock: over display.right.hand.drive and display.dock; null (an older record) keeps the setting;
 *  - [roundedCorners], [fps], and [touch]: over display.corners, display.fps, and display.touch; null when the game
 *    says nothing of them.
 */
data class CarDisplay(
    val width: Int,
    val height: Int,
    val widthMm: Int,
    val rightHandDrive: Boolean? = null,
    val dock: Dock? = null,
    val roundedCorners: Boolean? = null,
    /** Its height in millimetres when its pixels are not square on it (a game's screen texels); 0: as the pixels. */
    val heightMmGiven: Int = 0,
    /** CarPlay's safe area on it, over display.safe.*; none when all zero. */
    val safe: Insets = Insets(),
    /** Whether CarPlay draws its wallpaper and map outside that area, over display.safe.draw.outside; else black. */
    val drawOutsideSafe: Boolean = true,
    /** The car's layouts of this size, [safe] with [dock] among them; CarPlay moves between them without a reconnect. */
    val safes: List<SafeArea> = emptyList(),
    /** The frames a second it takes. */
    val fps: Int? = null,
    /** What its touchscreen can do. */
    val touch: TouchMode? = null,
) {
    /** Its height in millimetres: as given, else from the width and the picture's aspect ratio, as /info computes it. */
    val heightMm: Int get() = heightMmGiven.takeIf { it > 0 } ?: Math.round(widthMm * height.toDouble() / width).toInt()
}

/**
 * A game's car display as the Display page sees it (DesktopConfig).
 *
 * It stays in force until the app restarts or the page saves a display value of its own.
 * While the game keeps giving it, the page's fields are locked.
 */
interface GameDisplays {
    fun gameDisplay(): CarDisplay?
    fun gameDisplayHeld(): Boolean
    fun dropGameDisplay()

    companion object {
        val NONE = object : GameDisplays {
            override fun gameDisplay(): CarDisplay? = null
            override fun gameDisplayHeld() = false
            override fun dropGameDisplay() {}
        }
    }
}

/** Upstream AirPlayDisplaySettings.DEFAULT_WIDTH_PHYSICAL_MM. */
private const val DEFAULT_WIDTH_MM = 200

/**
 * The CarPlay screen as settings.properties ([settings]) sets it (display.*), and the window it shows in (window.*); a
 * [game]'s car display over its size and physical size.
 */
internal class DisplaySettings(settings: Properties, game: CarDisplay? = null) {
    // 1280x720 by default: iOS draws at @3x from about that size, and a window of it fits most screens.
    val width = game?.width ?: settings.evenSetting("display.width", 1280)
    val height = game?.height ?: settings.evenSetting("display.height", 720)
    /** A game's pixel height over width on its screen, when its pixels are not square ([CarDisplay.heightMmGiven]); else 1. */
    val pixelAspect: Double = game?.takeIf { it.heightMmGiven > 0 }
        ?.let { (it.heightMmGiven.toDouble() / it.height) / (it.widthMm.toDouble() / it.width) } ?: 1.0
    private val setFps = (settings.positiveSetting("display.fps") ?: 60).also {
        require(it in DISPLAY_FPS) { "display.fps must be between 30 and 60, not $it" }
    }
    private val fps = game?.fps ?: setFps

    /**
     * The physical size in /info, from which iOS picks its scale: millimetres as given, else from
     * display.ppi, else upstream's 200 mm width. A missing height follows the aspect ratio, as /info would.
     */
    private val physicalMm: Pair<Int, Int> = if (game != null) {
        game.widthMm to game.heightMm
    } else run {
        val ppi = settings.positiveSetting("display.ppi")
        val setWidthMm = settings.positiveSetting("display.physical.width.mm")
        fun fromPpi(pixels: Int) = ppi?.let { Math.round(pixels * MM_PER_INCH / it).toInt() }
        val widthMm = setWidthMm ?: fromPpi(width) ?: DEFAULT_WIDTH_MM
        val heightMm = settings.positiveSetting("display.physical.height.mm")
            ?: (if (setWidthMm == null) fromPpi(height) else null)
            ?: Math.round(widthMm * height.toDouble() / width).toInt()
        widthMm to heightMm
    }

    /** The CarPlay window on the PC; the picture is scaled into it, so it needs not match the display. */
    val window = WindowSize(
        settings.positiveSetting("window.width") ?: width,
        settings.positiveSetting("window.height") ?: height,
    )

    /** Right-hand drive puts CarPlay's dock and controls on the right. */
    private val setRightHandDrive = settings.booleanSetting("display.right.hand.drive", false)

    /** One view area over the whole screen carrying the dock edge; auto declares none. */
    private val setDock: Dock = settings.choiceSetting(
        "display.dock", Dock.AUTO, mapOf("auto" to Dock.AUTO, "driver" to Dock.DRIVER, "bottom" to Dock.BOTTOM),
    )

    // A game's dock and driving side apply only while display.dock is auto; a dock set in the file keeps its own.
    private fun gameDock(g: CarDisplay?): Dock? = g?.dock?.takeIf { setDock == Dock.AUTO }
    private fun sideFor(g: CarDisplay?): Boolean = gameDock(g)?.let { g?.rightHandDrive } ?: setRightHandDrive
    private fun dockFor(g: CarDisplay?): Dock = gameDock(g) ?: setDock

    val rightHandDrive = sideFor(game)
    private val dock: Dock = dockFor(game)

    /** Pixels at each edge CarPlay keeps its controls out of, a game's over the file's; all zero declares none. */
    private val safe: Insets = (
        game?.safe ?: Insets(
            top = settings.nonNegativeSetting("display.safe.top"),
            bottom = settings.nonNegativeSetting("display.safe.bottom"),
            left = settings.nonNegativeSetting("display.safe.left"),
            right = settings.nonNegativeSetting("display.safe.right"),
        )
        ).also { insets ->
        require(insets.left + insets.right < width) {
            "display.safe.left and display.safe.right leave no width on a $width-pixel screen"
        }
        require(insets.top + insets.bottom < height) {
            "display.safe.top and display.safe.bottom leave no height on a $height-pixel screen"
        }
    }

    /** Every safe area CarPlay may move to: a game's layouts', or the one in force alone. A dock set in the file is theirs too. */
    private fun safesFor(g: CarDisplay?, own: Insets): List<SafeArea> =
        (g?.safes.orEmpty().map { if (setDock == Dock.AUTO) it else it.copy(dock = setDock) } + SafeArea(own, dockFor(g))).distinct()
    private val safes: List<SafeArea> = safesFor(game, safe)

    /** The screen less its insets, where CarPlay keeps its controls; the whole screen without insets. */
    val safeRect: AreaRect = AreaRect(safe.left, safe.top, width - safe.left - safe.right, height - safe.top - safe.bottom)

    /** Whether the CarPlay picture is published for other apps on this PC to show (bridge.picture). */
    val share = settings.booleanSetting("bridge.picture", false)

    /** How volume and brightness changes show over that picture (bridge.osd); null for not at all. */
    val osd: PillPainter.Style? = settings.choiceSetting(
        "bridge.osd", PillPainter.Style.PILL, mapOf("pill" to PillPainter.Style.PILL, "notch" to PillPainter.Style.NOTCH, "off" to null),
    )

    /** The darkest the game screens' brightness goes, percent (bridge.brightness.min). */
    val brightnessMin = settings.wholeSetting("bridge.brightness.min", GameBrightness.MIN, 0..95)

    /** A game's over display.safe.draw.outside; /info's default is true too, so a file without it declares the same. */
    private val drawOutsideSafe: Boolean = game?.drawOutsideSafe ?: settings.booleanSetting("display.safe.draw.outside", true)

    /**
     * square (the default, as a window is rectangular): the picture fills the screen with right-angled corners
     * (mainDisplayCornerMasks); rounded leaves CarPlay's rounded corners.
     */
    private val setRoundedCorners: Boolean =
        settings.choiceSetting("display.corners", false, mapOf("rounded" to true, "square" to false))

    // A game's rounded corners override the file's; a game that says nothing of them leaves the file's.
    private fun cornersFor(g: CarDisplay?): Boolean = g?.roundedCorners ?: setRoundedCorners
    private val roundedCorners: Boolean = cornersFor(game)

    /**
     * display.touch: what the screen's touch can do, as /info's features and primaryInputDevice declare it.
     *
     * Swipe (the default) is what the mouse does: click and drag. With touch, swipe or tap, CarPlay shows scroll
     * buttons in its lists. None makes the knob the primary input and drops those buttons; clicks still arrive as taps,
     * but some apps, Waze among them, take no swipe.
     * The knob (keys and controls window) is always declared.
     */
    private val setTouch: TouchMode = settings.choiceSetting(
        "display.touch", TouchMode.SWIPE, mapOf("swipe" to TouchMode.SWIPE, "tap" to TouchMode.TAP, "none" to TouchMode.NONE),
    )
    private val touch = game?.touch ?: setTouch

    /** Whether [display] would leave this screen unchanged: size, width in millimetres, driving side, dock, corners, safe area,
     *  frame rate, and touchscreen. */
    fun shows(display: CarDisplay) =
        CarDisplay(
            display.width, display.height, display.widthMm, sideFor(display), dockFor(display), cornersFor(display),
            safe = display.safe, drawOutsideSafe = display.drawOutsideSafe, safes = safesFor(display, display.safe),
            fps = display.fps ?: setFps, touch = display.touch ?: setTouch,
        ) == CarDisplay(
            width, height, physicalMm.first, rightHandDrive, dock, roundedCorners,
            safe = safe, drawOutsideSafe = drawOutsideSafe, safes = safes, fps = fps, touch = touch,
        )

    /** The main screen as the iPhone is told of it. */
    val screen = ScreenSpec(width, height, fps, physicalMm, safe, roundedCorners, dock, touch, drawOutsideSafe, safes)

    /** What the iPhone is told about its screen, for the start-up log. */
    fun summary(): String {
        val (widthMm, heightMm) = physicalMm
        val ppi = Math.round(width * MM_PER_INCH / widthMm)
        return "display ${width}x$height px, ${widthMm}x$heightMm mm ($ppi ppi), $fps fps; " +
            "window ${window.width}x${window.height}"
    }
}
