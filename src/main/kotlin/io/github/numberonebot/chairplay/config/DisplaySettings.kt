package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.bridge.PillPainter
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.Insets
import io.github.numberonebot.chairplay.phone.ScreenSpec
import io.github.numberonebot.chairplay.phone.TouchMode
import java.util.Properties

internal const val MM_PER_INCH = 25.4

/**
 * A game's car display (telemetry flag bit 10): its CarPlay picture's size and its width in millimetres, over
 * display.width, display.height and the physical size until the app restarts; its driving side and dock over
 * display.right.hand.drive and display.dock, each null (an older record) to leave the setting's; [roundedCorners] true
 * when the car's CarPlay has rounded corners, over display.corners, null when the game says nothing of them.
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
) {
    /** Its height in millimetres: as given, else from the width and the picture's aspect ratio, as /info would have it. */
    val heightMm: Int get() = heightMmGiven.takeIf { it > 0 } ?: Math.round(widthMm * height.toDouble() / width).toInt()
}

/**
 * A game's car display as the Display page sees it (DesktopConfig): in force until the app restarts or it is dropped,
 * held (the page's fields off) while the game gives it, dropped when the page saves a display value of its own after.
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
    /** A game's pixels' height over their width on its screen, where it gives them not square ([CarDisplay.heightMmGiven]); else 1. */
    val pixelAspect: Double = game?.takeIf { it.heightMmGiven > 0 }
        ?.let { (it.heightMmGiven.toDouble() / it.height) / (it.widthMm.toDouble() / it.width) } ?: 1.0
    private val fps = (settings.positiveSetting("display.fps") ?: 60).also {
        require(it in 30..60) { "display.fps must be between 30 and 60, not $it" }
    }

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

    /** One view area over the whole screen carrying the dock edge; auto declares none, as before. */
    private val setDock: Dock = settings.choiceSetting(
        "display.dock", Dock.AUTO, mapOf("auto" to Dock.AUTO, "driver" to Dock.DRIVER, "bottom" to Dock.BOTTOM),
    )

    // A game's dock and driving side are in force only while display.dock is auto (owner, 2026-12-08): a dock of the
    // file's own keeps its dock and side.
    private fun gameDock(g: CarDisplay?): Dock? = g?.dock?.takeIf { setDock == Dock.AUTO }
    private fun sideFor(g: CarDisplay?): Boolean = gameDock(g)?.let { g?.rightHandDrive } ?: setRightHandDrive
    private fun dockFor(g: CarDisplay?): Dock = gameDock(g) ?: setDock

    val rightHandDrive = sideFor(game)
    private val dock: Dock = dockFor(game)

    /** Pixels at each edge CarPlay keeps its controls out of; all zero declares none, as before. */
    private val safe: Insets = Insets(
        top = settings.nonNegativeSetting("display.safe.top"),
        bottom = settings.nonNegativeSetting("display.safe.bottom"),
        left = settings.nonNegativeSetting("display.safe.left"),
        right = settings.nonNegativeSetting("display.safe.right"),
    ).also { insets ->
        require(insets.left + insets.right < width) {
            "display.safe.left and display.safe.right leave no width on a $width-pixel screen"
        }
        require(insets.top + insets.bottom < height) {
            "display.safe.top and display.safe.bottom leave no height on a $height-pixel screen"
        }
    }

    /** The screen less its insets, where the picture CarPlay keeps its controls inside lies; the whole screen without insets. */
    val safeRect: AreaRect = AreaRect(safe.left, safe.top, width - safe.left - safe.right, height - safe.top - safe.bottom)

    /** Whether the CarPlay picture is published for other apps on this PC to show (bridge.picture). */
    val share = settings.booleanSetting("bridge.picture", false)

    /** How ChairPlay's volume and the game screens' brightness show over that picture as they change (bridge.osd); null, not. */
    val osd: PillPainter.Style? = settings.choiceSetting(
        "bridge.osd", PillPainter.Style.PILL, mapOf("pill" to PillPainter.Style.PILL, "notch" to PillPainter.Style.NOTCH, "off" to null),
    )

    /** The darkest the game screens' brightness goes, percent (bridge.brightness.min, owner 2026-12-12). */
    val brightnessMin = settings.wholeSetting("bridge.brightness.min", GameBrightness.MIN, 0..95)

    /** /info's default is true too, so an older file that lacks it declares the same. */
    private val safeAreaDrawOutside: Boolean = settings.booleanSetting("display.safe.draw.outside", true)

    /**
     * square (the default, as a window is rectangular): the picture fills the screen with right-angled corners
     * (mainDisplayCornerMasks); rounded leaves CarPlay's rounded corners.
     */
    private val setRoundedCorners: Boolean =
        settings.choiceSetting("display.corners", false, mapOf("rounded" to true, "square" to false))

    // A game's rounded corners over the file's; a game that says nothing of them leaves the file's (owner, 2026-12-09).
    private fun cornersFor(g: CarDisplay?): Boolean = g?.roundedCorners ?: setRoundedCorners
    private val roundedCorners: Boolean = cornersFor(game)

    /**
     * display.touch, what the screen's touch can do, as /info's features and primaryInputDevice say it. With touch,
     * swipe or tap, CarPlay shows scroll buttons in its lists; none (the default, for a mouse) makes the knob (the keys
     * and the controls window, always declared) the primary input, and CarPlay leaves them out, while clicks and
     * drags still reach it as taps.
     */
    private val touch: TouchMode = settings.choiceSetting(
        "display.touch", TouchMode.NONE, mapOf("swipe" to TouchMode.SWIPE, "tap" to TouchMode.TAP, "none" to TouchMode.NONE),
    )

    /** Whether [display] would leave this screen as it is: its size, width in millimetres, driving side, dock and corners. */
    fun shows(display: CarDisplay) =
        CarDisplay(display.width, display.height, display.widthMm, sideFor(display), dockFor(display), cornersFor(display)) ==
            CarDisplay(width, height, physicalMm.first, rightHandDrive, dock, roundedCorners)

    /** The main screen as the iPhone is told of it. */
    val screen = ScreenSpec(width, height, fps, physicalMm, safe, roundedCorners, dock, touch, safeAreaDrawOutside)

    /** What the iPhone is told about its screen, for the start-up log. */
    fun summary(): String {
        val (widthMm, heightMm) = physicalMm
        val ppi = Math.round(width * MM_PER_INCH / widthMm)
        return "display ${width}x$height px, ${widthMm}x$heightMm mm ($ppi ppi), $fps fps; " +
            "window ${window.width}x${window.height}"
    }
}
