package io.github.numberonebot.chairplay.carplay

import com.shilapi.xcertplay.airplay.AirPlaySession
import com.shilapi.xcertplay.airplay.AirPlaySessionListener
import io.github.numberonebot.chairplay.appLog
import io.github.numberonebot.chairplay.log
import io.github.numberonebot.chairplay.log.LogLevel

/**
 * What the app hears of CarPlay's sessions besides the link (WirelessBootstrap.onLink): their coming and going in the
 * log, DiPlay's own log and transport errors, and [carButton], CarPlay asking for the car's own screen: the driver
 * tapped the car button on its home screen, or pressed Back with nothing left to go back to there, as a car's Back
 * leaves CarPlay for the car's menu. While [carButtonShown] is false (car.button off) such a request opens nothing; one
 * within 300 ms of a Back (CarBack) opens nothing while [backLeaves] is false (car.button.back off, owner 2026-12-13).
 */
internal fun carPlaySessions(carButton: () -> Unit, carButtonShown: () -> Boolean, backLeaves: () -> Boolean = { true }) = object : AirPlaySessionListener {
    override val wantsTrace: Boolean get() = appLog.level == LogLevel.TRACE

    override fun onSessionActive(session: AirPlaySession) = log("AirPlay session active")

    override fun onSessionEnded(session: AirPlaySession) = log("AirPlay session ended")

    override fun onHostUiRequested(session: AirPlaySession) {
        // How long after a Back the iPhone asks, to check the window against (owner, 2026-12-13).
        log("CarPlay asked for ChairPlay's screen, ${CarBack.sinceMillis()?.let { "$it ms after the last Back" } ?: "no Back yet"}")
        when {
            !carButtonShown() -> log("car.button is off, so it stays")
            !backLeaves() && CarBack.justPressed() -> log("right after Back, and car.button.back is off, so it stays")
            else -> carButton()
        }
    }

    override fun onTransportError(message: String) = appLog.error("AirPlay transport error: $message")

    override fun onDebugLog(message: String) = appLog.fromDiPlay(message)
}
