package io.github.numberonebot.chairplay.bridge

/**
 * Decides what a game's car display shows, CarPlay or the car's own screen, as a real head unit does.
 *
 * It starts on CarPlay.
 *  - [carButton] (CarPlay's car button, Back on CarPlay's home, or the game's): the car's screen;
 *  - [voice] (Siri or a call): CarPlay while it lasts, as CarPlay borrows a car's screen;
 *  - [carPlay] (the game's CarPlay button): CarPlay.
 * Each change goes to [publish] as [CARPLAY] or [CAR]. The iPhone is not told and keeps sending its picture.
 */
class BridgeScreen(private val publish: (Int) -> Unit) {
    private var car = false
    private var voice = false
    private var shown = CARPLAY

    val carShown: Boolean @Synchronized get() = shown == CAR

    @Synchronized fun carButton() = update { car = true }

    @Synchronized fun carPlay() = update { car = false }

    /** The car-screen key flips the player's choice; during Siri or a call it shows once they end. */
    @Synchronized fun toggle() = update { car = !car }

    @Synchronized fun voice(active: Boolean) = update { voice = active }

    private fun update(change: () -> Unit) {
        change()
        val now = if (car && !voice) CAR else CARPLAY
        if (now == shown) return
        shown = now
        publish(now)
    }

    companion object {
        const val CARPLAY = 0
        const val CAR = 1
    }
}
