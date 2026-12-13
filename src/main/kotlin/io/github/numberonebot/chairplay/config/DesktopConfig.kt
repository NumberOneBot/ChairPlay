package io.github.numberonebot.chairplay.config

import com.shilapi.xcertplay.airplay.AirPlayIdentity
import com.shilapi.xcertplay.airplay.PairingStore
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.DuckSetting
import io.github.numberonebot.chairplay.media.MediaDucking
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.decibelGain
import io.github.numberonebot.chairplay.network.SavedWifi
import io.github.numberonebot.chairplay.phone.AltscreenCards
import io.github.numberonebot.chairplay.phone.AltscreenContent
import io.github.numberonebot.chairplay.phone.ClusterSpec
import io.github.numberonebot.chairplay.phone.ScreenSpec
import com.shilapi.xcertplay.transport.Iap2WirelessSecurity
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.path.name

data class WindowSize(val width: Int, val height: Int)

enum class Theme { SYSTEM, LIGHT, DARK, PHONE }

/** The main window's title, with the size the iPhone draws the CarPlay screen at and, without a session, [status]. */
fun mainWindowTitle(stream: WindowSize, status: String? = null): String =
    "ChairPlay · ${stream.width}×${stream.height}" + (status?.let { " · $it" } ?: "")

/**
 * The receiver's settings and keys in [dir] (the exe's folder, see [appDirectory]): `settings.properties`
 * written by the user, `identity.properties` generated on first use, and one file per iPhone
 * pairing in `pairings/`, the desktop counterpart of upstream's AirPlayPersistence.
 */
class DesktopConfig private constructor(val dir: Path, startedWith: DesktopConfig?) : GameDisplays {
    constructor(dir: Path) : this(dir, null)

    // As the app starts the file gains what it lacks; read again later ([now]), it is taken as it is.
    private val settings = if (startedWith == null) loadSettings() else readSettings()

    /** Every setting as this reading of the file has it, by key: what a connection made with it runs with. */
    val values: Map<String, String> = settings.stringPropertyNames().associateWith(settings::getProperty)

    val identity: AirPlayIdentity = startedWith?.identity ?: loadIdentity(dir)
    val pairings: PairingStore = startedWith?.pairings ?: loadPairings(dir)
    val iphoneAddress: String? = settings.getProperty("iphone.address")?.trim()?.ifEmpty { null }

    /**
     * iphone.join.seconds: how long an iPhone that paired before has to join the Wi-Fi after the Bluetooth start
     * before the app starts over. It joins within a second or two; one that lost the Wi-Fi meanwhile gets the network
     * again this soon instead of after the five minutes a new iPhone has to accept CarPlay.
     */
    val iphoneJoinSeconds: Int = settings.positiveSetting("iphone.join.seconds") ?: 30

    /** True once an iPhone has paired with this app: its AirPlay pairing record is in pairings/. */
    fun iphoneKnown(): Boolean = Files.list(dir.resolve("pairings")).use { it.findAny().isPresent }

    /**
     * The Wi-Fi network as this reading has it (the app's start, or a bring-up's [now]); null until wifi.ssid is set,
     * which the start screen asks for.
     */
    val wifi: SavedWifi? = savedWifi(settings)

    /** network.ethernet.adapter: the adapter's GUID, blank for the only active one. */
    val ethernetAdapter: String = settings.getProperty("network.ethernet.adapter", "").trim()

    /** ui.autoconnect: the app connects to the iPhone as it starts; false waits for Connect on the start screen. */
    val autoconnect: Boolean = settings.booleanSetting("ui.autoconnect", true)

    /** ui.autoshow: CarPlay covers the start screen as soon as the iPhone is there; false waits for Show CarPlay. */
    val autoshow: Boolean = settings.booleanSetting("ui.autoshow", true)

    /**
     * The car's name on the iPhone: in its CarPlay settings, in /info, in the iAP2 identification and as the
     * Bonjour service name, which holds at most 63 bytes of UTF-8. The window title does not follow it.
     */
    val deviceName: String = run {
        val name = settings.getProperty("device.name")?.trim()?.ifEmpty { null } ?: DEFAULT_DEVICE_NAME
        require(name.toByteArray(Charsets.UTF_8).size <= 63 && name.none(Char::isISOControl)) {
            "device.name must be at most 63 bytes of UTF-8 without control characters, not \"$name\""
        }
        name
    }

