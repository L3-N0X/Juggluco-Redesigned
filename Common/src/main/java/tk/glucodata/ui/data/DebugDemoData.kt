package tk.glucodata.ui.data

import tk.glucodata.ui.model.GlucosePoint
import tk.glucodata.ui.model.GlucoseRange
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.model.SensorDetail
import tk.glucodata.ui.model.SensorErrorState
import tk.glucodata.ui.model.SensorInfo
import tk.glucodata.ui.model.SensorState
import tk.glucodata.ui.model.SensorStatus
import tk.glucodata.ui.model.SignalQuality
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Debug-only realistic dataset generator used exclusively when launching debug builds with
 * `--ez debug_demo_data true` over ADB for UI/UX inspection on test devices that have no paired CGM.
 * Never active in release builds or normal debug launches.
 */
internal object DebugDemoData {
    data class Bundle(
        val currentReading: GlucosePoint,
        val readings: List<GlucosePoint>,
        val logs: List<LogRecord>,
        val sensorDetails: List<SensorDetail>,
        val previousSensors: List<SensorDetail>,
        val sensors: List<SensorInfo>,
        val insulinOnboard: Float
    )

    private fun gaussian(x: Double, center: Double, width: Double): Double {
        val d = (x - center) / width
        return exp(-(d * d))
    }

