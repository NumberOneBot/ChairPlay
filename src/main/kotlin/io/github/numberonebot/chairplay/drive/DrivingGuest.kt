package io.github.numberonebot.chairplay.drive

/**
 * Lends the car to a game while the GPS is off, for the gauges only, then puts it back.
 *
 * [begin] keeps where the car was and [giveBack] restores it when the game leaves.
 * While [active], the game's place is never saved as the user's start.
 */
internal class DrivingGuest(private val drive: Drive) {
    @Volatile private var before: DriveSnapshot? = null

    val active get() = before != null

    fun begin() { if (before == null) before = drive.snapshot() }

    /** A start found while a game drives: the car goes back there, not to where it stood unplaced. */
    fun rebase() { if (before != null) before = drive.snapshot() }

    fun giveBack() {
        val was = before ?: return
        before = null
        drive.stop()
        drive.place(was.position, was.car.headingDegrees)
    }

    /** With the GPS on, the game's place becomes the car's for good. */
    fun end() { before = null }
}
