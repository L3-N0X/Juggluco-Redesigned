package tk.glucodata.messages

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The app's in-app messages. They belong to the process, not to an activity, so a message survives
 * the activity being recreated. Every window the user can be in has a place for them
 * (`ui/components/MessageBar.kt`, or the phone's view based host for the classic screens); each
 * place registers here and only the one in front shows the message.
 *
 * Callers use `Applic.showMessage`, which works from any thread.
 */
object UserMessages {
    /** A place that can show messages. [overClassicScreen] ones lie above the Compose content. */
    class Place internal constructor(internal val overClassicScreen: Boolean) {
        internal var focused = false
    }

    private val queue = MessageQueue(SystemClock::elapsedRealtime)
    private val places = ArrayList<Place>()
    private val _front = MutableStateFlow<Front?>(null)

    /** The place to show messages in. Without [focused] something else is in front of it for now. */
    data class Front(val place: Place, val focused: Boolean)

    val current: StateFlow<UserMessage?> = queue.current
    val front: StateFlow<Front?> = _front.asStateFlow()

    fun show(text: String, actionLabel: String? = null, action: Runnable? = null) {
        if (text.isNotBlank()) queue.add(text.trim(), actionLabel, action)
    }

    fun finish(message: UserMessage) = queue.finish(message.id)

    fun register(overClassicScreen: Boolean = false): Place = synchronized(places) {
        Place(overClassicScreen).also { places += it }
    }

    fun unregister(place: Place) = synchronized(places) {
        places -= place
        choose()
    }

    fun setFocused(place: Place, focused: Boolean) = synchronized(places) {
        if (place !in places || place.focused == focused) return@synchronized
        place.focused = focused
        choose()
    }

    private fun choose() {
        val focused = places.filter { it.focused }
        val best = focused.lastOrNull { it.overClassicScreen } ?: focused.lastOrNull()
        if (best != null) {
            // Before anything can be drawn, or an outdated message would flash up.
            if (_front.value?.focused != true) queue.dropStale()
            _front.value = Front(best, true)
        } else {
            // Behind a system dialog or the notification shade a message stays where it was.
            val last = _front.value?.place?.takeIf { it in places }
            _front.value = last?.let { Front(it, false) }
        }
    }

    /**
     * Lets [message] run its time at [place]; ends with the message or when cancelled. Checks the
     * focus itself, as a window in the background no longer recomposes.
     */
    suspend fun countDown(message: UserMessage, place: Place, timeoutFor: (UserMessage, Long) -> Long) {
        while (current.value?.id == message.id) {
            val start = SystemClock.elapsedRealtime()
            delay(TICK_MS)
            if (isInSight(place)) queue.shown(message.id, SystemClock.elapsedRealtime() - start, timeoutFor)
        }
    }

    fun isInSight(place: Place): Boolean = front.value?.let { it.place === place && it.focused } == true

    private const val TICK_MS = 250L
}
