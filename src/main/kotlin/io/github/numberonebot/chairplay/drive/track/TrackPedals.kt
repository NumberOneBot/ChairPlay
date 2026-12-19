package io.github.numberonebot.chairplay.drive.track

/** The pedals at a moment of a recording, 0 at rest to 1 pressed fully. */
data class TrackPedals(val throttle: Double, val brake: Double)

// Speed change is measured over one second around the moment, to smooth a recording's jitter.
private const val HALF_WINDOW_SECONDS = 0.5
// m/s²: acceleration that reads as full throttle, and deceleration that reads as full brake.
private const val FULL_THROTTLE = 3.0
private const val FULL_BRAKE = 8.0
// m/s²: deceleration up to this is coasting (drag and rolling), with no brake.
private const val COASTING = 1.5

/**
 * The pedals [seconds] into the recording.
 *
 * Recorded pedals win, a missing one at rest. Otherwise they come from the speed change:
 * gain as throttle, slowing beyond coasting as brake.
 */
fun TrackRecording.pedals(seconds: Double): TrackPedals {
    val sample = at(seconds)
    if (sample.throttle != null || sample.brake != null) return TrackPedals(sample.throttle ?: 0.0, sample.brake ?: 0.0)
    val from = (seconds - HALF_WINDOW_SECONDS).coerceAtLeast(0.0)
    val to = (seconds + HALF_WINDOW_SECONDS).coerceAtMost(duration)
    if (to <= from) return TrackPedals(0.0, 0.0)
    // shortcut: a gap between segments reads as a stop around it, so its edges show the brake; fine for the samples.
    val gain = (at(to).speed - at(from).speed) / (to - from)
    return TrackPedals(
        throttle = (gain / FULL_THROTTLE).coerceIn(0.0, 1.0),
        brake = ((-gain - COASTING) / (FULL_BRAKE - COASTING)).coerceIn(0.0, 1.0),
    )
}
