package io.github.numberonebot.chairplay.drive

/** Builds the gauges' view: readings from [engine], place, heading and steering from [car]. */
internal fun gaugeView(
    settings: GpsSettings, engine: DriveSnapshot, car: DriveSnapshot, redlineRpm: Double, size: GaugeSize,
    limits: GaugeLimits,
) = GaugeView(
    speedKmh = engine.car.speedKmh,
    rpm = engine.car.rpm,
    gear = engine.car.gearName,
    throttle = engine.input.throttle,
    brake = engine.input.brake,
    headingDegrees = car.car.headingDegrees,
    speedometer = limits.speedometer(settings.units, settings.design.speedometer),
    tachometer = limits.tachometer(redlineRpm, settings.design.tachometer),
    position = car.position,
    size = size,
    steer = car.input.steer,
    wheelMode = settings.wheel,
    units = settings.units,
    design = settings.design,
)

/**
 * The Experiments page's gauges demo: large gauges over a made-up run, needing no GPS or iPhone.
 *
 * The run uses its own [Drive], so the real car stays put and the iPhone hears nothing.
 * It loops: full throttle for [THROTTLE_SECONDS], brake to a stop, pause, and again.
 * The place and heading are the real car's.
 */
class GaugeDemo(private val driving: Driving, private val nanoTime: () -> Long = System::nanoTime) {
    @Volatile private var engine: Drive? = null
    private var phaseStarted = 0L
    private var braking = false
    private var stoppedAt: Long? = null
    private var thread: Thread? = null

    val playing: Boolean get() = engine != null

    /** The gauges' view while the demo plays, else null. */
    fun view(): GaugeView? {
        val engine = engine ?: return null
        return gaugeView(
            driving.settings, engine.snapshot(), driving.drive.snapshot(), engine.spec.redlineRpm, GaugeSize.LARGE, GaugeLimits.DEFAULT,
        )
    }

    /** Plays until [stop], calling [repaint] after each frame. */
    @Synchronized
    fun start(repaint: () -> Unit) {
        stop()
        begin()
        thread = Thread({
            try {
                while (!Thread.currentThread().isInterrupted) {
                    step()
                    repaint()
                    Thread.sleep(FRAME_MILLIS)
                }
            } catch (_: InterruptedException) {
            }
        }, "gauge-demo").apply {
            isDaemon = true
            start()
        }
    }

    /** Ends the demo; the gauges go back to drive mode's, or hide. */
    @Synchronized
    fun stop() {
        thread?.interrupt()
        thread = null
        end()
    }

    /** A new run from a standstill, at the car's place and heading. */
    internal fun begin() {
        val car = driving.drive.snapshot()
        engine = Drive(driving.settings.driven, car.position, car.car.headingDegrees, nanoTime)
        phaseStarted = nanoTime()
        braking = false
        stoppedAt = null
    }

    internal fun end() {
        engine = null
    }

    /** Sets the pedals for the current phase and moves the engine one frame. */
    internal fun step() {
        val engine = engine ?: return
        val now = nanoTime()
        val state = engine.snapshot().car
        when {
            !braking && now - phaseStarted >= (THROTTLE_SECONDS * 1e9).toLong() -> braking = true
            braking && state.speed <= 0.0 -> {
                val stopped = stoppedAt ?: now.also { stoppedAt = it }
                if (now - stopped >= (PAUSE_SECONDS * 1e9).toLong()) {
                    braking = false
                    stoppedAt = null
                    phaseStarted = now
                }
            }
        }
        engine.input = when {
            !braking -> CarInput(throttle = 1.0)
            stoppedAt == null -> CarInput(brake = 1.0)
            else -> CarInput()
        }
        engine.advance()
    }

    companion object {
        /** Long enough to climb the gears well past 100 km/h. */
        const val THROTTLE_SECONDS = 6.0
        const val PAUSE_SECONDS = 1.0
        private const val FRAME_MILLIS = 16L
    }
}
