package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.drive.track.TrackPhase
import io.github.numberonebot.chairplay.drive.track.TrackPlayer
import io.github.numberonebot.chairplay.drive.track.TrackRecording
import io.github.numberonebot.chairplay.drive.track.pedals
import java.util.concurrent.atomic.AtomicReference

/**
 * Drives the car from the recording loaded on the GPS page.
 *
 * While it plays or pauses, the car sits where the recording is, and the keys and gamepad drive nothing.
 * Loading parks the car at the recording's start.
 * When it stops or another file replaces it, the car stands where it is (at the end, on the last point).
 * [remember] then saves that place.
 * Losing [live] or a GPS operation's hold pauses it; it does not resume by itself.
 */
internal class DrivingTrack(
    private val drive: Drive,
    private val nanoTime: () -> Long,
    private val placed: () -> Unit,
    private val remember: (DriveSnapshot) -> Unit,
) {
    private data class Loaded(val player: TrackPlayer, val showGauges: Boolean = true)
    private val loaded = AtomicReference<Loaded?>()

    val player: TrackPlayer? get() = loaded.get()?.player
    val gaugeLimits: GaugeLimits? get() = loaded.get()?.takeIf { it.showGauges }?.player?.recording?.gaugeLimits

    // True while the track has the car. Window loop thread only.
    private var tracking = false

    /**
     * True when a track may drive the car: USB output active and sending, where the GPS page shows playback.
     *
     * Leaving USB pauses a playing track.
     */
    @Volatile var live: () -> Boolean = { true }

    /** Loads [recording] stopped, and parks the car on its first point facing its way. */
    fun load(recording: TrackRecording) {
        loaded.set(Loaded(TrackPlayer(recording, nanoTime)))
        val start = recording.at(0.0)
        drive.input = CarInput()
        drive.place(start.position, start.heading)
        placed()
    }

    /**
     * Hands the gauges to the source that now drives the car.
     *
     * Compare-and-set, so a track opened at the same moment keeps its gauges.
     */
    fun releaseGauges() {
        val current = loaded.get() ?: return
        if (current.showGauges) loaded.compareAndSet(current, current.copy(showGauges = false))
    }

    /** Pauses a playing track during a GPS operation, so its clock does not run through the hold. */
    fun hold() {
        val current = player ?: return
        current.pause()
        if (tracking && current.phase == TrackPhase.STOPPED) release(current)
    }

    /**
     * Returns the player that drives the car this pass, or null.
     *
     * When the track lets go, the car stands where it is and its place is saved.
     */
    fun driver(on: Boolean): TrackPlayer? {
        val player = player
        val drives = on && live()
        if (player != null && player.owns && !drives) player.pause()
        if (drives && player != null && player.owns) return player
        if (tracking) release(player)
        return null
    }

    /** Puts the car where [player]'s recording is now; frame pace while playing, null (wait) while paused. */
    fun pass(player: TrackPlayer): Double? {
        if (player.phase == TrackPhase.PLAYING) {
            val current = loaded.get()
            if (current?.player === player && !current.showGauges) {
                loaded.compareAndSet(current, current.copy(showGauges = true))
            }
        }
        player.advance()
        val (phase, time) = player.state()
        if (phase == TrackPhase.STOPPED) {
            release(player, time)
            return DriveControl.FRAME_SECONDS
        }
        val sample = player.recording.at(time)
        val playing = phase == TrackPhase.PLAYING
        val speed = if (playing) sample.speed else 0.0
        val pedals = if (playing) player.recording.pedals(time).let { CarInput(it.throttle, it.brake) } else CarInput()
        drive.follow(sample.position, sample.heading, speed, sample.rpm, sample.gear, pedals, preserveRpm = true)
        placed()
        tracking = true
        return if (playing) DriveControl.FRAME_SECONDS else null
    }

    private fun release(player: TrackPlayer?, time: Double? = player?.time) {
        tracking = false
        val finished = player?.recording?.takeIf { time == it.duration }
        if (finished != null) {
            val last = finished.at(finished.duration)
            drive.input = CarInput()
            drive.place(last.position, last.heading)
            placed()
        } else {
            drive.stop()
        }
        remember(drive.snapshot())
    }
}
