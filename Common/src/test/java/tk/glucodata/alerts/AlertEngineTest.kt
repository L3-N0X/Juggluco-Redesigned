package tk.glucodata.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replays readings, one a minute, against the rules the way [AlertEngine] evaluates them. */
class AlertEngineTest {
    private val extreme = high("extreme", 255f, repeat = 20)
    private val veryHigh = high("veryHigh", 225f, repeat = 30)
    private val high = high("high", 180f, repeat = 45)
    private val rules = listOf(extreme, veryHigh, high)

    private fun high(id: String, threshold: Float, repeat: Int) = AlertRule(
        id = id, name = id, kind = AlertKind.HIGH, thresholdMgdl = threshold,
        repeatMinutes = repeat, skipWhenRecovering = true
    )

    private fun low(id: String, threshold: Float, repeat: Int) = AlertRule(
        id = id, name = id, kind = AlertKind.LOW, thresholdMgdl = threshold, repeatMinutes = repeat
    )

    private fun reading(mgdl: Int, rate: Double) = AlertEngine.Reading(mgdl.toFloat(), rate.toFloat(), 0L, "$mgdl")

    /** Returns "minute:rule" for every ring. */
    private fun replay(rules: List<AlertRule>, readings: List<Pair<Int, Double>>): List<String> {
        val runtimes = rules.associate { it.id to AlertRuntime() }.toMutableMap()
        val rings = mutableListOf<String>()
        readings.forEachIndexed { minute, (mgdl, rate) ->
            val now = START + minute * MINUTE
            val reading = reading(mgdl, rate)
            rules.forEach { runtimes[it.id] = runtimes.getValue(it.id).observed(AlertEngine.holds(it, reading), now) }
            val due = rules.filter { AlertEngine.matches(it, reading) && AlertEngine.isDue(it, runtimes.getValue(it.id), now) }
                .minByOrNull { it.priority } ?: return@forEachIndexed
            rings += "$minute:${due.id}"
            (AlertEngine.coveredBy(due, reading, rules) + due).forEach { runtimes[it.id] = runtimes.getValue(it.id).fired(now) }
        }
        return rings
    }

    /** Dips by 1 mg/dL below the threshold, then recovers briefly and turns again. */
    @Test
    fun hoveringAroundAThresholdKeepsToTheRepeatInterval() {
        val hovering = List(5) { 256 to 0.1 } + List(2) { 254 to -0.1 } + List(4) { 255 to 0.1 } +
            List(4) { 248 to -0.7 } + List(6) { 257 to 0.3 }
        assertEquals(listOf("0:extreme", "20:extreme"), replay(rules, hovering))
    }

    @Test
    fun recoveringDoesNotEndTheEpisode() {
        val readings = List(20) { if (it % 6 < 3) 240 to 0.1 else 238 to -0.8 }
        assertEquals(listOf("0:veryHigh"), replay(rules, readings))
    }

    @Test
    fun gettingWorseStillEscalatesAtOnce() {
        assertEquals(listOf("0:high", "2:veryHigh", "4:extreme"), replay(rules, listOf(185, 200, 226, 240, 256).map { it to 1.0 }))
    }

    @Test
    fun aConditionThatStayedClearedRingsAgain() {
        val once = low("low", 70f, repeat = 0)
        assertEquals(listOf("0:low"), replay(listOf(once), List(60) { (if (it % 10 < 5) 69 else 72) to 0.0 }))
        val recovered = List(5) { 69 to 0.0 } + List(20) { 90 to 0.0 } + List(5) { 69 to 0.0 }
        assertEquals(listOf("0:low", "25:low"), replay(listOf(once), recovered))
    }

    @Test
    fun aMilderAlertDoesNotPutOffAMoreSevereOne() {
        val severe = high("severe", 250f, repeat = 60)
        val mild = high("mild", 180f, repeat = 45)
        val rings = replay(listOf(severe, mild), List(61) { 260 to 0.0 })
        assertEquals(listOf("0:severe", "45:mild", "60:severe"), rings)
    }

    @Test
    fun coversOnlyMilderAlertsThatAreMet() {
        assertEquals(setOf(veryHigh, high), AlertEngine.coveredBy(veryHigh, reading(249, -0.4), rules))
        assertEquals(setOf(veryHigh, high), AlertEngine.coveredBy(veryHigh, reading(260, 0.0), rules))
    }

    @Test
    fun snoozeHoldsUntilItEnds() {
        val snoozed = AlertRuntime(snoozedUntil = START + MINUTE)
        assertFalse(AlertEngine.isDue(high, snoozed, START))
        assertTrue(AlertEngine.isDue(high, snoozed, START + MINUTE))
    }

    private companion object {
        const val START = 1_800_000_000_000L
        const val MINUTE = 60_000L
    }
}