    // A game's car display (takeGameDisplay), over display.* until the app restarts: never in the file or in [values].
    private val gameDisplay: AtomicReference<CarDisplay?> = startedWith?.gameDisplay ?: AtomicReference()
    // Whether the game still gives it: the Display page holds its fields only then.
    private val gameHeld: AtomicBoolean = startedWith?.gameHeld ?: AtomicBoolean()

    /** The CarPlay screen (display.*) and its window (window.*). */
    // The game's display this reading was made with: current() reads again once another is taken.
    private val readGame = gameDisplay.get()
    internal val display = DisplaySettings(settings, readGame)
    val displayWidth = display.width
    val displayHeight = display.height

    /** The CarPlay screen as the phone is told of it, which it asks at each connection. */
    val screen: ScreenSpec = display.screen

    /** The CarPlay window on the PC; the picture is scaled into it, so it needs not match the display. */
    val window = display.window
    val windowBehavior = WindowBehavior(settings)

    /** What the iPhone is told about its screen, for the start-up log. */
    fun displaySummary(): String = display.summary()

    /** audio.output and audio.input as written: blank or "default" for the Windows default, else a device name. */
    val audioOutput: String? = settings.getProperty("audio.output")
    val audioInput: String? = settings.getProperty("audio.input")

    /** audio.echo.cancellation: DiPlay's SpeexDSP echo canceller on calls, for speakers without headphones. */
    val echoCancellation: Boolean = settings.booleanSetting("audio.echo.cancellation", false)

    /**
     * audio.start.silence.ms and audio.start.fade.ms: CarPlay's music starts silent for so long, then rises to full over so
     * long, since the iPhone's first second or two of audio come in bursts and the line runs dry in them. The sound fades
     * out over the same time as CarPlay disconnects or reconnects and as the app closes.
     */
    val musicStartSilenceMillis: Long = settings.nonNegativeOr("audio.start.silence.ms", 2000).toLong()
    val musicStartFadeMillis: Long = settings.nonNegativeOr("audio.start.fade.ms", 800).toLong()

    /**
     * audio.duck.db and audio.duck.iphone: the music under a navigation prompt plays at the iPhone's level when one
     * comes, as a car's head unit takes Apple's, unless turned off; else at this level in decibels, from -30 to 0
     * (Apple's own -14 by default).
     */
    val duckSetting: DuckSetting = DuckSetting(
        decibelGain(settings.wholeSetting("audio.duck.db", MediaDucking.DEFAULT_DECIBELS, DUCK_DECIBELS).toDouble()),
        settings.booleanSetting("audio.duck.iphone", true),
    )
    /** audio.head: 3D audio, the music in the cab around a game's head while it sends one (owner, 2026-12-13). */
    val head: Boolean = settings.booleanSetting("audio.head", true)
    /** audio.head.always: with a game's head, the music stands in the cab out of the head even at rest (owner, 2026-12-13). */
    val headAlways: Boolean = settings.booleanSetting("audio.head.always", true)

    /**
     * audio.alt.volume: the alternate stream's sounds (notifications, prompts, taps) at this percent of the app's
     * volume, on its curve ([Volume.gain]): the level squared.
     */
    val altVolume: Float = (settings.wholeSetting("audio.alt.volume", Volume.MAX, 0..Volume.MAX).toFloat() / Volume.MAX).let { it * it }

    /**
     * altscreen.*: DiPlay's cluster display, with even margins as for its virtual cluster rather than its car
     * cluster's crop; null when off. The iPhone learns of it only when it connects.
     */
    /** altscreen.width and altscreen.height, on or off: the AltScreen's window waits at this size while it is off. */
    val altscreenSize = WindowSize(settings.evenSetting("altscreen.width", DEFAULT_ALTSCREEN_WIDTH), settings.evenSetting("altscreen.height", DEFAULT_ALTSCREEN_HEIGHT))

    val altscreen: Altscreen? = if (!settings.booleanSetting("altscreen.enabled", false)) null else {
        val content = settings.choiceSetting("altscreen.content", AltscreenContent.MAP_CARD, AltscreenContent.entries.associateBy { it.key })
        val size = altscreenSize
        val cards = settings.choiceSetting("altscreen.cards", AltscreenCards.TOP, AltscreenCards.entries.associateBy { it.key })
        Altscreen(size, content, cards, settings.booleanSetting("altscreen.hud.stream", false))
    }

