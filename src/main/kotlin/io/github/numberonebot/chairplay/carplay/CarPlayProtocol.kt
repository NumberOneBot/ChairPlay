package io.github.numberonebot.chairplay.carplay

import io.github.numberonebot.chairplay.AppAudio
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.SETTINGS_TEMPLATE
import io.github.numberonebot.chairplay.config.booleanSetting
import io.github.numberonebot.chairplay.config.settingsProperties
import io.github.numberonebot.chairplay.data.PhoneDataBus
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.input.CarPlayTextInput
import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.phone.PhoneConnection
import io.github.numberonebot.chairplay.session.WirelessBootstrap
import java.io.Closeable
import java.nio.file.Path

/**
 * CarPlay as one module beside the shared app: the sink that plays the iPhone's streams through [audio] and shows its
 * screens, the iPhone's route, song, call and battery messages ([bus]; with log.carplay.data also a file in [dir]'s
 * logs), the GPS car [driving] as the iPhone's GPS, and the wireless [connection] that brings each session up. The
 * session's text input goes through [textInput]; CarPlay asking for the car's own screen calls [carButton].
 */
internal class CarPlayProtocol(
    dir: Path,
    config: DesktopConfig,
    audio: AppAudio,
    /** Tells a game's car display to show CarPlay (true) while Siri or a call lasts. */
    voice: (Boolean) -> Unit,
    textInput: CarPlayTextInput,
    driving: Driving,
    /** What the GPS sends through: the GPS output's coordinator opens it while CarPlay's method sends. */
    gpsGate: SendGate,
    carButton: () -> Unit,
) : Closeable {
    private val sink = CarPlayMediaSink(audio.screens, audio.renderer, ::log, audio.microphone, config.echoCancellation,
        audio.duckSetting, audio.bufferedStatus, voice = voice)
    private val data = CarPlayDataFeed(if (config.logCarPlayData) CarPlayDataLog(dir.resolve("logs"), log = ::log) else null)
    // car.button as the connection running told the iPhone, not as the file has it since: declared before bootstrap.
    @Volatile
    private var carButtonShown = config.carButton
    // car.button.back as the file has it now: read at each request, which is rare, so a change applies at once.
    private val backLeaves = {
        // A value made invalid by hand while the app runs reads as off: the session's request must not fail on it
        runCatching { settingsProperties(SETTINGS_TEMPLATE, dir.resolve(DesktopConfig.SETTINGS_FILE), DesktopConfig.SETTINGS_REMEDY).booleanSetting("car.button.back", false) }.getOrDefault(false)
    }
    private val bootstrap = WirelessBootstrap(config, sink, textInput.listener(carPlaySessions(carButton, { carButtonShown }, backLeaves)), data).apply {
        // The iPhone's GPS for each connection that identifies with the GPS on, as the settings have it then: the car.
        newLocation = { _ -> CarPlayLocation(driving, ::log, gate = gpsGate) }
    }

    /** Hears duckAudio (true) and unduckAudio (false), on a session's thread, after the music has made way. */
    var onDucked: (Boolean) -> Unit
        get() = sink.onDucked
        set(value) { sink.onDucked = value }

    /** Whether the phone's voice assistant listens now. */
    val voiceListening: Boolean get() = bootstrap.siri.listening

    /** Hears the voice assistant start (true) and stop (false) listening, on a session's thread. */
    var onVoiceListening: (Boolean) -> Unit
        get() = bootstrap.siri.onChanged
        set(value) { bootstrap.siri.onChanged = value }

    /** The iPhone's data for the HUD, the AltScreen and the controls window, while a session runs. */
    val bus: PhoneDataBus get() = data.bus

    val connection: PhoneConnection get() = bootstrap

    /** Hears the settings each bring-up offers the iPhone its screens by, read from the file then, on its thread. */
    var onConnection: (DesktopConfig) -> Unit = {}
        set(value) {
            field = value
            bootstrap.onConnection = { now ->
                carButtonShown = now.carButton
                value(now)
            }
        }

    /** Hears the screens an AirPlay connection takes when a game's display came after the bring-up's reading. */
    var onScreens: (DesktopConfig) -> Unit
        get() = bootstrap.onScreens
        set(value) { bootstrap.onScreens = value }

    /** Ends the session, then the data log, then the screens, the microphones and the sound. */
    override fun close() {
        bootstrap.close()
        data.close()
        sink.close()
    }
}
