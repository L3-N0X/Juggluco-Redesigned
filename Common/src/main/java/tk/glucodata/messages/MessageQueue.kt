package tk.glucodata.messages

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One message for the user, with at most one action ("Undo", "Try again"). */
class UserMessage internal constructor(
    val id: Long,
    val text: String,
    val actionLabel: String?,
    val action: Runnable?,
    internal var lastSeen: Long
) {
    /** Milliseconds it has been on a screen the user was looking at. */
    internal var seenFor: Long = 0
}

/**
 * The messages waiting to be read, oldest first. Only time spent on a visible screen counts as
 * shown, so nothing is lost while the app is rebuilding its screen or a dialog is in front. What
 * nobody saw within [STALE_AFTER_MS] is dropped: a message about something long past only confuses.
 */
class MessageQueue(private val clock: () -> Long) {
    private val waiting = ArrayDeque<UserMessage>()
    private val _current = MutableStateFlow<UserMessage?>(null)
    private var nextId = 1L

    val current: StateFlow<UserMessage?> = _current.asStateFlow()

    @Synchronized
    fun add(text: String, actionLabel: String? = null, action: Runnable? = null) {
        dropStale()
        if (action == null) {
            waiting.firstOrNull { it.action == null && it.text == text }?.let { same ->
                // The same thing happened again: show it longer rather than twice.
                same.seenFor = 0
                same.lastSeen = clock()
                return
            }
        }
        waiting += UserMessage(nextId++, text, actionLabel.takeIf { action != null }, action, clock())
        publish()
    }

    /** Drops what was waiting for a screen for too long. */
    @Synchronized
    fun dropStale() {
        val now = clock()
        if (waiting.removeAll { now - it.lastSeen > STALE_AFTER_MS }) publish()
    }

    /**
     * Counts [elapsed] milliseconds on screen for message [id] and ends it once it was up long
     * enough. [timeoutFor] turns the plain duration into the one the accessibility settings ask for.
     */
    @Synchronized
    fun shown(id: Long, elapsed: Long, timeoutFor: (UserMessage, Long) -> Long = { _, ms -> ms }) {
        val message = waiting.firstOrNull()?.takeIf { it.id == id } ?: return
        val now = clock()
        message.seenFor += elapsed
        // Whoever waits behind it is waiting for its turn, not for the user.
        waiting.forEach { it.lastSeen = now }
        if (message.seenFor >= timeoutFor(message, duration(message))) finish(id)
    }

    @Synchronized
    fun finish(id: Long) {
        if (waiting.removeAll { it.id == id }) publish()
    }

    private fun duration(message: UserMessage): Long = when {
        waiting.size == 1 -> (message.text.length * MS_PER_CHARACTER).coerceIn(MIN_SHOWN_MS, MAX_SHOWN_MS)
        message.action != null -> HURRIED_ACTION_MS
        else -> HURRIED_MS
    }

    private fun publish() {
        _current.value = waiting.firstOrNull()
    }

    companion object {
        const val STALE_AFTER_MS = 2 * 60_000L
        const val MS_PER_CHARACTER = 60L
        const val MIN_SHOWN_MS = 4_000L
        const val MAX_SHOWN_MS = 10_000L

        /** How long a message stays when the next one is already waiting. */
        const val HURRIED_MS = 2_500L
        const val HURRIED_ACTION_MS = 4_000L
    }
}
