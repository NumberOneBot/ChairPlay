package io.github.numberonebot.chairplay.drive

/**
 * The car while a game drives it with the GPS off, for the gauges only: where it was is kept ([begin]) and put back
 * ([giveBack]) as the game leaves, and [active] holds back saving the game's place as the user's start.
 */
internal class DrivingGuest(private val drive: Drive) {
    @Volatile private var before: DriveSnapshot? = null

    val active get() = before != null

    fun begin() { if (before == null) before = drive.snapshot() }

    /** A start found while a game drives: the car goes back to it, not to where it stood unplaced. */
    fun rebase() { if (before != null) before = drive.snapshot() }

    fun giveBack() {
        val was = before ?: return
        before = null
        drive.stop()
        drive.place(was.position, was.car.headingDegrees)
    }

    /** The GPS turned on, the game drives as it does on: its place is the car's. */
    fun end() { before = null }
}
