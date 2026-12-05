package io.github.numberonebot.chairplay.notifications

/** One iPhone notification as Windows shows it: its app's name, title, and message; [popup] false keeps it off screen. */
data class IphoneNotice(val uid: Long, val app: String, val title: String, val message: String, val popup: Boolean)

/**
 * The iPhone's notifications in Windows' notifications, as the calls' (owner, 2026-12-05): each new one pops up, one
 * changed is replaced quietly, one the iPhone removes is taken out. Left out: the ones already on the iPhone as the
 * link starts, and the calls, whose notices come from the CarPlay session. Each notification's text is asked of the
 * iPhone ([write] to Control Point), one request at a time, and its app's name once.
 */
internal class IphoneNotices(
    private val write: (ByteArray) -> Unit,
    private val show: (IphoneNotice) -> Unit,
    private val remove: (Long) -> Unit,
) {
    private sealed interface Waiting {
        data class Text(val uid: Long, val popup: Boolean) : Waiting
        data class Name(val text: AncsAnswer.Attributes, val popup: Boolean) : Waiting
    }

    private val queue = ArrayDeque<Waiting.Text>()
    private val answers = AncsAnswers()
    private val names = HashMap<String, String>()
    private val shown = HashSet<Long>()
    private var waiting: Waiting? = null

    /** A Notification Source packet. */
    @Synchronized
    fun source(bytes: ByteArray) {
        val event = AncsEvent.parse(bytes) ?: return
        if (event.kind == AncsEvent.Kind.REMOVED) {
            queue.removeAll { it.uid == event.uid }
            if (shown.remove(event.uid)) remove(event.uid)
            return
        }
        if (event.preExisting || event.call) return
        // Delivered quietly on the iPhone, quietly here too: into the notification center (owner, 2026-12-05).
        queue += Waiting.Text(event.uid, popup = event.kind == AncsEvent.Kind.ADDED && !event.silent)
        next()
    }

    /** A Data Source packet. */
    @Synchronized
    fun data(bytes: ByteArray) {
        when (val answer = answers.add(bytes)) {
            is AncsAnswer.Attributes -> {
                val asked = waiting as? Waiting.Text ?: return
                if (asked.uid != answer.uid) return
                val name = names[answer.appId]
                if (name != null) done(answer, name, asked.popup) else {
                    waiting = Waiting.Name(answer, asked.popup)
                    write(Ancs.appNameRequest(answer.appId))
                }
            }
            is AncsAnswer.AppName -> {
                names[answer.appId] = answer.name.ifBlank { answer.appId }
                val asked = waiting as? Waiting.Name ?: return
                if (asked.text.appId == answer.appId) done(asked.text, names.getValue(answer.appId), asked.popup)
            }
            null -> {}
        }
    }

    /** The answer awaited did not come: the notification goes with its app's id, or is given up, and the next asked. */
    @Synchronized
    fun stalled() {
        (waiting as? Waiting.Name)?.let { done(it.text, it.text.appId, it.popup) } ?: run { waiting = null }
        answers.reset()
        next()
    }

    /** Whether an answer is awaited. */
    val busy: Boolean @Synchronized get() = waiting != null

    private fun done(text: AncsAnswer.Attributes, app: String, popup: Boolean) {
        waiting = null
        shown += text.uid
        show(IphoneNotice(text.uid, app, text.title, text.message, popup))
        next()
    }

    private fun next() {
        if (waiting != null) return
        val text = queue.removeFirstOrNull() ?: return
        waiting = text
        write(Ancs.attributesRequest(text.uid))
    }
}
