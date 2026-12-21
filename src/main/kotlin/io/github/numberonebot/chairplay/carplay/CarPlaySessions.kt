package io.github.numberonebot.chairplay.carplay

import com.shilapi.xcertplay.airplay.AirPlaySession
import com.shilapi.xcertplay.airplay.AirPlaySessionListener
import io.github.numberonebot.chairplay.appLog
import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.warn

/**
 * What the app hears of CarPlay's sessions besides the link (WirelessBootstrap.onLink).
 *
 * Their coming and going, DiPlay's own log, and transport errors go to the log. [carButton] is CarPlay asking for the
 * car's own screen. It comes when the driver taps the car button on CarPlay's home screen. It also comes on a Back
 * with nothing left to go back to, as a car's Back leaves CarPlay for the car's menu. Such a request opens nothing:
 *  - while [carButtonShown] is false (car.button off);
 *  - within 300 ms of a Back (CarBack) while [backLeaves] is false (car.button.back off).
 */
internal fun carPlaySessions(
    carButton: () -> Unit,
    carButtonShown: () -> Boolean,
    backLeaves: () -> Boolean = { true },
) = object : AirPlaySessionListener {
    override val wantsTrace: Boolean get() = appLog.level == LogLevel.TRACE

    override fun onSessionActive(session: AirPlaySession) = warn("AirPlay session active")

    override fun onSessionEnded(session: AirPlaySession) = warn("AirPlay session ended")

    override fun onHostUiRequested(session: AirPlaySession) {
        log("CarPlay asked for ChairPlay's screen")
        when {
            !carButtonShown() -> log("car.button is off, so it stays")
            !backLeaves() && CarBack.justPressed() -> log("right after Back, and car.button.back is off, so it stays")
            else -> carButton()
        }
    }

    override fun onTransportError(message: String) = appLog.error("AirPlay transport error: $message")

    override fun onDebugLog(message: String) = appLog.fromDiPlay(message)
}
