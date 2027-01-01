package tk.glucodata.alerts

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import tk.glucodata.Applic
import tk.glucodata.Log
import tk.glucodata.MessageSender

/**
 * Keeps alerts in step between the phone and the Juggluco watch app over the Wear
 * message channel ([PATH]):
 *
 * - `ring`: an alert started; the other device rings the same alert too.
 * - `stop`: dismissed on one device, so it stops everywhere.
 * - `snooze` / `snoozeAll`: snoozes travel with the dismissal.
 * - `reminder`: a medication reminder's dose was taken or skipped.
 * - `config`: the phone's alert list, applied on a watch that uses the phone's alerts.
 * - `requestConfig`: a watch asks the phone for its alert list.
 *
 * Events that arrive are applied without being sent on, so nothing loops.
 */
object AlertSync {
    private const val LOG_ID = "AlertSync"
    const val PATH = "/alerts"
    private const val CONFIG_DEBOUNCE_MS = 1500L

    /** A ring for an alert that rang here this recently is about the same event. */
    private const val SAME_EVENT_MS = 3 * 60_000L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val pushRunnable = Runnable { pushConfig() }

    /** Hooks store changes to config pushes; called once the store is loaded. */
    fun install() {
        if (!Applic.isWearable) {
            AlertStore.onConfigChanged = {
                mainHandler.removeCallbacks(pushRunnable)
                mainHandler.postDelayed(pushRunnable, CONFIG_DEBOUNCE_MS)
            }
        }
    }

    /** True when a watch with Juggluco is reachable over the Wear channel. */
    fun hasWearPeer(): Boolean =
        runCatching { MessageSender.getMessageSender()?.nodes?.isNotEmpty() == true }.getOrDefault(false)

    // --- Outgoing ---------------------------------------------------------------------

    fun sendRing(alert: AlertPlayer.ActiveAlert) {
        val json = JSONObject()
            .put("t", "ring")
            .put("rule", alert.rule.toJson())
            .put("lost", alert.lostMinutes)
            .put("test", alert.isTest)
            .put("eventId", alert.eventId ?: JSONObject.NULL)
            .put("eventTime", alert.startedAt)
            .put("reminderDue", alert.reminderDue)
        alert.reading?.let { reading ->
            json.put(
                "reading", JSONObject()
                    .put("mgdl", reading.mgdl.toDouble())
                    .put("rate", if (reading.rate.isFinite()) reading.rate.toDouble() else JSONObject.NULL)
                    .put("time", reading.timeMillis)
                    .put("display", reading.displayValue)
            )
        }
        send(json)
    }

    fun sendStop(ruleId: String?) = send(JSONObject().put("t", "stop").put("rule", ruleId ?: JSONObject.NULL))

    fun sendSnooze(rule: AlertRule, until: Long) =
        send(JSONObject().put("t", "snooze").put("rule", rule.id).put("kind", rule.kind.name).put("until", until))

    /** A reminder's dose was dealt with here; the other device closes it without logging it again. */
    fun sendReminderDone(ruleId: String, due: Long, taken: Boolean) =
        send(JSONObject().put("t", "reminder").put("rule", ruleId).put("due", due).put("taken", taken))

    fun sendSnoozeAll(until: Long) = send(JSONObject().put("t", "snoozeAll").put("until", until))

    /** Phone: sends the alert list to connected watches. */
    fun pushConfig() {
        if (Applic.isWearable) return
        AlertStore.ensureLoaded()
        val json = JSONObject()
            .put("t", "config")
            .put("rules", JSONArray(AlertRule.listToJson(AlertStore.rules.value)))
            .put("snoozeOptions", JSONArray(AlertStore.settings.value.snoozeOptions))
        send(json)
    }

    /** Watch: asks the phone for its alert list when this watch uses it. */
    fun requestConfig() {
        if (!Applic.isWearable) return
        AlertStore.ensureLoaded()
        if (AlertStore.settings.value.syncFromPhone) send(JSONObject().put("t", "requestConfig"))
    }

    private fun send(json: JSONObject) {
        try {
            MessageSender.sendAlerts(json.toString().toByteArray(Charsets.UTF_8))
        } catch (th: Throwable) {
            Log.stack(LOG_ID, "send", th)
        }
    }

    // --- Incoming ---------------------------------------------------------------------

    @JvmStatic
    fun receive(data: ByteArray) {
        try {
            AlertStore.ensureLoaded()
            val json = JSONObject(String(data, Charsets.UTF_8))
            Log.i(LOG_ID, "receive ${json.optString("t")}")
            when (json.optString("t")) {
                "ring" -> receiveRing(json)
                "stop" -> AlertPlayer.stop(AlertPlayer.StopReason.REMOTE)
                "snooze" -> receiveSnooze(json)
                "snoozeAll" -> {
                    val until = json.optLong("until", 0L)
                    AlertStore.setSnoozeAllUntil(until)
                    if (until > System.currentTimeMillis()) AlertPlayer.stop(AlertPlayer.StopReason.REMOTE)
                }
                "reminder" -> {
                    val id = json.optString("rule")
                    val due = json.optLong("due", 0L)
                    if (json.optBoolean("taken")) Reminders.taken(id, due, remote = true) else Reminders.skip(id, due, remote = true)
                }
                "config" -> receiveConfig(json)
                "requestConfig" -> pushConfig()
            }
        } catch (th: Throwable) {
            Log.stack(LOG_ID, "receive", th)
        }
    }

