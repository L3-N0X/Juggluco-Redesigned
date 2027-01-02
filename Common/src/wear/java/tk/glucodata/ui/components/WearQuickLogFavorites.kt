package tk.glucodata.ui.components

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.ui.model.LabelConfig
import tk.glucodata.ui.model.LogLabel

/** How many labels the home screen offers next to "More". */
const val QUICK_LOG_SLOTS = 2

/**
 * A label the user put on the home screen.
 *
 * A label has no id, only a position, and entries stay with the position. So a label whose name
 * changed is still the same favorite. A position can also be given up and taken by a new label
 * though, which is what [missing] is for: once the label was seen gone, only its name brings it
 * back. The name is the short one, because that is what native holds; the full one reaches a
 * watch separately and later.
 */
@Immutable
data class QuickLogFavorite(val index: Int, val shortName: String, val missing: Boolean = false)

/** What the home screen offers: the labels used most, or the [favorites] in the user's order. */
@Immutable
data class QuickLogChoice(
    val useFavorites: Boolean = false,
    /** Kept while [useFavorites] is off, so switching back brings them back. */
    val favorites: List<QuickLogFavorite> = emptyList()
)

/**
 * The label behind each of the favorites, null where it is gone. Never the same label twice.
 *
 * The surest matches go first, so a favorite that is only recognized by its position never takes
 * a label another one still knows by name.
 */
fun List<QuickLogFavorite>.resolve(labels: List<LogLabel>): List<LogLabel?> {
    val found = arrayOfNulls<LogLabel>(size)
    fun match(find: (QuickLogFavorite) -> LogLabel?) = forEachIndexed { slot, favorite ->
        if (found[slot] == null) found[slot] = find(favorite)?.takeIf { it !in found }
    }
    match { favorite -> labels.find { it.index == favorite.index && it.shortName == favorite.shortName } }
    // The labels were put in another order, or come from another phone now.
    match { favorite -> labels.filter { it.shortName == favorite.shortName && it.shortName.isNotBlank() }.singleOrNull() }
    match { favorite -> if (favorite.missing) null else labels.find { it.index == favorite.index } }
    return found.toList()
}

/** The favorites brought up to date with [labels]: renamed, moved, or marked as missing. */
fun QuickLogChoice.follow(labels: List<LogLabel>): QuickLogChoice {
    // Without any labels they have not been read yet, which says nothing about the favorites.
    if (labels.isEmpty() || favorites.isEmpty()) return this
    val resolved = favorites.resolve(labels)
    return copy(favorites = favorites.mapIndexed { slot, favorite ->
        resolved[slot]?.toFavorite() ?: favorite.copy(missing = true)
    })
}

/**
 * The labels on the home screen, in order. [targets] is everything that can be logged, the most
 * used first, and fills in for each favorite that is gone.
 */
fun QuickLogChoice.homeTargets(targets: List<QuickLogTarget>): List<QuickLogTarget> {
    val chosen = if (useFavorites) favorites.resolve(targets.map { it.label }) else emptyList()
    val spare = targets.filter { it.label !in chosen }.iterator()
    return (0 until QUICK_LOG_SLOTS).mapNotNull { slot ->
        chosen.getOrNull(slot)?.let { label -> targets.find { it.label == label } }
            ?: if (spare.hasNext()) spare.next() else null
    }
}

/** Switches to favorites, which start out as what the home screen shows while none were picked. */
fun QuickLogChoice.withFavorites(targets: List<QuickLogTarget>): QuickLogChoice {
    val on = copy(useFavorites = true)
    if (favorites.size >= QUICK_LOG_SLOTS) return on
    return on.copy(favorites = on.homeTargets(targets).map { it.label.toFavorite() })
}

/**
 * Puts [label] in [slot]. If the other slot has it already the two change places, so a label is
 * never there twice and the order can be turned around in one step.
 */
fun QuickLogChoice.withFavorite(slot: Int, label: LogLabel, labels: List<LogLabel>): QuickLogChoice {
    val next = favorites.toMutableList()
    val other = favorites.resolve(labels).indexOfFirst { it?.index == label.index }
    if (slot !in next.indices) {
        // There were fewer labels than slots so far.
        if (other < 0) next.add(label.toFavorite())
        return copy(favorites = next)
    }
    if (other >= 0) next[other] = next[slot]
    next[slot] = label.toFavorite()
    return copy(favorites = next)
}

private fun LogLabel.toFavorite() = QuickLogFavorite(index, shortName)

/** Keeps the [QuickLogChoice] of this watch. It is not synced with the phone. */
object WearQuickLogPreferences {
    private const val LOG_ID = "WearQuickLogPreferences"
    private const val PREFS = "wear_quick_log"
    private const val KEY_USE_FAVORITES = "use_favorites"
    private const val KEY_FAVORITES = "favorites"

    private val _choice = MutableStateFlow(read())
    val choice: StateFlow<QuickLogChoice> = _choice.asStateFlow()

    fun setAutomatic() = update { it.copy(useFavorites = false) }

    fun setFavorites(targets: List<QuickLogTarget>) = update { it.withFavorites(targets) }

    fun setFavorite(slot: Int, label: LogLabel, labels: LabelConfig) =
        update { it.withFavorite(slot, label, labels.loggable()) }

    /** The labels were read again: here, or after the phone changed them. */
    fun onLabels(labels: LabelConfig) = update { it.follow(labels.loggable()) }

    @Synchronized
    private fun update(change: (QuickLogChoice) -> QuickLogChoice) {
        val next = change(_choice.value)
        if (next == _choice.value) return
        _choice.value = next
        try {
            val favorites = JSONArray()
            next.favorites.forEach {
                favorites.put(JSONObject().put("i", it.index).put("s", it.shortName).put("missing", it.missing))
            }
            preferences().edit()
                .putBoolean(KEY_USE_FAVORITES, next.useFavorites)
                .putString(KEY_FAVORITES, favorites.toString())
                .apply()
        } catch (th: Throwable) {
            Log.stack(LOG_ID, "update", th)
        }
    }

    private fun read(): QuickLogChoice = try {
        val preferences = preferences()
        val favorites = JSONArray(preferences.getString(KEY_FAVORITES, null) ?: "[]")
        QuickLogChoice(
            useFavorites = preferences.getBoolean(KEY_USE_FAVORITES, false),
            favorites = (0 until favorites.length()).map { favorites.getJSONObject(it) }.map {
                QuickLogFavorite(it.getInt("i"), it.getString("s"), it.getBoolean("missing"))
            }
        )
    } catch (th: Throwable) {
        Log.stack(LOG_ID, "read", th)
        QuickLogChoice()
    }

    private fun preferences() = Applic.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