    fun generate(range: GlucoseRange = GlucoseRange.DEFAULT): Bundle {
        val now = System.currentTimeMillis()
        val fiveMin = 5 * 60_000L
        val fourteenDays = 14L * 24 * 3600_000L
        val start = now - fourteenDays
        val currentTimestamp = now - 60_000L
        val loopEnd = currentTimestamp - fiveMin
        val points = ArrayList<GlucosePoint>(4200)

        val primarySensorStart = now - 5L * 24 * 3600_000L
        val targetLatestVal = 118f

        fun rawCurveAt(ts: Long): Float {
            val hoursFromStart = (ts - start) / 3_600_000.0
            val hourOfDay = ((ts / 3_600_000.0) % 24.0 + 24.0) % 24.0
            val dayPhase = sin(hoursFromStart * 0.21)
            val breakfast = 26.0 * gaussian(hourOfDay, 9.2, 1.4)
            val lunch = 34.0 * gaussian(hourOfDay, 14.0, 1.8)
            val dinner = 38.0 * gaussian(hourOfDay, 20.2, 2.0)
            val dawn = 12.0 * gaussian(hourOfDay, 6.0, 1.8)
            val dip = -18.0 * gaussian(hourOfDay, 3.2, 1.6) * (0.5 + 0.5 * dayPhase)
            val base = 104.0 + dawn + breakfast + lunch + dinner + dip + 12.0 * sin(hoursFromStart * 0.13)
            return base.toFloat().coerceIn(60f, 224f)
        }

        // Smoothly blend the final 90 minutes into a gentle, kink-free upward tail ending at targetLatestVal
        fun blendedCurveAt(ts: Long): Float {
            val raw = rawCurveAt(ts)
            val minsBeforeCurrent = (currentTimestamp - ts) / 60_000f
            if (minsBeforeCurrent > 90f) return raw
            val desired = (targetLatestVal - minsBeforeCurrent * 0.55f).coerceIn(82f, 160f)
            val u = (1f - (minsBeforeCurrent / 90f)).coerceIn(0f, 1f)
            // Smoothstep (3u^2 - 2u^3) has zero derivative at both ends, eliminating any V-kink
            val weight = u * u * (3f - 2f * u)
            return raw * (1f - weight) + desired * weight
        }

        var t = start
        var prevValue = blendedCurveAt(start)
        while (t <= loopEnd) {
            val mgdl = blendedCurveAt(t)
            val rate = ((mgdl - prevValue) / 5f).coerceIn(-3.5f, 3.5f)
            val sensorIdx = if (t >= primarySensorStart) 1 else 0
            points.add(
                GlucosePoint(
                    timestamp = t,
                    valueMgDl = mgdl,
                    rate = rate,
                    isScan = false,
                    isHistory = false,
                    isCalibrated = false,
                    sensorIndex = sensorIdx,
                    status = range.statusOf(mgdl)
                )
            )
            // Brief 3-hour overlap when changing sensors
            if (t in primarySensorStart..(primarySensorStart + 3 * 3600_000L)) {
                val overlapVal = (mgdl - 6f).coerceIn(58f, 220f)
                points.add(
                    GlucosePoint(
                        timestamp = t + 30_000L,
                        valueMgDl = overlapVal,
                        rate = rate,
                        isScan = false,
                        isHistory = false,
                        isCalibrated = false,
                        sensorIndex = 0,
                        status = range.statusOf(overlapVal)
                    )
                )
            }
            prevValue = mgdl
            t += fiveMin
        }

        // Latest reading strictly newest (1 min ago), deriving rate honestly from the live tail
        val recentRef = points.lastOrNull { currentTimestamp - it.timestamp >= 4 * 60_000L }
        val liveRate = if (recentRef != null && currentTimestamp > recentRef.timestamp) {
            val mins = (currentTimestamp - recentRef.timestamp) / 60_000f
            ((targetLatestVal - recentRef.valueMgDl) / mins).coerceIn(-3.5f, 3.5f)
        } else {
            1.05f
        }
        val current = GlucosePoint(
            timestamp = currentTimestamp,
            valueMgDl = targetLatestVal,
            rate = liveRate,
            sensorIndex = 1,
            status = range.statusOf(targetLatestVal)
        )
        points.add(current)

        val logs = listOf(
            LogRecord(
                id = 1001L,
                timestamp = now - 45 * 60_000L,
                type = LogType.CARBS,
                value = 42f,
                note = "Sourdough toast & avocado",
                labelName = "Carbs"
            ),
            LogRecord(
                id = 1002L,
                timestamp = now - 45 * 60_000L,
                type = LogType.RAPID_INSULIN,
                value = 4.5f,
                note = "Lunch bolus",
                labelName = "Bolus"
            ),
            LogRecord(
                id = 1003L,
                timestamp = now - 4 * 3600_000L,
                type = LogType.CARBS,
                value = 28f,
                note = "Oatmeal & berries",
                labelName = "Carbs"
            ),
            LogRecord(
                id = 1004L,
                timestamp = now - 4 * 3600_000L,
                type = LogType.RAPID_INSULIN,
                value = 3.0f,
                note = "Breakfast",
                labelName = "Bolus"
            ),
            LogRecord(
                id = 1005L,
                timestamp = now - 6 * 3600_000L,
                type = LogType.BASAL_INSULIN,
                value = 18.0f,
                note = "Morning basal",
                labelName = "Basal"
            ),
            LogRecord(
                id = 1006L,
                timestamp = now - 9 * 3600_000L,
                type = LogType.BLOOD_GLUCOSE,
                value = 106f,
                note = "Morning check",
                labelName = "Finger prick"
            )
        )

        val primarySensor = SensorDetail(
            id = "3MH00X9K4R2",
            name = "3MH00X9K4R2",
            sensorPtr = 1L,
            status = SensorStatus.CONNECTED_STREAMING,
            sensorGen = 3,
            sensorTypeName = "FreeStyle Libre 3 Plus",
            macAddress = "E4:5F:01:8A:2C:9D",
            rssi = -64,
            signalQuality = SignalQuality.EXCELLENT,
            startTime = primarySensorStart,
            endTime = primarySensorStart + 15L * 24 * 3600_000L,
            lastReadingTime = current.timestamp,
            warmupMinutes = 60,
            isConnected = true,
            isStreaming = true,
            errorState = SensorErrorState.NONE,
            sensorIndex = 1
        )
        val secondarySensor = SensorDetail(
            id = "3MH00V2J1P8",
            name = "3MH00V2J1P8",
            sensorPtr = 2L,
            status = SensorStatus.CONNECTED_IDLE,
            sensorGen = 3,
            sensorTypeName = "FreeStyle Libre 3",
            macAddress = "D2:19:44:7B:0E:31",
            rssi = -82,
            signalQuality = SignalQuality.FAIR,
            startTime = now - 13L * 24 * 3600_000L,
            endTime = now + 8L * 3600_000L,
            lastReadingTime = now - 14 * 60_000L,
            warmupMinutes = 60,
            isConnected = true,
            isStreaming = false,
            errorState = SensorErrorState.SENSOR_ERROR,
            sensorIndex = 0
        )
        val prevSensor = SensorDetail(
            id = "3MH00T7M6W1",
            name = "3MH00T7M6W1",
            status = SensorStatus.EXPIRED,
            sensorGen = 3,
            sensorTypeName = "FreeStyle Libre 3",
            startTime = now - 28L * 24 * 3600_000L,
            endTime = now - 14L * 24 * 3600_000L,
            isConnected = false,
            isStreaming = false
        )

        val wearSensors = listOf(
            SensorInfo(
                id = primarySensor.id,
                name = primarySensor.name,
                state = SensorState.ACTIVE,
                startTime = primarySensor.startTime,
                endTime = primarySensor.endTime,
                lastReadingTime = primarySensor.lastReadingTime,
                sensorType = primarySensor.sensorTypeName ?: "FreeStyle Libre 3",
                isStreaming = true,
                isConnected = true,
                errorState = SensorErrorState.NONE
            ),
            SensorInfo(
                id = secondarySensor.id,
                name = secondarySensor.name,
                state = SensorState.ACTIVE,
                startTime = secondarySensor.startTime,
                endTime = secondarySensor.endTime,
                lastReadingTime = secondarySensor.lastReadingTime,
                sensorType = secondarySensor.sensorTypeName ?: "FreeStyle Libre 3",
                isStreaming = false,
                isConnected = true,
                errorState = SensorErrorState.SENSOR_ERROR
            )
        )

        return Bundle(
            currentReading = current,
            readings = points,
            logs = logs,
            sensorDetails = listOf(primarySensor, secondarySensor),
            previousSensors = listOf(prevSensor),
            sensors = wearSensors,
            insulinOnboard = 2.3f
        )
    }
}
