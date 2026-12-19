package io.github.numberonebot.chairplay.drive

import kotlin.math.min

/** The car at one moment, for the gauges, the GPS page and the iPhone's location. */
data class DriveSnapshot(val position: GeoPoint, val car: CarState, val input: CarInput)

/**
 * A [CarModel] placed on the earth; thread-safe.
 *
 * The window loop sets [input] and calls [advance] each pass. The iPhone's location reads [snapshot].
 */
class Drive(
    spec: CarSpec,
    start: GeoPoint,
    headingDegrees: Double,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    var spec: CarSpec = spec
        private set
    private val lock = Any()
    private var car = CarModel(spec, CarState(headingDegrees = headingDegrees, parked = true))
    private var position = start
    private var lastNanos: Long? = null

    @Volatile var input = CarInput()

    val moving: Boolean get() = synchronized(lock) { car.state.speed != 0.0 }

    /**
     * Moves the car by the time since the last call, in steps of at most [STEP_SECONDS].
     *
     * A longer pause (window dragged, app stalled) counts as [MAX_GAP_SECONDS], so the car never jumps down the road.
     */
    fun advance(): Unit = synchronized(lock) {
        val now = nanoTime()
        val last = lastNanos
        lastNanos = now
        if (last != null) {
            var left = ((now - last) / 1e9).coerceIn(0.0, MAX_GAP_SECONDS)
            while (left > 1e-9) {
                val dt = min(left, STEP_SECONDS)
                val state = car.step(input, dt)
                position = position.moved(state.headingDegrees, car.lastMeters)
                left -= dt
            }
        }
    }

    fun snapshot(): DriveSnapshot = synchronized(lock) { DriveSnapshot(position, car.state, input) }

    /** Puts the car at [start], parked: a new start from the settings. */
    fun place(start: GeoPoint, headingDegrees: Double): Unit = synchronized(lock) {
        car = CarModel(spec, CarState(headingDegrees = headingDegrees, parked = true))
        position = start
    }

    /** Turns the car where it is, keeping its speed: a heading typed on the GPS page. */
    fun turn(headingDegrees: Double): Unit = synchronized(lock) {
        car = CarModel(spec, car.state.copy(headingDegrees = headingDegrees))
    }

    /** Stops and parks the car where it is. */
    fun stop(): Unit = synchronized(lock) {
        car = CarModel(spec, CarState(headingDegrees = car.state.headingDegrees, parked = true))
    }

    /**
     * Puts telemetry's position, heading, speed (m/s, negative backing up) and gear on the car.
     *
     * [preserveRpm] keeps a recorded rpm below idle as it is.
     */
    fun follow(
        position: GeoPoint, headingDegrees: Double, speed: Double, rpm: Double?, gear: Int?, input: CarInput = CarInput(),
        preserveRpm: Boolean = false,
    ): Unit = synchronized(lock) {
        car = CarModel(
            spec, CarState(speed, headingDegrees, rpm ?: 0.0, gear ?: 1, parked = false),
            preserveRpm = preserveRpm && rpm != null,
        )
        this.position = position
        this.input = input
        lastNanos = nanoTime()
    }

    /** Rebuilds the car from [spec] where it is, keeping its speed: a new power or mass from the settings. */
    fun respec(spec: CarSpec): Unit = synchronized(lock) {
        this.spec = spec
        car = CarModel(spec, car.state)
    }

    companion object {
        private const val STEP_SECONDS = 1.0 / 60
        private const val MAX_GAP_SECONDS = 0.1
    }
}
