package io.github.numberonebot.chairplay

/** How long a sound on the alternate audio stream plays before it counts as a notification's: past a tap's. */
private const val NOTIFICATION_AFTER_MILLIS = 500L

/**
 * A notification's sound, told apart by its shape alone, as the iPhone says nothing else of one (owner, 2026-12-01):
 * a sound on its alternate audio stream (type 101) that still plays half a second on, the music not ducked. A
 * message's played 2.4 to 4.2 s; a tap's 0.06 to 0.19 s; a navigation prompt's ducks the music first. [notified] hears
 * true at that half second and false as the sound stops. [after] runs a task that many milliseconds later.
 */
class NotificationSound(
    private val after: (Long, () -> Unit) -> Unit,
    private val notified: (Boolean) -> Unit,
) {
    // Each sound's own number, so a check due for an earlier one never counts a later one.
    private var sounds = 0L
    private var playing = 0L
    private var ducked = false
    private var speaking = false
    private var on = false

    /** The alternate audio stream started playing (true) or stopped (false). */
    @Synchronized
    fun sound(open: Boolean) {
        if (open) {
            val each = ++sounds
            playing = each
            after(NOTIFICATION_AFTER_MILLIS) { check(each) }
        } else {
            playing = 0
            if (on) {
                on = false
                notified(false)
            }
        }
    }

    /** duckAudio (true) and unduckAudio (false): a sound under ducked music is a voice prompt's. */
    @Synchronized
    fun ducked(on: Boolean) {
        ducked = on
    }

    /** Siri's stream open (true) or closed (false): a sound while she speaks is hers, with no music to duck. */
    @Synchronized
    fun speaking(on: Boolean) {
        speaking = on
    }

    @Synchronized
    private fun check(each: Long) {
        if (playing != each || ducked || speaking || on) return
        on = true
        notified(true)
    }
}
