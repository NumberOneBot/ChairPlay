package io.github.numberonebot.chairplay.gps

import io.github.numberonebot.chairplay.drive.GeoPoint
import io.github.numberonebot.chairplay.drive.GpsSettings

// What the GPS coordinator drives and reads: the two channels to the iPhone, the car, the settings and the input hold.
// The app implements these ports; the tests fake them.

/** How letting a USB simulation go ended: FAILED also covers no reply; SKIPPED means no session to close. */
enum class StepOutcome { DONE, FAILED, SKIPPED }

/**
 * Whether a channel could start now; [reason] is null when it could.
 *
 * [sessionGps] is CarPlay's: whether the connected session identified with the GPS, null without a session.
 * [device] is USB's: the iPhone attached.
 */
data class ChannelState(
    val reason: GpsReason?,
    val sessionGps: Boolean? = null,
    val device: UsbDeviceView? = null,
)

/** A channel to the iPhone; at most one writer runs in all, and only the coordinator starts and stops it. */
interface GpsChannel {
    val method: GpsMethod

    /** Cheap and without a probe: CarPlay's session, or USB's attached device as last seen. */
    fun state(): ChannelState

    /** Starts the writer from [seed]; [device] is USB's prepared iPhone. Returns null when started, else why not. */
    fun start(seed: GeoPoint, device: UsbDevice?): GpsReason?

    /** Stops the writer and waits, bounded, for a send in flight; after it returns nothing more is sent. */
    fun quiesce()

    /**
     * Closes USB's session, bounded; the simulated position is not cleared.
     *
     * Returns [StepOutcome.SKIPPED] with no session, and always for CarPlay.
     */
    fun release(onStage: (OperationStage) -> Unit): StepOutcome

    val running: Boolean

    /** Commands the channel took this run. */
    val sends: Long

    /** Set by the coordinator; called when the state changes on its own, such as a session coming or a cable going. */
    var onChanged: () -> Unit
}

/** The one car both channels send. */
interface GpsCar {
    /** Where the car is; null while placed is false, as 0,0 then is a placeholder, not a place. */
    fun position(): GeoPoint?
}

/** The gps.* settings as saved; the coordinator saves its own keys only through [save]. */
interface GpsSettingsStore {
    fun current(): GpsSettings
    fun save(changes: Map<String, String>)
}

/** Stops the car while an operation runs; the window stays live. */
interface InputHold {
    fun hold()
    fun release()

    companion object {
        val NONE = object : InputHold {
            override fun hold() {}
            override fun release() {}
        }
    }
}