    private fun receiveRing(json: JSONObject) {
        val remoteRule = AlertRule.fromJson(json.getJSONObject("rule")) ?: return
        val isTest = json.optBoolean("test", false)
        val settings = AlertStore.settings.value
        val now = System.currentTimeMillis()
        val eventId = json.optString("eventId").ifEmpty { UUID.randomUUID().toString() }
        val eventTime = json.optLong("eventTime", now)
        if (remoteRule.kind.isReminder) {
            receiveReminderRing(json, remoteRule, isTest)
            return
        }
        // Both devices judge the same readings. What just rang here, or was covered by a more
        // severe alert, must not come back from the other device after it was dismissed.
        val local = AlertStore.rule(remoteRule.id)
        if (!isTest && local != null && now - AlertStore.runtimeOf(local.id).lastFired in 0 until SAME_EVENT_MS) {
            Log.i(LOG_ID, "${local.name} already rang here")
            return
        }
        if (!isTest) {
            AlertStore.recordEvent(
                AlertEvent(
                    id = eventId,
                    timestamp = eventTime,
                    ruleId = remoteRule.id,
                    ruleName = remoteRule.name,
                    kind = remoteRule.kind
                )
            )
        }
        if (!settings.mirrorAlerts || !settings.enabled || (!isTest && settings.isSnoozed(now))) return

        val reading = json.optJSONObject("reading")?.let { r ->
            AlertEngine.Reading(
                mgdl = r.optDouble("mgdl", 0.0).toFloat(),
                rate = if (r.isNull("rate")) Float.NaN else r.optDouble("rate").toFloat(),
                timeMillis = r.optLong("time", now),
                displayValue = r.optString("display")
            )
        }
        // The same alert when the lists are synced; otherwise the local alerts of that kind.
        val related = if (local != null) listOf(local) else AlertStore.rules.value.filter { it.kind == remoteRule.kind }
        if (!isTest) {
            if (related.any { AlertStore.runtimeOf(it.id).snoozedUntil > now }) return
            // Counts as fired here as well, together with the milder alerts it covers, so this
            // device's own engine does not ring any of them for the same readings.
            val covered = reading?.let { AlertEngine.coveredBy(remoteRule, it, AlertStore.rules.value) } ?: related.toSet()
            (covered + listOfNotNull(local)).map { it.id }.toSet().forEach { id -> AlertStore.updateRuntime(id) { it.fired(now) } }
        }
        val rule = local ?: remoteRule
        val shown = AlertPlayer.active.value
        if (shown != null && shown.ringing && shown.rule.id == rule.id) return
        if (!isTest && !AlertPlayer.canPlay(rule)) return

        AlertPlayer.play(
            rule,
            reading,
            lostMinutes = json.optInt("lost", 0),
            isTest = isTest,
            remote = true,
            eventId = if (isTest) null else eventId,
            eventTime = eventTime
        )
    }

    /** A reminder rang on the other device: ring it here too, and count it as rung. */
    private fun receiveReminderRing(json: JSONObject, remoteRule: AlertRule, isTest: Boolean) {
        val settings = AlertStore.settings.value
        if (!settings.mirrorAlerts || !settings.enabled || (!isTest && settings.isSnoozed())) return
        val due = json.optLong("reminderDue", 0L)
        val local = AlertStore.rule(remoteRule.id)
        if (!isTest) Reminders.markRungRemotely(remoteRule.id, due)
        val rule = local ?: remoteRule
        val shown = AlertPlayer.active.value
        if (shown != null && shown.ringing && shown.rule.id == rule.id) return
        if (!isTest && !AlertPlayer.canPlay(rule)) {
            AlertPlayer.postReminder(rule, due, isTest = false, silent = true, asActive = false)
            return
        }
        AlertPlayer.play(rule, null, isTest = isTest, remote = true, eventTime = json.optLong("eventTime", System.currentTimeMillis()), reminderDue = due)
    }

    private fun receiveSnooze(json: JSONObject) {
        val until = json.optLong("until", 0L)
        val id = json.optString("rule")
        val kind = runCatching { AlertKind.valueOf(json.optString("kind")) }.getOrNull()
        if (kind == AlertKind.REMINDER) {
            // Only the same reminder; never all reminders by kind.
            if (AlertStore.rule(id) != null) {
                Reminders.snooze(id, 0, remote = true, until = until)
            } else if (AlertPlayer.shownRuleId == id) {
                AlertPlayer.stop(AlertPlayer.StopReason.REMOTE)
            }
            return
        }
        val targets = AlertStore.rule(id)?.let { listOf(it) }
            ?: AlertStore.rules.value.filter { it.kind == kind }
        targets.forEach { rule -> AlertStore.updateRuntime(rule.id) { it.copy(snoozedUntil = until) } }
        AlertPlayer.stop(AlertPlayer.StopReason.REMOTE)
    }

    private fun receiveConfig(json: JSONObject) {
        if (!Applic.isWearable || !AlertStore.settings.value.syncFromPhone) return
        val rules = AlertRule.listFromJson(json.optJSONArray("rules")?.toString()) ?: return
        val options = json.optJSONArray("snoozeOptions")?.let { array ->
            (0 until array.length()).map { array.getInt(it) }.filter { it > 0 }
        } ?: emptyList()
        AlertStore.applyRemoteConfig(rules, options)
    }
}
