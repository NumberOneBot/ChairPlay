package io.github.numberonebot.chairplay.bridge

/**
 * Decides what a game's car display shows, CarPlay, the app's own screen, or the car's own, as a real head unit does.
 *
 * It starts on CarPlay.
 *  - [carButton] (CarPlay's car button, Back on CarPlay's home, or the game's): the car's screen;
 *  - [voice] (Siri or a call): CarPlay while it lasts, as CarPlay borrows a car's screen;
 *  - [carPlay] (the game's CarPlay button): CarPlay;
 *  - [appButton] (the game's): the app's screen, once [app] offers one.
 * Each change goes to [publish] as [CARPLAY], [APP] or [CAR]. The iPhone is not told and keeps sending its picture.
 */
class BridgeScreen(private val publish: (Int) -> Unit) {
    private var chosen = CARPLAY
    private var app = false
    private var voice = false
    private var shown = CARPLAY

    /** Whether anything but CarPlay shows. */
    val carShown: Boolean @Synchronized get() = shown != CARPLAY

    /** Whether the app's screen shows: in its turn, or in CarPlay's place with no iPhone ([phone] false). */
    @Synchronized fun appShown(phone: Boolean): Boolean = shown == APP || (app && !phone && shown == CARPLAY)

    @Synchronized fun carButton() = update { chosen = CAR }

    @Synchronized fun carPlay() = update { chosen = CARPLAY }

    @Synchronized fun appButton() = update { if (app) chosen = APP }

    /** Whether the app has a screen of its own to show; without it the car's own stands in its place. */
    @Synchronized fun app(offered: Boolean) = update {
        app = offered
        if (!offered && chosen == APP) chosen = CAR
    }

    /**
     * The car-screen key: CarPlay, the app's screen if it has one, the car's; during Siri or a call it shows once they end.
     *
     * With no iPhone ([phone] false) the app's screen stands in CarPlay's place, so it has no turn of its own.
     */
    @Synchronized fun toggle(phone: Boolean = true) = update {
        chosen = when {
            chosen == CAR -> CARPLAY
            chosen == CARPLAY && app && phone -> APP
            else -> CAR
        }
    }

    @Synchronized fun voice(active: Boolean) = update { voice = active }

    private fun update(change: () -> Unit) {
        change()
        val now = if (voice) CARPLAY else chosen
        if (now == shown) return
        shown = now
        publish(now)
    }

    companion object {
        const val CARPLAY = 0
        const val CAR = 1
        const val APP = 2
    }
}
