package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.titleNotice
import io.github.numberonebot.chairplay.phone.PhoneLink
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

private const val STATUS_PAGE_MILLIS = 250L

/**
 * Runs the periodic checks on [watch], four times a second.
 *
 *  - The GPS page follows the car, told by [gpsChanged] only when what it shows changed.
 *  - A game's telemetry is looked for, and the buffered audio's state read.
 *  - The [windows]' titles say "iPhone not responding" while the [active] session is silent.
 */
internal fun watchStatus(
    watch: ScheduledExecutorService,
    driving: Driving,
    audio: AppAudio,
    gpsChanged: () -> Unit,
    active: () -> PhoneLink?,
    windows: List<VideoWindow>,
) {
    val silence = LinkSilence(active) { silent ->
        windows.forEach { it.titleNotice(if (silent) "iPhone not responding" else null) }
    }
    watch.scheduleWithFixedDelay({
        driving.showPage(gpsChanged)
        driving.lookForGame()
        audio.updateBufferedAudio()
        silence.check()
    }, STATUS_PAGE_MILLIS, STATUS_PAGE_MILLIS, TimeUnit.MILLISECONDS)
}
