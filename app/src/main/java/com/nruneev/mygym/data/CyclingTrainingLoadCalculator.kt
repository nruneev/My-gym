package com.nruneev.mygym.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.pow

enum class CyclingLoadStatus {
    SCORED,
    MISSING_FTP,
    MISSING_POWER,
    INSUFFICIENT_POWER_DATA
}

data class CyclingWorkoutLoad(
    val workoutId: String,
    val startTime: Long,
    val normalizedPower: Double?,
    val intensityFactor: Double?,
    val tss: Double?,
    val ftp: Double?,
    val status: CyclingLoadStatus
)

data class DailyCyclingLoad(
    val date: LocalDate,
    val tss: Double,
    val ctl: Double,
    val atl: Double,
    /** Form at the start of this day: previous day's CTL minus previous day's ATL. */
    val tsb: Double,
    val isComplete: Boolean,
    val workoutCount: Int,
    val scoredWorkoutCount: Int
)

data class CyclingTrainingLoadResult(
    val workouts: List<CyclingWorkoutLoad>,
    val days: List<DailyCyclingLoad>
) {
    companion object {
        fun empty() = CyclingTrainingLoadResult(emptyList(), emptyList())
    }
}

/**
 * Cycling power-based training load.
 *
 * NP uses 30-second rolling averages over contiguous one-second power samples.
 * Samples sharing the same second are averaged before processing. Missing seconds
 * split the stream; no interpolation is performed. Zero-watt samples are retained.
 */
object CyclingTrainingLoadCalculator {
    private const val NP_WINDOW_SECONDS = 30
    private const val CTL_DAYS = 42.0
    private const val ATL_DAYS = 7.0

    fun calculate(
        workouts: List<WorkoutEntity>,
        samples: List<WorkoutSampleEntity>,
        metrics: List<ProfileMetricEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): CyclingTrainingLoadResult {
        val bikeWorkouts = workouts
            .asSequence()
            .filter { it.sport == "Велосипед" }
            .sortedBy { it.startTime }
            .toList()
        if (bikeWorkouts.isEmpty()) return CyclingTrainingLoadResult.empty()

        val ftpHistory = metrics
            .asSequence()
            .filter { it.metricKey == "FTP" && it.value > 0.0 }
            .sortedBy { it.effectiveAt }
            .toList()

        val bikeIds = bikeWorkouts.mapTo(HashSet()) { it.id }
        val samplesByWorkout = samples
            .asSequence()
            .filter { it.workoutId in bikeIds && it.power != null && it.power >= 0 }
            .groupBy { it.workoutId }

        val workoutLoads = bikeWorkouts.map { workout ->
            val ftp = ftpHistory.lastOrNull { it.effectiveAt <= workout.startTime }?.value
            val rows = samplesByWorkout[workout.id].orEmpty()
            val np = normalizedPower(rows)
            when {
                ftp == null -> CyclingWorkoutLoad(
                    workout.id, workout.startTime, np, null, null, null, CyclingLoadStatus.MISSING_FTP
                )
                rows.isEmpty() -> CyclingWorkoutLoad(
                    workout.id, workout.startTime, null, null, null, ftp, CyclingLoadStatus.MISSING_POWER
                )
                np == null -> CyclingWorkoutLoad(
                    workout.id, workout.startTime, null, null, null, ftp, CyclingLoadStatus.INSUFFICIENT_POWER_DATA
                )
                workout.durationSeconds <= 0L -> CyclingWorkoutLoad(
                    workout.id, workout.startTime, np, null, null, ftp, CyclingLoadStatus.INSUFFICIENT_POWER_DATA
                )
                else -> {
                    val intensityFactor = np / ftp
                    val tss = workout.durationSeconds * np * intensityFactor / (ftp * 3600.0) * 100.0
                    CyclingWorkoutLoad(
                        workout.id, workout.startTime, np, intensityFactor, tss, ftp, CyclingLoadStatus.SCORED
                    )
                }
            }
        }

        val byDate = workoutLoads.groupBy {
            Instant.ofEpochMilli(it.startTime).atZone(zoneId).toLocalDate()
        }
        val firstScoredDate = workoutLoads
            .filter { it.status == CyclingLoadStatus.SCORED }
            .minOfOrNull { Instant.ofEpochMilli(it.startTime).atZone(zoneId).toLocalDate() }
            ?: return CyclingTrainingLoadResult(workoutLoads, emptyList())

        val lastDate = maxOf(today, byDate.keys.maxOrNull() ?: today)
        val daily = ArrayList<DailyCyclingLoad>()
        var ctl = 0.0
        var atl = 0.0
        var date = firstScoredDate

        while (!date.isAfter(lastDate)) {
            val dayWorkouts = byDate[date].orEmpty()
            val scored = dayWorkouts.filter { it.status == CyclingLoadStatus.SCORED }
            val complete = dayWorkouts.all { it.status == CyclingLoadStatus.SCORED }
            val dailyTss = scored.sumOf { it.tss ?: 0.0 }
            val tsbAtStart = ctl - atl

            if (complete) {
                ctl += (dailyTss - ctl) / CTL_DAYS
                atl += (dailyTss - atl) / ATL_DAYS
            }
            // An unscored ride makes this day unknown, not a rest day. Keep the
            // previous load state rather than inventing a zero-load recovery day.
            daily += DailyCyclingLoad(
                date = date,
                tss = dailyTss,
                ctl = ctl,
                atl = atl,
                tsb = tsbAtStart,
                isComplete = complete,
                workoutCount = dayWorkouts.size,
                scoredWorkoutCount = scored.size
            )
            date = date.plusDays(1)
        }

        return CyclingTrainingLoadResult(workoutLoads, daily)
    }

    private fun normalizedPower(rows: List<WorkoutSampleEntity>): Double? {
        if (rows.isEmpty()) return null
        val seconds = rows
            .groupBy { Math.floorDiv(it.timestamp, 1000L) }
            .mapNotNull { (second, points) ->
                val values = points.mapNotNull { it.power }.filter { it >= 0 }
                if (values.isEmpty()) null else second to values.average()
            }
            .sortedBy { it.first }
        if (seconds.size < NP_WINDOW_SECONDS) return null

        var fourthPowerSum = 0.0
        var windowCount = 0
        var segment = ArrayList<Double>(seconds.size)

        fun evaluateSegment() {
            if (segment.size < NP_WINDOW_SECONDS) return
            var sum = segment.take(NP_WINDOW_SECONDS).sum()
            for (end in NP_WINDOW_SECONDS - 1 until segment.size) {
                if (end >= NP_WINDOW_SECONDS) {
                    sum += segment[end] - segment[end - NP_WINDOW_SECONDS]
                }
                val rollingAverage = sum / NP_WINDOW_SECONDS
                fourthPowerSum += rollingAverage.pow(4.0)
                windowCount++
            }
        }

        var previousSecond: Long? = null
        for ((second, watts) in seconds) {
            if (previousSecond != null && second - previousSecond != 1L) {
                evaluateSegment()
                segment = ArrayList()
            }
            segment += watts
            previousSecond = second
        }
        evaluateSegment()

        if (windowCount == 0) return null
        return (fourthPowerSum / windowCount).pow(0.25)
    }
}