    /** altscreen.<group>.area, .area.custom and .safe: the views' own parts of an enabled AltScreen's frame. */
    private val viewParts = altscreen?.let { alt -> AltscreenViewParts(alt.size.width, alt.size.height) { settings.getProperty(it) } }

    /** The view areas an enabled AltScreen declares: every part of its frame, again for each view with its margins. */
    private val altscreenAreas = viewParts?.areas

    /** How many view areas the AltScreen declared; 0 without an AltScreen. */
    val altscreenAreaCount: Int = altscreenAreas?.size ?: 0

    /** The view area [content] shows in on the AltScreen, which it moves to as the view changes; 0 for the first. */
    fun altscreenAreaFor(content: AltscreenContent): Int = viewParts?.indexOf(content) ?: 0

    /** altscreen.<group>.area: what [content] is set to show in, the whole frame without an AltScreen or for the HUD. */
    fun altscreenChoice(content: AltscreenContent): AreaChoice = viewParts?.choiceOf(content) ?: AreaChoice.Preset(AreaPreset.FULL)

    /**
     * The view area [content] shows in when set to [choice], among the ones this connection declared: a part set since,
     * while CarPlay runs, is one of them.
     */
    fun altscreenAreaIndex(content: AltscreenContent, choice: AreaChoice): Int = viewParts?.indexOf(content, choice) ?: 0

    /** What reading the AltScreen's parts had to put right, such as a rectangle clamped into a smaller frame. */
    val altscreenWarnings: List<String> = viewParts?.warnings.orEmpty()

    /** The AltScreen as the phone is told of it; null when off. The iPhone learns of it only when it connects. */
    val cluster: ClusterSpec? = altscreen?.let { altscreenCluster(it, settings, altscreenAreas.orEmpty()) }

    /** gps.*: the spoofed GPS and the car that drives it; the iPhone learns of the GPS when it connects. */
    val gps = settings.gpsSettings()

    /** window.keep.aspect: the windows resize only with the picture's shape; a maximized one fills the screen. */
    val keepAspect: Boolean = settings.booleanSetting("window.keep.aspect", true)

    /** window.controls: a window of on-screen car controls beside CarPlay's. */
    val controlsWindow: Boolean = settings.booleanSetting("window.controls", false)

    /** log.carplay.data: the iPhone's route, song, call and battery messages to logs\carplay-data-<time>.jsonl. */
    val logCarPlayData: Boolean = settings.booleanSetting("log.carplay.data", false)

    /** log.level: how much the app's log, in the console and logs\chairplay-<time>.log, tells. */
    val logLevel: LogLevel = settings.choiceSetting("log.level", LogLevel.INFO, LogLevel.entries.associateBy { it.key })

    /** system follows the system's dark mode, as windows, its old name, does; phone sends nothing and leaves it to the iPhone. */
    val theme: Theme = settings.choiceSetting("display.theme", Theme.SYSTEM, Theme.entries.associateBy { it.name.lowercase() })

    /** ui.port: where the settings' page is served. */
    val uiServer: UiServerSettings = settings.uiServerSettings()

    /** keyboard.text.input: the PC's keyboard types into the iPhone's text fields. */
    val keyboardTextInput: Boolean = settings.booleanSetting("keyboard.text.input", true)

    /** video.codecs: whether the iPhone may send H.265 as well as H.264. */
    val h265: Boolean = settings.choiceSetting("video.codecs", false, mapOf("h264" to false, "h264+h265" to true))

    /** audio.music.mode: buffered, apps that can send music ahead, so short Wi-Fi gaps do not interrupt it; or standard. */
    val bufferedMusic: Boolean = settings.choiceSetting("audio.music.mode", true, mapOf("standard" to false, "buffered" to true))

    /** Whether a connection offers spatial music; only a connection's settings ([now]) ask, as the check is slow. */
    val spatialAudio: Boolean = startedWith != null && io.github.numberonebot.chairplay.media.apac.spatialConfigured(dir, settings)

    /** car.label and car.icon: the button on the CarPlay home screen, where a car shows its maker's, for the settings screen. */
    val carLabel: String = settings.getProperty("car.label")?.trim()?.ifEmpty { null } ?: DEFAULT_CAR_LABEL
    internal val homeIcon = carIcon(dir, settings.getProperty("car.icon"))

