package tk.glucodata.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tk.glucodata.ui.model.LogLabel
import tk.glucodata.ui.model.LogType

class WearQuickLogFavoritesTest {
    private val carbs = label(0, "Carbs", LogType.CARBS)
    private val bolus = label(2, "Bolus", LogType.RAPID_INSULIN)
    private val basal = label(3, "Basal", LogType.BASAL_INSULIN)
    private val sport = label(4, "Sport")
    private val coffee = label(7, "Coffee")
    private val labels = listOf(carbs, bolus, basal, sport, coffee)

    private fun label(index: Int, short: String, type: LogType = LogType.CUSTOM) =
        LogLabel(index, "$short in full", short, type, weight = 0f, roundTo = 0f)

    private fun favorites(vararg chosen: LogLabel) =
        QuickLogChoice(true, chosen.map { QuickLogFavorite(it.index, it.shortName) })

    /** What the home screen shows when [labels] is also the order they are used in. */
    private fun QuickLogChoice.home(labels: List<LogLabel>): List<String> =
        homeTargets(labels.map { QuickLogTarget(it, null) }).map { it.label.shortName }

    private fun List<LogLabel>.rename(index: Int, short: String) =
        map { if (it.index == index) label(index, short, it.type) else it }

    @Test
    fun automaticIsTheDefaultAndTakesTheMostUsed() {
        assertEquals(listOf("Carbs", "Bolus"), QuickLogChoice().home(labels))
        assertEquals(listOf("Carbs", "Bolus"), favorites(coffee, sport).copy(useFavorites = false).home(labels))
        assertEquals(listOf("Carbs"), QuickLogChoice().home(listOf(carbs)))
        assertEquals(emptyList<String>(), QuickLogChoice().home(emptyList()))
    }

    @Test
    fun favoritesKeepTheUsersOrder() {
        assertEquals(listOf("Coffee", "Carbs"), favorites(coffee, carbs).home(labels))
    }

    @Test
    fun aDeletedFavoriteFallsBackInItsSlotOnlyAndWithoutADuplicate() {
        assertEquals(listOf("Carbs", "Sport"), favorites(coffee, sport).home(labels - coffee))
        assertEquals(listOf("Bolus", "Carbs"), favorites(coffee, carbs).home(labels - coffee))
        assertEquals(listOf("Carbs", "Bolus"), favorites(carbs, coffee).home(labels - coffee))
        assertEquals(listOf("Carbs", "Bolus"), favorites(coffee, sport).home(labels - coffee - sport))
    }

    @Test
    fun aRenamedLabelStaysAFavorite() {
        val renamed = labels.rename(4, "Yoga")
        val choice = favorites(sport, carbs).follow(renamed)
        assertEquals(listOf("Yoga", "Carbs"), choice.home(renamed))
        assertEquals(QuickLogFavorite(4, "Yoga"), choice.favorites[0])
    }

    @Test
    fun aNewLabelInThePlaceOfADeletedOneIsNotAFavorite() {
        val gone = favorites(coffee, sport).follow(labels - coffee)
        assertTrue(gone.favorites[0].missing)
        val reused = labels.rename(7, "Ketones")
        assertEquals(listOf("Carbs", "Sport"), gone.follow(reused).home(reused))
    }

    @Test
    fun aFavoriteThatComesBackIsOneAgain() {
        val back = favorites(coffee, sport).follow(labels - coffee).follow(labels)
        assertEquals(favorites(coffee, sport), back)
    }

    @Test
    fun aFavoriteFollowsItsNameToAnotherPosition() {
        val swapped = labels.rename(4, "Coffee").rename(7, "Sport")
        val choice = favorites(sport, carbs)
        assertEquals(listOf("Sport", "Carbs"), choice.home(swapped))
        assertEquals(7, choice.follow(swapped).favorites[0].index)
    }

    @Test
    fun twoFavoritesNeverEndUpAsTheSameLabel() {
        // Sport is gone by name and only its position is left, which Coffee has moved to.
        val moved = listOf(carbs, bolus, label(4, "Coffee"))
        assertEquals(listOf("Carbs", "Coffee"), favorites(sport, coffee).home(moved))
        assertTrue(favorites(sport, coffee).follow(moved).favorites[0].missing)
    }

    @Test
    fun labelsThatWereNotReadYetChangeNothing() {
        assertEquals(favorites(coffee, sport), favorites(coffee, sport).follow(emptyList()))
    }

    @Test
    fun followingNeverChangesWhatIsShown() {
        val chosen = favorites(coffee, sport)
        listOf(labels, labels - coffee, labels.rename(7, "Tea"), labels.rename(4, "Coffee").rename(7, "Sport")).forEach {
            val followed = chosen.follow(it)
            assertEquals(chosen.home(it), followed.home(it))
            assertEquals(followed, followed.follow(it))
        }
    }

    @Test
    fun favoritesStartAsWhatIsShownAndAreKeptAfterwards() {
        val targets = labels.map { QuickLogTarget(it, null) }
        assertEquals(favorites(carbs, bolus), QuickLogChoice().withFavorites(targets))
        val off = favorites(coffee, sport).copy(useFavorites = false)
        assertEquals(favorites(coffee, sport), off.withFavorites(targets))
    }

    @Test
    fun pickingTheOtherFavoriteSwapsThem() {
        assertEquals(favorites(sport, coffee), favorites(coffee, sport).withFavorite(0, sport, labels))
        assertEquals(favorites(coffee, sport), favorites(coffee, sport).withFavorite(1, sport, labels))
        assertEquals(favorites(coffee, basal), favorites(coffee, sport).withFavorite(1, basal, labels))
    }

    @Test
    fun aMissingFavoriteCanBeReplaced() {
        val gone = favorites(coffee, sport).follow(labels - coffee)
        val picked = gone.withFavorite(0, basal, labels - coffee)
        assertEquals(favorites(basal, sport), picked)
        assertFalse(picked.favorites[0].missing)
    }
}