    /** car.button: whether the iPhone gets that button; without it, its requests for the car's screen open nothing. */
    val carButton: Boolean = settings.booleanSetting("car.button", true)

    val hardwareVideo: Boolean = settings.choiceSetting("video.decoder", true, mapOf("hardware" to true, "software" to false))

    /** The settings as settings.properties has them now, with this start's identity and pairings. */
    fun now(): DesktopConfig = DesktopConfig(dir, this)

    /**
     * This reading, or the file read again when a game's display was taken or dropped since: a connection read as it
     * started gives the iPhone the screen the game asked for meanwhile.
     */
    fun current(): DesktopConfig = if (gameDisplay.get() == readGame) this else now()

    /** The game's car display in force (takeGameDisplay), null without one. */
    override fun gameDisplay(): CarDisplay? = gameDisplay.get()

    override fun gameDisplayHeld(): Boolean = gameHeld.get()

    /** Puts a game's car [display] in force for the next connections; false when the file and it have it in force now. */
    fun takeGameDisplay(display: CarDisplay): Boolean {
        gameHeld.set(true)
        if (now().display.shows(display)) return false
        gameDisplay.set(display)
        return true
    }

    /** The game gives its display no more: it stays in force, no longer held. */
    fun leaveGameDisplay() = gameHeld.set(false)

    override fun dropGameDisplay() {
        gameDisplay.set(null)
        gameHeld.set(false)
    }

    fun mfiDirectory(): File = dir.resolve("offline-mfi").toFile()

    private fun readSettings() = settingsProperties(SETTINGS_TEMPLATE, dir.resolve(SETTINGS_FILE), SETTINGS_REMEDY)

    private fun loadSettings() = startSettings(dir.resolve(SETTINGS_FILE), SETTINGS_TEMPLATE, SETTINGS_REMEDY)

    companion object {
        /** settings.properties with every setting commented at its default, as the first start or deploy writes it. */
        fun defaultSettingsText(): String = SETTINGS_TEMPLATE.render(emptyMap())

        /** Every key settings.properties knows. */
        val SETTING_KEYS: List<String> get() = SETTINGS_TEMPLATE.defaults.keys.toList()

        const val DEFAULT_DEVICE_NAME = "ChairPlay"
        const val DEFAULT_ICON_FILE = "carplay-icon.png"
        internal const val DEFAULT_CAR_LABEL = DEFAULT_DEVICE_NAME
        const val SETTINGS_FILE = "settings.properties"
        internal const val SETTINGS_REMEDY = "delete it to get the defaults back (the Wi-Fi too)"
        /** The blue the HUD's animated maneuvers fill with (native/maneuver/render.c, ice). */
        const val DEFAULT_ACCENT = "#52c4ff"
        /** audio.duck.db: from about a thirtieth of the volume to the full volume. */
        val DUCK_DECIBELS = -30..0
        internal const val DEFAULT_ALTSCREEN_WIDTH = 1440
        internal const val DEFAULT_ALTSCREEN_HEIGHT = 540

        /**
         * The folder of the packaged exe, whose path jpackage's launcher puts in `jpackage.app-path`: the
         * program and its data live together there. Run any other way (installDist, an IDE), the working directory.
         */
        fun appDirectory(appPath: String? = System.getProperty("jpackage.app-path")): Path =
            appPath?.let { Path.of(it).toAbsolutePath().parent } ?: Path.of(System.getProperty("user.dir")).toAbsolutePath()

        /** wifi.ssid, wifi.passphrase and wifi.security from [settings]; null while wifi.ssid is blank. */
        private fun savedWifi(settings: Properties): SavedWifi? {
            val ssid = settings.getProperty("wifi.ssid")?.ifBlank { null } ?: return null
            val security = settings.getProperty("wifi.security")?.trim()?.ifEmpty { null } ?: "WPA_WPA2"
            val choices = Iap2WirelessSecurity.entries.associateBy { it.name }
            require(security in choices) { "wifi.security must be one of ${choices.keys.joinToString()}, not $security" }
            return SavedWifi(ssid, settings.getProperty("wifi.passphrase").orEmpty(), choices.getValue(security))
        }
    }
}
